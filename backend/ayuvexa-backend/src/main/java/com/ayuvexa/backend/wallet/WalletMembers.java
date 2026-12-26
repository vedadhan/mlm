package com.ayuvexa.backend.wallet;

import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class WalletMembers {

	private final JdbcClient jdbc;

	WalletMembers(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	record WalletMember(long id, String code, String name) {
	}

	WalletMember get(String code) {
		return jdbc.sql("SELECT id, code, name FROM members WHERE code = :code").param("code", code)
			.query(WalletMember.class).optional().orElseThrow(() -> ApiException.notFound("Member not found"));
	}

}
