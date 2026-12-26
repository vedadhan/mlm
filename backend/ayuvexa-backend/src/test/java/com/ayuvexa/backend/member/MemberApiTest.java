package com.ayuvexa.backend.member;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.ayuvexa.backend.Api;
import com.ayuvexa.backend.Api.Reply;
import com.ayuvexa.backend.ApiTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

@ApiTest
class MemberApiTest {

	private static final AtomicInteger SEQUENCE = new AtomicInteger();
	private static final byte[] PDF = "%PDF-1.4 test".getBytes(StandardCharsets.US_ASCII);
	private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0 };

	@LocalServerPort
	int port;

	@Autowired
	JdbcClient jdbc;

	Api api;
	String admin;

	@BeforeEach
	void signIn() {
		api = new Api(port);
		admin = api.adminLogin("ADMIN", "12345").text("token");
	}

	// ---------- joining ----------

	@Test
	void joinRequestBecomesAMemberWhoCanSignIn() {
		String sponsor = create("", "left");
		Person person = new Person();
		// joinBy and agree are extra fields of the website's form
		Reply sent = api.post("/join-requests", person.joinForm(sponsor.toLowerCase(), "right")
			.replace("}", ",\"joinBy\":\"sponsor\",\"agree\":true}"), null);
		assertThat(sent.status()).isEqualTo(201);
		assertThat(sent.text("status")).isEqualTo("pending");
		assertThat(sent.text("sponsorId")).isEqualTo(sponsor);
		assertThat(sent.text("dob")).isEqualTo("1990-03-10");
		assertThat(sent.body().has("reviewedAt")).isFalse();
		assertThat(sent.body().get("memberId").isNull()).isTrue();

		Reply approved = api.post("/admin/join-requests/" + sent.text("id") + "/approve",
				"{\"password\":\"\",\"mustChangePassword\":true}", admin);
		assertThat(approved.status()).isEqualTo(200);
		String id = approved.body().at("/member/id").asString();
		assertThat(id).matches("AYU\\d{6}");
		assertThat(approved.body().at("/member/parentId").asString()).isEqualTo(sponsor);
		assertThat(approved.body().at("/member/hasLogin").asBoolean()).isTrue();
		assertThat(approved.body().at("/request/status").asString()).isEqualTo("approved");
		assertThat(approved.body().at("/request/memberId").asString()).isEqualTo(id);
		String password = approved.body().at("/credentials/password").asString();
		assertThat(password).hasSize(10);

		Reply login = api.login(id, password);
		assertThat(login.status()).isEqualTo(200);
		assertThat(login.body().get("mustChangePassword").asBoolean()).isTrue();
		assertThat(count("wallets w JOIN members m ON m.id = w.member_id WHERE m.code = '" + id + "'")).isEqualTo(3);

		Reply again = api.post("/admin/join-requests/" + sent.text("id") + "/approve", "{}", admin);
		assertThat(again.status()).isEqualTo(409);
	}

	@Test
	void joinRequestsAreChecked() {
		Person person = new Person();
		assertThat(message(person.joinForm("AYU999999", "left"))).isEqualTo("Sponsor ID AYU999999 was not found");
		assertThat(message(person.joinForm("", "middle"))).isEqualTo("Select a placement side");
		assertThat(message(person.joinForm("", "left").replace("1990", "2020"))).contains("18 years");
		assertThat(message(person.joinForm("", "left").replace(person.mobile, "123"))).contains("10-digit mobile");
		assertThat(message("{}")).contains("Enter the full name").contains("Enter your city");
		assertThat(api.post("/join-requests", person.joinForm("", "left"), null).status()).isEqualTo(201);
		assertThat(message(person.joinForm("", "left"))).contains("already registered or awaiting approval");
	}

	@Test
	void rejectingFreesTheEmailForAnotherAttempt() {
		Person person = new Person();
		String id = api.post("/join-requests", person.joinForm("", "left"), null).text("id");
		Reply rejected = api.post("/admin/join-requests/" + id + "/reject", "{\"remark\":\"Could not verify identity\"}", admin);
		assertThat(rejected.text("status")).isEqualTo("rejected");
		assertThat(rejected.text("remark")).isEqualTo("Could not verify identity");
		assertThat(rejected.body().has("reviewedAt")).isTrue();
		assertThat(api.post("/join-requests", person.joinForm("", "left"), null).status()).isEqualTo(201);
	}

	@Test
	void approvalsAtTheSameMomentFormOneChain() {
		String sponsor = create("", "left");
		List<String> requests = IntStream.range(0, 6)
			.mapToObj(i -> api.post("/join-requests", new Person().joinForm(sponsor, "left"), null).text("id")).toList();
		// Every request is approved twice at once; only one of each pair may succeed
		List<Integer> statuses = Stream.concat(requests.stream(), requests.stream()).parallel()
			.map(id -> api.post("/admin/join-requests/" + id + "/approve", "{}", admin).status()).toList();
		assertThat(statuses).filteredOn(s -> s == 200).hasSize(6);
		assertThat(statuses).filteredOn(s -> s == 409).hasSize(6);
		var levels = api.get("/admin/genealogy/" + sponsor + "/levels", admin).body().get("levels");
		assertThat(levels).hasSize(6).allSatisfy(level -> assertThat(level.get("total").asInt()).isEqualTo(1));
		assertThat(api.get("/admin/members/" + sponsor, admin).body().get("leftCount").asInt()).isEqualTo(6);
	}

	@Test
	void lookupGivesOnlyTheName() {
		Reply reply = api.get("/members/ayu100245/lookup", null);
		assertThat(reply.raw().body()).isEqualTo("{\"id\":\"AYU100245\",\"name\":\"Arjun Mehta\"}");
		assertThat(api.get("/members/AYU999999/lookup", null).status()).isEqualTo(404);
	}

	// ---------- administrators ----------

	@Test
	void aFailedCreationLeavesNothingBehind() {
		int before = count("members");
		Person person = new Person();
		Reply weak = api.post("/admin/members", person.createForm("", "left", "short"), admin);
		assertThat(weak.status()).isEqualTo(422);
		assertThat(weak.text("message")).isEqualTo("Use at least 8 characters");
		Reply clash = api.post("/admin/members", person.createForm("", "left", "").replace(person.email, "arjun.mehta@example.com"), admin);
		assertThat(clash.text("message")).isEqualTo("Email or mobile is already used by Arjun Mehta (AYU100245)");
		assertThat(count("members")).isEqualTo(before);
	}

	@Test
	void bankAndPanAreStoredEncryptedAndMaskedInTheAuditLog() {
		String id = create("", "left");
		Reply saved = patchAdmin(id, """
				{"pan":"abcpm1234k","bank":{"accountName":"Test","accountNumber":"50100234567812","ifsc":"hdfc0001234"}}""");
		assertThat(saved.text("pan")).isEqualTo("ABCPM1234K");
		assertThat(saved.body().at("/bank/accountNumber").asString()).isEqualTo("50100234567812");
		assertThat(saved.body().at("/bank/ifsc").asString()).isEqualTo("HDFC0001234");
		// A partial change keeps the rest
		Reply branch = patchAdmin(id, "{\"bank\":{\"branch\":\"Gomti Nagar\"}}");
		assertThat(branch.body().at("/bank/accountNumber").asString()).isEqualTo("50100234567812");
		assertThat(branch.body().at("/bank/branch").asString()).isEqualTo("Gomti Nagar");
		assertThat(patchAdmin(id, "{\"pan\":\"\"}").text("pan")).isEmpty();
		assertThat(patchAdmin(id, "{\"pan\":\"123\"}").status()).isEqualTo(422);

		String log = String.join("", jdbc.sql("SELECT before_data::text || after_data::text FROM audit_log WHERE entity_ref = :id AND action = 'member.update'")
			.param("id", id).query(String.class).list());
		assertThat(log).contains("******234K").contains("7812").doesNotContain("ABCPM1234K").doesNotContain("50100234567812");
		String raw = jdbc.sql("SELECT encode(b.account_encrypted, 'escape') FROM member_bank_accounts b JOIN members m ON m.id = b.member_id WHERE m.code = :id")
			.param("id", id).query(String.class).single();
		assertThat(raw).doesNotContain("50100234567812");
	}

	@Test
	void blockingAndPasswordResetEndSessions() {
		String id = create("", "left");
		String token = signInAs(id);
		Reply blocked = api.send("PUT", "/admin/members/" + id + "/restrictions", "{\"login\":true,\"payout\":false,\"withdrawal\":false}", admin);
		assertThat(blocked.body().at("/restrictions/login").asBoolean()).isTrue();
		assertThat(api.get("/auth/session", token).status()).isEqualTo(401);
		api.send("PUT", "/admin/members/" + id + "/restrictions", "{\"login\":false,\"payout\":false,\"withdrawal\":false}", admin);
		// Lifting the block does not bring the old session back
		assertThat(api.get("/auth/session", token).status()).isEqualTo(401);

		String second = signInAs(id);
		Reply reset = api.post("/admin/members/" + id + "/password", "{\"password\":\"Another-1\",\"mustChangePassword\":false}", admin);
		assertThat(reset.text("password")).isEqualTo("Another-1");
		assertThat(api.get("/auth/session", second).status()).isEqualTo(401);
		assertThat(api.login(id, "Another-1").status()).isEqualTo(200);
		assertThat(count("audit_log WHERE entity_ref = '" + id + "' AND (before_data::text LIKE '%Another-1%' OR after_data::text LIKE '%Another-1%')")).isZero();
	}

	@Test
	void statusChangesKeepTheFirstActivationDate() {
		String id = create("", "left");
		Reply active = api.send("PUT", "/admin/members/" + id + "/status", "{\"status\":\"active\"}", admin);
		assertThat(active.text("status")).isEqualTo("active");
		String since = active.text("activatedAt");
		api.send("PUT", "/admin/members/" + id + "/status", "{\"status\":\"inactive\"}", admin);
		assertThat(api.send("PUT", "/admin/members/" + id + "/status", "{\"status\":\"active\"}", admin).text("activatedAt")).isEqualTo(since);
		assertThat(api.send("PUT", "/admin/members/" + id + "/status", "{\"status\":\"gone\"}", admin).status()).isEqualTo(422);
	}

	@Test
	void membersCanBeFilteredAndPaged() {
		String id = create("", "left");
		Reply found = api.get("/admin/members?q=" + id.toLowerCase(), admin);
		assertThat(found.body()).hasSize(1);
		assertThat(found.body().at("/0/hasLogin").asBoolean()).isTrue();
		assertThat(api.get("/admin/members?q=%25", admin).body()).isEmpty();
		assertThat(api.get("/admin/members?status=active&q=" + id, admin).body()).isEmpty();
		assertThat(api.get("/admin/members?blocked=true&q=" + id, admin).body()).isEmpty();
		assertThat(api.get("/admin/members?from=2020-01-01&to=2020-01-02", admin).body()).isEmpty();
		Reply page = api.get("/admin/members?page=0&size=1", admin);
		assertThat(page.body()).hasSize(1);
		assertThat(page.body().at("/0/id").asString()).isEqualTo(id);
		assertThat(page.raw().headers().firstValue("X-Total-Count")).contains(String.valueOf(count("members")));
		assertThat(api.get("/admin/members?page=9999&size=100", admin).body()).isEmpty();
		assertThat(api.get("/admin/members?size=0", admin).status()).isEqualTo(422);
		assertThat(api.get("/admin/members?from=nonsense", admin).status()).isEqualTo(400);
	}

	@Test
	void everyAdminPathRefusesMembers() {
		String token = signInAs(create("", "left"));
		for (String path : List.of("/admin/members", "/admin/members/AYU100245", "/admin/join-requests", "/admin/kyc",
				"/admin/genealogy/roots", "/admin/genealogy/AYU100245", "/admin/genealogy/AYU100245/levels",
				"/admin/genealogy/AYU100245/bv-summary")) {
			assertThat(api.get(path, token).status()).as(path).isEqualTo(403);
			assertThat(api.get(path, null).status()).as(path).isEqualTo(401);
			assertThat(api.get(path, admin).status()).as(path).isEqualTo(200);
		}
		assertThat(api.post("/admin/members", "{}", token).status()).isEqualTo(403);
	}

	// ---------- members ----------

	@Test
	void aMemberEditsTheirProfileButNotTheirBankOrPan() {
		String id = create("", "left");
		String token = signInAs(id);
		Reply saved = api.send("PATCH", "/members/" + id,
				"{\"city\":\"Patna\",\"dob\":\"\",\"pan\":\"ABCPM1234K\",\"nominee\":{\"name\":\"Sneha\",\"relation\":\"Spouse\"}}", token);
		assertThat(saved.status()).isEqualTo(200);
		assertThat(saved.text("city")).isEqualTo("Patna");
		assertThat(saved.text("dob")).isEqualTo("1990-01-01");
		assertThat(saved.text("pan")).isEmpty();
		assertThat(saved.body().at("/nominee/relation").asString()).isEqualTo("Spouse");
		Reply bank = api.send("PATCH", "/members/" + id, "{\"bank\":{\"branch\":\"x\"}}", token);
		assertThat(bank.status()).isEqualTo(403);
		Reply taken = api.send("PATCH", "/members/" + id, "{\"mobile\":\"9876500245\"}", token);
		assertThat(taken.status()).isEqualTo(422);
		assertThat(taken.text("message")).doesNotContain("Arjun");
	}

	@Test
	void everyMemberPathIsLimitedToTheirOwnAccount() {
		String id = create("", "left");
		String token = signInAs(id);
		for (String path : List.of("", "/dashboard", "/rank-progress", "/downline", "/direct", "/levels", "/bv-summary")) {
			assertThat(api.get("/members/" + id + path, token).status()).as(path).isEqualTo(200);
			assertThat(api.get("/members/AYU100245" + path, token).status()).as(path).isEqualTo(403);
			assertThat(api.get("/members/" + id + path, admin).status()).as(path).isEqualTo(403);
			assertThat(api.get("/members/" + id + path, null).status()).as(path).isEqualTo(401);
		}
		assertThat(api.send("PATCH", "/members/AYU100245", "{\"city\":\"x\"}", token).status()).isEqualTo(403);
		assertThat(api.get("/members/AYU100245/kyc/pan/file", token).status()).isEqualTo(403);
	}

	@Test
	void aMemberSeesOnlyTheirOwnTree() {
		String top = create("", "left");
		String below = create(top, "left");
		String token = signInAs(top);
		Reply tree = api.get("/team/tree/" + top, token);
		assertThat(tree.body().at("/left/id").asString()).isEqualTo(below);
		assertThat(tree.body().get("right").isNull()).isTrue();
		assertThat(api.get("/team/tree/" + below, token).status()).isEqualTo(200);
		assertThat(api.get("/team/tree/AYU100245", token).status()).isEqualTo(403);
		assertThat(api.get("/team/tree/" + top, signInAs(below)).status()).isEqualTo(403);
		assertThat(api.get("/members/" + top + "/downline?side=up", token).status()).isEqualTo(422);
	}

	@Test
	void dashboardHidesPersonalDetailsOfOthersAndBlockedIncome() {
		String top = create("", "left");
		String below = create(top, "left");
		patchAdmin(below, "{\"pan\":\"ABCPM1234K\",\"address\":\"Secret street\"}");
		jdbc.sql("""
				INSERT INTO incomes (code, member_id, type, description, income_date, gross, tds, admin_charge, net, matched_bv, source_key)
				SELECT 'T' || :code, id, 'matching-bonus', 'Test', now(), 100, 2, 5, 93, 100, 'TEST:' || :code FROM members WHERE code = :code""")
			.param("code", top).update();
		String token = signInAs(top);
		Reply reply = api.get("/members/" + top + "/dashboard", token);
		var body = reply.body();
		assertThat(body.propertyNames()).containsExactlyInAnyOrder("member", "canViewIncome", "totalEarnings",
				"unpaidEarnings", "walletBalance", "topupBalance", "package", "team", "bv", "rank", "incomeSeries",
				"incomeByType", "recentIncomes", "recentJoinees");
		assertThat(body.get("totalEarnings").asInt()).isEqualTo(93);
		assertThat(body.get("incomeSeries")).hasSize(6);
		assertThat(body.at("/incomeSeries/5/value").asInt()).isEqualTo(93);
		assertThat(body.get("incomeByType")).hasSize(10);
		assertThat(body.at("/incomeByType/2/id").asString()).isEqualTo("matching-bonus");
		assertThat(body.at("/recentIncomes/0/matchedBv").asInt()).isEqualTo(100);
		assertThat(body.at("/recentIncomes/0").has("gift")).isFalse();
		assertThat(body.at("/team/total").asInt()).isEqualTo(1);
		assertThat(body.at("/recentJoinees/0/id").asString()).isEqualTo(below);
		assertThat(reply.raw().body()).doesNotContain("ABCPM1234K").doesNotContain("Secret street");

		api.send("PUT", "/admin/members/" + top + "/restrictions", "{\"login\":false,\"payout\":true,\"withdrawal\":false}", admin);
		var hidden = api.get("/members/" + top + "/dashboard", token).body();
		assertThat(hidden.get("canViewIncome").asBoolean()).isFalse();
		assertThat(hidden.get("totalEarnings").asInt()).isZero();
		assertThat(hidden.get("recentIncomes")).isEmpty();
	}

	// ---------- KYC ----------

	@Test
	void kycGoesFromUploadToApproval() {
		String id = create("", "left");
		String token = signInAs(id);
		String path = "/members/" + id + "/kyc/";
		Reply uploaded = api.upload(path + "pan", "C:\\\\docs\\\\pan.pdf", PDF, token);
		assertThat(uploaded.status()).isEqualTo(200);
		assertThat(uploaded.body().at("/pan/status").asString()).isEqualTo("pending");
		assertThat(uploaded.body().at("/pan/fileName").asString()).isEqualTo("pan.pdf");
		assertThat(uploaded.body().at("/bank/status").asString()).isEqualTo("not_uploaded");

		Reply file = api.get(path + "pan/file", admin);
		assertThat(file.status()).isEqualTo(200);
		assertThat(file.raw().body()).isEqualTo("%PDF-1.4 test");
		assertThat(file.raw().headers().firstValue("Content-Type")).contains("application/pdf");
		assertThat(count("audit_log WHERE action = 'kyc.view' AND entity_ref = '" + id + "'")).isEqualTo(1);
		assertThat(api.get("/admin/kyc?status=pending", admin).raw().body()).contains(id);

		Reply rejected = api.send("PUT", "/admin/kyc/" + id, "{\"status\":\"rejected\",\"documentId\":\"pan\",\"remark\":\"Not readable\"}", admin);
		assertThat(rejected.text("kycStatus")).isEqualTo("rejected");
		assertThat(rejected.body().at("/kyc/pan/remark").asString()).isEqualTo("Not readable");

		api.upload(path + "pan", "pan.png", PNG, token);
		api.upload(path + "aadhaar", "a.png", PNG, token);
		assertThat(api.send("PUT", "/admin/kyc/" + id, "{\"status\":\"approved\"}", admin).text("kycStatus")).isEqualTo("partial");
		assertThat(api.get("/admin/kyc", admin).raw().body()).as("still listed, so the approval can be seen").contains(id);
		assertThat(api.get("/admin/kyc?status=partial", admin).raw().body()).contains(id);
		assertThat(api.get("/admin/kyc?status=approved", admin).raw().body()).doesNotContain(id);
		api.upload(path + "bank", "b.png", PNG, token);
		assertThat(api.send("PUT", "/admin/kyc/" + id, "{\"status\":\"approved\"}", admin).text("kycStatus")).isEqualTo("approved");
		assertThat(api.upload(path + "bank", "b.png", PNG, token).status()).isEqualTo(409);
		assertThat(api.send("PUT", "/admin/kyc/" + id, "{\"status\":\"approved\"}", admin).status()).isEqualTo(409);
	}

	@Test
	void theIdCardShowsTheMembersPhoto() {
		String id = create("", "left");
		String token = signInAs(id);
		String path = "/members/" + id + "/photo";
		assertThat(api.get("/members/" + id, token).body().get("photoUrl").isNull()).isTrue();
		assertThat(api.get(path, token).status()).isEqualTo(404);
		assertThat(api.upload(path, "me.pdf", PDF, token).status()).isEqualTo(422);
		String url = api.upload(path, "me.png", PNG, token).text("photoUrl");
		assertThat(url).startsWith("/api" + path + "?v=");
		assertThat(api.get("/admin/members/" + id, admin).text("photoUrl")).isEqualTo(url);
		assertThat(api.get(path, admin).raw().headers().firstValue("Content-Type")).contains("image/png");
		assertThat(api.upload(path, "me.png", PNG, token).text("photoUrl")).isNotEqualTo(url);
		assertThat(api.get(path, signInAs(create("", "left"))).status()).isEqualTo(403);
	}

	@Test
	void kycRefusesOtherFiles() {
		String id = create("", "left");
		String token = signInAs(id);
		String path = "/members/" + id + "/kyc/pan";
		assertThat(api.upload(path, "pan.pdf", "<script>".getBytes(), token).text("message")).isEqualTo("Upload a JPG, PNG or PDF file");
		assertThat(api.upload(path, "pan.html", PDF, token).status()).isEqualTo(422);
		assertThat(api.upload(path, "pan.pdf", new byte[0], token).status()).isEqualTo(422);
		byte[] large = Arrays.copyOf(PDF, 2 * 1024 * 1024 + 1);
		Reply tooLarge = api.upload(path, "pan.pdf", large, token);
		assertThat(tooLarge.status()).isEqualTo(422);
		assertThat(tooLarge.text("message")).isEqualTo("The file must be 2 MB or smaller");
		assertThat(api.upload(path, "pan.pdf", Arrays.copyOf(PDF, 2 * 1024 * 1024), token).status()).isEqualTo(200);
		assertThat(api.upload("/members/" + id + "/kyc/passport", "p.pdf", PDF, token).status()).isEqualTo(404);
		assertThat(api.get("/members/" + id + "/kyc/bank/file", token).status()).isEqualTo(404);
	}

	// ---------- helpers ----------

	private static class Person {

		final int n = SEQUENCE.incrementAndGet();
		final String email = "person" + n + "@example.com";
		final String mobile = "6%09d".formatted(n);

		String joinForm(String sponsor, String side) {
			return """
					{"name":"Person %d","email":"%s","mobile":"%s","dob":"1990-03-10","gender":"Male","city":"Ranchi",
					 "state":"Jharkhand","pincode":"226001","sponsorId":"%s","position":"%s"}""".formatted(n, email, mobile, sponsor, side);
		}

		String createForm(String sponsor, String side, String password) {
			return """
					{"profile":{"name":"Person %d","email":"%s","mobile":"%s","dob":"1990-01-01","gender":"Male","address":"",
					 "city":"Lucknow","state":"Uttar Pradesh","pincode":"226001","pan":"","sponsorId":"%s","position":"%s",
					 "bank":{"accountName":"","accountNumber":"","ifsc":"","bankName":"","branch":""},
					 "nominee":{"name":"","relation":""}},
					 "login":{"password":"%s","mustChangePassword":false}}""".formatted(n, email, mobile, sponsor, side, password);
		}

	}

	private String create(String sponsor, String side) {
		Reply reply = api.post("/admin/members", new Person().createForm(sponsor, side, "Start@1234"), admin);
		assertThat(reply.status()).as(reply.raw().body()).isEqualTo(201);
		return reply.body().at("/member/id").asString();
	}

	private String signInAs(String id) {
		return api.login(id, "Start@1234").text("token");
	}

	private Reply patchAdmin(String id, String body) {
		return api.send("PATCH", "/admin/members/" + id, body, admin);
	}

	private String message(String joinForm) {
		Reply reply = api.post("/join-requests", joinForm, null);
		assertThat(reply.status()).isEqualTo(422);
		return reply.text("message");
	}

	private int count(String from) {
		return jdbc.sql("SELECT count(*) FROM " + from).query(Integer.class).single();
	}

}
