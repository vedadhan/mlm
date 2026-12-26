package com.ayuvexa.backend.member;

import static org.assertj.core.api.Assertions.assertThat;

import com.ayuvexa.backend.TestDatabase;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** V13 brings members back whose first approved document had made them look as if they had uploaded nothing. */
class KycMigrationTest {

	@Test
	void approvedDocumentsBecomeVisibleAgain() {
		var database = new DriverManagerDataSource(TestDatabase.newDatabase(), "postgres", "postgres");
		var jdbc = JdbcClient.create(database);
		Flyway.configure().dataSource(database).locations("classpath:db/migration").target("12").load().migrate();
		jdbc.sql("""
				INSERT INTO members (code, position, name, email, mobile, joined_at, kyc_status)
				SELECT 'M' || n, 'LEFT', 'Test', n || '@x.in', '900000000' || n, now(), CASE n WHEN 3 THEN 'APPROVED' ELSE 'NOT_UPLOADED' END
				FROM generate_series(1, 3) AS n""").update();
		jdbc.sql("INSERT INTO stored_files (storage_key, file_name, content_type, size_bytes, sha256) VALUES ('k', 'a.png', 'image/png', 1, 'x')").update();
		jdbc.sql("""
				INSERT INTO kyc_documents (member_id, doc_type, file_id, status, uploaded_at)
				SELECT m.id, 'PAN', f.id, 'APPROVED', now() FROM members m, stored_files f WHERE m.code <> 'M2'""").update();

		Flyway.configure().dataSource(database).locations("classpath:db/migration").load().migrate();

		assertThat(jdbc.sql("SELECT code || ' ' || kyc_status FROM members ORDER BY code").query(String.class).list())
			.containsExactly("M1 PARTIAL", "M2 NOT_UPLOADED", "M3 APPROVED");
	}

}
