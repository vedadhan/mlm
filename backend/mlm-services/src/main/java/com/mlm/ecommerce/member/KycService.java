package com.mlm.ecommerce.member;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.mlm.ecommerce.auth.CurrentUser;
import com.mlm.ecommerce.auth.Role;
import com.mlm.ecommerce.common.AuditLog;
import com.mlm.ecommerce.common.FileStore;
import com.mlm.ecommerce.common.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
class KycService {

	private static final List<String> DOCUMENTS = List.of("aadhaar", "pan", "bank");
	private static final int MAX_BYTES = 2 * 1024 * 1024;

	private final JdbcClient jdbc;
	private final FileStore files;
	private final MemberReader reader;
	private final AuditLog audit;

	KycService(JdbcClient jdbc, FileStore files, MemberReader reader, AuditLog audit) {
		this.jdbc = jdbc;
		this.files = files;
		this.reader = reader;
		this.audit = audit;
	}

	record StoredDocument(String storageKey, String fileName, String contentType) {
	}

	@Transactional
	MemberView.Kyc upload(String memberCode, String documentId, MultipartFile file) {
		String type = documentType(documentId);
		byte[] content = bytes(file);
		if (content.length == 0) {
			throw ApiException.invalid("Choose a file to upload");
		}
		if (content.length > MAX_BYTES) {
			throw ApiException.invalid("The file must be 2 MB or smaller");
		}
		String name = fileName(file.getOriginalFilename());
		String contentType = contentType(content, name);

		long memberId = lock(memberCode);
		boolean approved = jdbc.sql("""
				SELECT EXISTS (SELECT 1 FROM kyc_documents
				WHERE member_id = :member AND doc_type = :type AND is_current AND status = 'APPROVED')""")
			.param("member", memberId).param("type", type).query(Boolean.class).single();
		if (approved) {
			throw ApiException.conflict("This document is already approved and cannot be changed");
		}
		String key = files.save("kyc", content);
		try {
			long fileId = jdbc.sql("""
					INSERT INTO stored_files (storage_key, file_name, content_type, size_bytes, sha256)
					VALUES (:key, :name, :contentType, :size, :sha) RETURNING id""")
				.param("key", key)
				.param("name", name)
				.param("contentType", contentType)
				.param("size", content.length)
				.param("sha", sha256(content))
				.query(Long.class)
				.single();
			jdbc.sql("UPDATE kyc_documents SET is_current = FALSE WHERE member_id = :member AND doc_type = :type AND is_current")
				.param("member", memberId).param("type", type).update();
			jdbc.sql("""
					INSERT INTO kyc_documents (member_id, doc_type, file_id, status, uploaded_at)
					VALUES (:member, :type, :file, 'PENDING', now())""")
				.param("member", memberId).param("type", type).param("file", fileId).update();
			updateOverallStatus(memberId);
			return reader.get(memberCode).kyc();
		}
		catch (RuntimeException ex) {
			files.delete(key);
			throw ex;
		}
	}

	/** Applies to every pending document, or to one. */
	@Transactional
	MemberView review(CurrentUser admin, String memberCode, String status, String documentId, String remark) {
		if (!"approved".equals(status) && !"rejected".equals(status)) {
			throw ApiException.invalid("Status must be approved or rejected");
		}
		if (remark != null && remark.length() > 255) {
			throw ApiException.invalid("Use at most 255 characters for the remark");
		}
		String type = documentId == null || documentId.isBlank() ? "" : documentType(documentId);
		long memberId = lock(memberCode);
		List<String> reviewed = jdbc.sql("""
				UPDATE kyc_documents SET status = upper(:status), remark = :remark, reviewed_by = :admin, reviewed_at = now()
				WHERE member_id = :member AND is_current AND status = 'PENDING' AND (:type = '' OR doc_type = :type)
				RETURNING lower(doc_type)""")
			.param("status", status)
			.param("remark", remark == null || remark.isBlank() ? null : remark.trim())
			.param("admin", admin.userId())
			.param("member", memberId)
			.param("type", type)
			.query(String.class)
			.list();
		if (reviewed.isEmpty()) {
			throw ApiException.conflict("There is no document waiting for review");
		}
		updateOverallStatus(memberId);
		audit.record(admin, "kyc." + (status.equals("approved") ? "approve" : "reject"), "member", memberCode, null,
				Map.of("documents", reviewed, "remark", remark == null ? "" : remark));
		return reader.get(memberCode);
	}

	@Transactional
	StoredDocument open(CurrentUser user, String memberCode, String documentId) {
		StoredDocument document = jdbc.sql("""
				SELECT f.storage_key, f.file_name, f.content_type
				FROM kyc_documents k JOIN stored_files f ON f.id = k.file_id JOIN members m ON m.id = k.member_id
				WHERE m.code = :code AND k.doc_type = :type AND k.is_current""")
			.param("code", memberCode)
			.param("type", documentType(documentId))
			.query(StoredDocument.class)
			.optional()
			.orElseThrow(() -> ApiException.notFound("This document has not been uploaded"));
		if (user.role() == Role.ROLE_ADMIN) {
			audit.record(user, "kyc.view", "member", memberCode, null, Map.of("document", documentId));
		}
		return document;
	}

	byte[] content(StoredDocument document) {
		return files.read(document.storageKey());
	}

	/** Section 5.11: pending first, then rejected, then approved only if all three are. */
	private void updateOverallStatus(long memberId) {
		jdbc.sql("""
				UPDATE members SET kyc_status = (
				  SELECT CASE
				    WHEN bool_or(status = 'PENDING') THEN 'PENDING'
				    WHEN bool_or(status = 'REJECTED') THEN 'REJECTED'
				    WHEN count(*) FILTER (WHERE status = 'APPROVED') = 3 THEN 'APPROVED'
				    ELSE 'NOT_UPLOADED' END
				  FROM kyc_documents WHERE member_id = :id AND is_current)
				WHERE id = :id""").param("id", memberId).update();
	}

	private long lock(String code) {
		return jdbc.sql("SELECT id FROM members WHERE code = :code FOR UPDATE").param("code", code).query(Long.class)
			.optional().orElseThrow(() -> ApiException.notFound("Member not found"));
	}

	private static String documentType(String documentId) {
		if (!DOCUMENTS.contains(documentId)) {
			throw ApiException.notFound("Unknown document");
		}
		return documentId.toUpperCase(Locale.ROOT);
	}

	/** Browsers may send a full path; only the last part is kept, for display. */
	private static String fileName(String original) {
		String name = original == null ? "" : original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1);
		name = name.replaceAll("\\p{Cntrl}", "").trim();
		return name.length() > 255 ? name.substring(name.length() - 255) : name;
	}

	/** Trusts the first bytes of the file, and requires the extension to agree with them. */
	private static String contentType(byte[] content, String name) {
		String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
		if (startsWith(content, 0xFF, 0xD8, 0xFF) && (extension.equals("jpg") || extension.equals("jpeg"))) {
			return "image/jpeg";
		}
		if (startsWith(content, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A) && extension.equals("png")) {
			return "image/png";
		}
		if (startsWith(content, '%', 'P', 'D', 'F', '-') && extension.equals("pdf")) {
			return "application/pdf";
		}
		throw ApiException.invalid("Upload a JPG, PNG or PDF file");
	}

	private static boolean startsWith(byte[] content, int... signature) {
		if (content.length < signature.length) {
			return false;
		}
		for (int i = 0; i < signature.length; i++) {
			if ((content[i] & 0xFF) != signature[i]) {
				return false;
			}
		}
		return true;
	}

	private static byte[] bytes(MultipartFile file) {
		try {
			return file.getBytes();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static String sha256(byte[] content) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
