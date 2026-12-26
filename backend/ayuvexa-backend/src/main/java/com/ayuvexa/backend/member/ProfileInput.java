package com.ayuvexa.backend.member;

import java.time.LocalDate;

/** Profile fields from a form. A null field was not sent and is left as it is. */
public record ProfileInput(String name, String email, String mobile, LocalDate dob, String gender, String fatherName,
		String altPhone, String address, String city, String state, String pincode, String pan, String sponsorId,
		String position, BankInput bank, NomineeInput nominee) {

	public record BankInput(String accountName, String accountNumber, String accountType, String ifsc, String bankName,
			String branch) {
	}

	public record NomineeInput(String name, String relation) {
	}

}
