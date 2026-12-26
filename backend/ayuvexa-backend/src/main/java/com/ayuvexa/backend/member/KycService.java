package com.ayuvexa.backend.member;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.auth.Role;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.StoredFiles;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
class KycService {

	private static final List<String> DOCUMENTS = List.of("aadhaar", "pan", "bank");

	private final JdbcClient jdbc;
	private final StoredFiles files;
	private final MemberReader reader;
	private final AuditLog audit;

	KycService(JdbcClient jdbc, StoredFiles files, MemberReader reader, AuditLog audit) {
		this.jdbc = jdbc;
		this.files = files;
		this.reader = reader;
		this.audit = audit;
	}

	@Transactional
	MemberView.Kyc upload(String memberCode, String documentId, MultipartFile file) {
		String type = documentType(documentId);
		StoredFiles.Upload document = StoredFiles.imageOrPdf(file);
		long memberId = lock(memberCode);
		boolean approved = jdbc.sql("""
				SELECT EXISTS (SELECT 1 FROM kyc_documents
				WHERE member_id = :member AND doc_type = :type AND is_current AND status = 'APPROVED')""")
			.param("member", memberId).param("type", type).query(Boolean.class).single();
		if (approved) {
			throw ApiException.conflict("This document is already approved and cannot be changed");
		}
		long fileId = files.save("kyc", document);
		jdbc.sql("UPDATE kyc_documents SET is_current = FALSE WHERE member_id = :member AND doc_type = :type AND is_current")
			.param("member", memberId).param("type", type).update();
		jdbc.sql("""
				INSERT INTO kyc_documents (member_id, doc_type, file_id, status, uploaded_at)
				VALUES (:member, :type, :file, 'PENDING', now())""")
			.param("member", memberId).param("type", type).param("file", fileId).update();
		updateOverallStatus(memberId);
		return reader.get(memberCode).kyc();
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
	StoredFiles.StoredFile open(CurrentUser user, String memberCode, String documentId) {
		StoredFiles.StoredFile document = jdbc.sql("""
				SELECT f.storage_key, f.file_name, f.content_type
				FROM kyc_documents k JOIN stored_files f ON f.id = k.file_id JOIN members m ON m.id = k.member_id
				WHERE m.code = :code AND k.doc_type = :type AND k.is_current""")
			.param("code", memberCode)
			.param("type", documentType(documentId))
			.query(StoredFiles.StoredFile.class)
			.optional()
			.orElseThrow(() -> ApiException.notFound("This document has not been uploaded"));
		if (user.role() == Role.ROLE_ADMIN) {
			audit.record(user, "kyc.view", "member", memberCode, null, Map.of("document", documentId));
		}
		return document;
	}

	/** Section 5.11: pending first, then rejected, then approved only if all three are; partial if some are. */
	private void updateOverallStatus(long memberId) {
		jdbc.sql("""
				UPDATE members SET kyc_status = (
				  SELECT CASE
				    WHEN bool_or(status = 'PENDING') THEN 'PENDING'
				    WHEN bool_or(status = 'REJECTED') THEN 'REJECTED'
				    WHEN count(*) FILTER (WHERE status = 'APPROVED') = 3 THEN 'APPROVED'
				    WHEN bool_or(status = 'APPROVED') THEN 'PARTIAL'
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

}
