package com.ayuvexa.backend.member;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import com.ayuvexa.backend.common.BusinessTime;
import com.ayuvexa.backend.common.error.ApiException;
import org.springframework.http.HttpStatus;

/** The checks of the website's forms ({@code utils/validation.js}, {@code memberFields.js}), repeated here. */
class MemberRules {

	private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
	private static final Pattern MOBILE = Pattern.compile("[6-9]\\d{9}");
	private static final Pattern PINCODE = Pattern.compile("[1-9]\\d{5}");
	private static final Pattern PAN = Pattern.compile("[A-Z]{5}\\d{4}[A-Z]");
	private static final Pattern IFSC = Pattern.compile("[A-Z]{4}0[A-Z0-9]{6}");
	private static final Pattern ACCOUNT = Pattern.compile("\\d{9,18}");

	private final Clock clock;
	private final Map<String, String> errors = new LinkedHashMap<>();

	MemberRules(Clock clock) {
		this.clock = clock;
	}

	/** Trims and normalises the values, and checks those that were sent. */
	ProfileInput clean(ProfileInput in) {
		String name = trim(in.name());
		check("name", name != null && name.length() < 3, "Enter the full name");
		String email = lower(trim(in.email()));
		check("email", email != null && !EMAIL.matcher(email).matches(), "Enter a valid email address");
		String mobile = trim(in.mobile());
		check("mobile", mobile != null && !MOBILE.matcher(mobile).matches(), "Enter a valid 10-digit mobile number");
		LocalDate adult = BusinessTime.today(clock).minusYears(18);
		check("dob", in.dob() != null && in.dob().isAfter(adult), "Member must be at least 18 years old");
		check("dob", in.dob() != null && in.dob().getYear() < 1900, "Enter a valid date of birth");
		String pincode = trim(in.pincode());
		check("pincode", given(pincode) && !PINCODE.matcher(pincode).matches(), "Enter a valid 6-digit PIN code");
		String pan = upper(trim(in.pan()));
		check("pan", given(pan) && !PAN.matcher(pan).matches(), "Enter a valid PAN, e.g. ABCDE1234F");
		String fatherName = trim(in.fatherName());
		String altPhone = trim(in.altPhone());
		String gender = trim(in.gender());
		String address = trim(in.address());
		String city = trim(in.city());
		String state = trim(in.state());
		length("name", name, 120);
		length("email", email, 160);
		length("gender", gender, 10);
		length("fatherName", fatherName, 120);
		length("altPhone", altPhone, 15);
		length("address", address, 255);
		length("city", city, 80);
		length("state", state, 80);
		return new ProfileInput(name, email, mobile, in.dob(), gender, fatherName, altPhone, address, city, state,
				pincode, pan, upper(trim(in.sponsorId())), lower(trim(in.position())), clean(in.bank()),
				clean(in.nominee()));
	}

	private ProfileInput.BankInput clean(ProfileInput.BankInput in) {
		if (in == null) {
			return null;
		}
		String number = trim(in.accountNumber());
		check("accountNumber", given(number) && !ACCOUNT.matcher(number).matches(), "Enter a valid account number");
		String ifsc = upper(trim(in.ifsc()));
		check("ifsc", given(ifsc) && !IFSC.matcher(ifsc).matches(), "Enter a valid IFSC code");
		String type = upper(trim(in.accountType()));
		check("accountType", given(type) && !type.equals("SAVINGS") && !type.equals("CURRENT"),
				"Account type must be savings or current");
		var bank = new ProfileInput.BankInput(trim(in.accountName()), number, type, ifsc, trim(in.bankName()),
				trim(in.branch()));
		length("accountName", bank.accountName(), 120);
		length("bankName", bank.bankName(), 120);
		length("branch", bank.branch(), 160);
		return bank;
	}

	private ProfileInput.NomineeInput clean(ProfileInput.NomineeInput in) {
		if (in == null) {
			return null;
		}
		var nominee = new ProfileInput.NomineeInput(trim(in.name()), trim(in.relation()));
		length("nomineeName", nominee.name(), 120);
		length("nomineeRelation", nominee.relation(), 30);
		return nominee;
	}

	void require(String field, Object value, String message) {
		check(field, value == null || value instanceof String text && text.isBlank(), message);
	}

	void requirePosition(String position) {
		check("position", !"left".equals(position) && !"right".equals(position), "Select a placement side");
	}

	void throwIfInvalid() {
		if (!errors.isEmpty()) {
			throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, String.join(". ", errors.values()), errors);
		}
	}

	private void length(String field, String value, int max) {
		check(field, value != null && value.length() > max, "Use at most " + max + " characters");
	}

	private void check(String field, boolean wrong, String message) {
		if (wrong) {
			errors.putIfAbsent(field, message);
		}
	}

	private static boolean given(String value) {
		return value != null && !value.isEmpty();
	}

	private static String trim(String value) {
		return value == null ? null : value.trim();
	}

	private static String lower(String value) {
		return value == null ? null : value.toLowerCase(Locale.ROOT);
	}

	private static String upper(String value) {
		return value == null ? null : value.toUpperCase(Locale.ROOT);
	}

}
