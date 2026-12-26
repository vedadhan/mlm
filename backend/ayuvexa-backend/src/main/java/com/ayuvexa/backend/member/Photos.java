package com.ayuvexa.backend.member;

import com.ayuvexa.backend.common.StoredFiles;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** The picture on a member's ID card. */
@Service
class Photos {

	private final JdbcClient jdbc;
	private final StoredFiles files;

	Photos(JdbcClient jdbc, StoredFiles files) {
		this.jdbc = jdbc;
		this.files = files;
	}

	record Photo(String photoUrl) {
	}

	@Transactional
	Photo save(String memberCode, MultipartFile file) {
		long id = files.save("photos", StoredFiles.image(file));
		jdbc.sql("UPDATE members SET photo_file_id = :file WHERE code = :code").param("file", id).param("code", memberCode).update();
		return new Photo(url(memberCode, id));
	}

	StoredFiles.StoredFile of(String memberCode) {
		return jdbc.sql("""
				SELECT f.storage_key, f.file_name, f.content_type FROM members m JOIN stored_files f ON f.id = m.photo_file_id
				WHERE m.code = :code""").param("code", memberCode).query(StoredFiles.StoredFile.class).optional()
			.orElseThrow(() -> ApiException.notFound("This member has no photo"));
	}

	/** The number changes with every upload, so the browser does not show an earlier picture. */
	static String url(String memberCode, Long fileId) {
		return fileId == null ? null : "/api/members/" + memberCode + "/photo?v=" + fileId;
	}

}
