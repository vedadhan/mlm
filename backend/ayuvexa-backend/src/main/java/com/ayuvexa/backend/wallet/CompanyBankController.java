package com.ayuvexa.backend.wallet;

import java.util.List;

import com.ayuvexa.backend.auth.SignedIn;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The company accounts that members pay into. */
@RestController
class CompanyBankController {

	private final JdbcClient jdbc;

	CompanyBankController(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	record CompanyBank(String id, String bankName, String accountName, String accountNumber, String ifsc,
			String branch, String upi, boolean active) {
	}

	@SignedIn
	@GetMapping("/company-banks")
	List<CompanyBank> companyBanks() {
		return jdbc.sql("""
				SELECT code AS id, bank_name, account_name, account_number, ifsc, COALESCE(branch, '') AS branch,
				       COALESCE(upi, '') AS upi, active
				FROM company_banks WHERE active ORDER BY code""").query(CompanyBank.class).list();
	}

}
