package com.ayuvexa.backend.common;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/** Checks uploaded files and keeps them, with a row in {@code stored_files} for each. */
@Component
public class StoredFiles {

	private static final int MAX_BYTES = 2 * 1024 * 1024;

	private final JdbcClient jdbc;
	private final FileStore files;

	StoredFiles(JdbcClient jdbc, FileStore files) {
		this.jdbc = jdbc;
		this.files = files;
	}

	public record Upload(String name, String contentType, byte[] content) {
	}

	public record StoredFile(String storageKey, String fileName, String contentType) {
	}

	public static Upload imageOrPdf(MultipartFile file) {
		return check(file, true);
	}

	public static Upload image(MultipartFile file) {
		return check(file, false);
	}

	private static Upload check(MultipartFile file, boolean pdfAllowed) {
		byte[] content = bytes(file);
		if (content.length == 0) {
			throw ApiException.invalid("Choose a file to upload");
		}
		if (content.length > MAX_BYTES) {
			throw ApiException.invalid("The file must be 2 MB or smaller");
		}
		String name = fileName(file.getOriginalFilename());
		return new Upload(name, contentType(content, name, pdfAllowed), content);
	}

	/** If the caller's transaction fails later, the file is removed again. */
	@Transactional(propagation = Propagation.MANDATORY)
	public long save(String folder, Upload upload) {
		String key = files.save(folder, upload.content());
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				if (status == STATUS_ROLLED_BACK) {
					files.delete(key);
				}
			}
		});
		return jdbc.sql("""
				INSERT INTO stored_files (storage_key, file_name, content_type, size_bytes, sha256)
				VALUES (:key, :name, :contentType, :size, :sha) RETURNING id""")
			.param("key", key)
			.param("name", upload.name())
			.param("contentType", upload.contentType())
			.param("size", upload.content().length)
			.param("sha", sha256(upload.content()))
			.query(Long.class)
			.single();
	}

	public byte[] read(StoredFile file) {
		return files.read(file.storageKey());
	}

	/** Shown in the browser, under its original name. For private files, so nothing may keep a copy. */
	public ResponseEntity<byte[]> inline(StoredFile file) {
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(file.contentType()))
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.inline().filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
			.body(read(file));
	}

	/** Browsers may send a full path; only the last part is kept, for display. */
	private static String fileName(String original) {
		String name = original == null ? "" : original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1);
		name = name.replaceAll("\\p{Cntrl}", "").trim();
		return name.length() > 255 ? name.substring(name.length() - 255) : name;
	}

	/** Trusts the first bytes of the file, and requires the extension to agree with them. */
	private static String contentType(byte[] content, String name, boolean pdfAllowed) {
		String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
		if (startsWith(content, 0xFF, 0xD8, 0xFF) && (extension.equals("jpg") || extension.equals("jpeg"))) {
			return "image/jpeg";
		}
		if (startsWith(content, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A) && extension.equals("png")) {
			return "image/png";
		}
		if (pdfAllowed && startsWith(content, '%', 'P', 'D', 'F', '-') && extension.equals("pdf")) {
			return "application/pdf";
		}
		throw ApiException.invalid(pdfAllowed ? "Upload a JPG, PNG or PDF file" : "Upload a JPG or PNG image");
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
