package com.ayuvexa.backend.wallet;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import com.ayuvexa.backend.Api;
import com.ayuvexa.backend.Api.Reply;
import com.ayuvexa.backend.ApiTest;
import com.ayuvexa.backend.common.BusinessTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

@ApiTest
class WalletApiTest {

	private static final AtomicInteger SEQUENCE = new AtomicInteger();

	@LocalServerPort
	int port;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	WalletLedger ledger;

	@Autowired
	TransactionTemplate transaction;

	Api api;
	String admin;
	String me;
	String token;

	@BeforeEach
	void setUp() {
		api = new Api(port);
		admin = api.adminLogin("ADMIN", "12345").text("token");
		me = member();
		token = signIn(me);
	}

	/** Whatever a test did, every balance must equal its ledger, and each entry the running total. */
	@AfterEach
	void booksBalance() {
		assertThat(jdbc.sql("""
				SELECT count(*) FROM wallets w WHERE balance <> (
				  SELECT COALESCE(SUM(CASE e.type WHEN 'CREDIT' THEN e.amount ELSE -e.amount END), 0)
				  FROM wallet_entries e WHERE e.wallet_id = w.id)""").query(Integer.class).single()).isZero();
		assertThat(jdbc.sql("""
				SELECT count(*) FROM (SELECT balance_after, SUM(CASE type WHEN 'CREDIT' THEN amount ELSE -amount END)
				  OVER (PARTITION BY wallet_id ORDER BY id) AS running FROM wallet_entries) e
				WHERE balance_after <> running""").query(Integer.class).single()).isZero();
	}

	// ---------- fund requests ----------

	@Test
	void anApprovedFundRequestIsCreditedOnce() {
		Reply sent = post("/fund-requests", "{\"amount\":\"2500\",\"mode\":\"UPI\",\"utr\":\" upi 85879%d \"}".formatted(next()));
		assertThat(sent.status()).isEqualTo(201);
		assertThat(sent.text("status")).isEqualTo("pending");
		assertThat(sent.text("utr")).startsWith("UPI85879");
		assertThat(amount("/topup-wallet", "pendingRequests")).isEqualTo(2500);
		assertThat(amount("/topup-wallet", "balance")).isZero();

		String path = "/admin/fund-requests/" + sent.text("id") + "/review";
		List<Integer> statuses = IntStream.range(0, 5).parallel()
			.mapToObj(i -> api.send("PUT", path, "{\"status\":\"approved\"}", admin).status()).toList();
		assertThat(statuses).filteredOn(s -> s == 200).hasSize(1);
		assertThat(statuses).filteredOn(s -> s == 409).hasSize(4);
		assertThat(amount("/topup-wallet", "balance")).isEqualTo(2500);
		assertThat(amount("/topup-wallet", "credited")).isEqualTo(2500);
		assertThat(amount("/wallet", "balance")).isZero();
		var entry = get("/topup-wallet/ledger").body().get(0);
		assertThat(entry.get("id").asString()).startsWith("TOP");
		assertThat(entry.get("source").asString()).isEqualTo("fund-request");
		assertThat(entry.get("balance").asInt()).isEqualTo(2500);
	}

	@Test
	void fundRequestsAreCheckedAndAReferenceWorksOnce() {
		String utr = "NEFT" + next() + "00";
		String body = "{\"amount\":500,\"mode\":\"NEFT\",\"utr\":\"%s\"}".formatted(utr);
		assertThat(message("/fund-requests", body.replace("500", "99"))).isEqualTo("Minimum amount is ₹100");
		assertThat(message("/fund-requests", body.replace("\"NEFT\"", "\"CASH\""))).isEqualTo("Select a payment mode");
		assertThat(message("/fund-requests", body.replace(utr, "12"))).contains("UTR");
		Reply first = post("/fund-requests", body);
		assertThat(message("/fund-requests", body.replace(utr, utr.toLowerCase()))).contains("already been submitted");
		api.send("PUT", "/admin/fund-requests/" + first.text("id") + "/review", "{\"status\":\"rejected\"}", admin);
		assertThat(amount("/topup-wallet", "balance")).isZero();
		assertThat(post("/fund-requests", body).status()).isEqualTo(201);
	}

	@Test
	void aReceiptBelongsToOnePendingRequest() {
		Reply sent = post("/fund-requests", "{\"amount\":500,\"mode\":\"UPI\",\"utr\":\"RECEIPT%d\"}".formatted(next()));
		assertThat(sent.body().get("receiptUrl").isNull()).isTrue();
		String path = "/members/" + me + "/fund-requests/" + sent.text("id") + "/receipt";
		byte[] pdf = "%PDF-1.4 paid".getBytes();
		assertThat(api.get(path, token).status()).isEqualTo(404);
		assertThat(api.upload(path, "receipt.exe", pdf, token).status()).isEqualTo(422);
		assertThat(api.upload(path, "receipt.pdf", pdf, token).text("receiptUrl")).isEqualTo("/api" + path);
		assertThat(api.get(path, token).raw().body()).isEqualTo("%PDF-1.4 paid");
		assertThat(api.get(path, admin).status()).isEqualTo(200);
		assertThat(api.get("/admin/fund-requests?status=pending", admin).raw().body()).contains(path);

		String other = member();
		String otherToken = signIn(other);
		String asOwn = path.replace(me, other);
		assertThat(api.get(path, otherToken).status()).isEqualTo(403);
		assertThat(api.get(asOwn, otherToken).status()).isEqualTo(404);
		assertThat(api.upload(asOwn, "receipt.pdf", pdf, otherToken).status()).isEqualTo(404);

		api.send("PUT", "/admin/fund-requests/" + sent.text("id") + "/review", "{\"status\":\"rejected\",\"remark\":\"No\"}", admin);
		assertThat(api.upload(path, "receipt.pdf", pdf, token).status()).isEqualTo(409);
	}

	// ---------- transfers and conversions ----------

	@Test
	void aTransferMovesTopUpFunds() {
		String other = member();
		fund(me, WalletType.TOPUP, "1000");
		Reply sent = post("/transfers", "{\"toId\":\"%s\",\"amount\":\"300.50\",\"remark\":\"Kit\"}".formatted(other.toLowerCase()));
		assertThat(sent.status()).isEqualTo(201);
		assertThat(sent.body().propertyNames()).containsExactlyInAnyOrder("id", "fromId", "fromName", "toId",
				"toName", "amount", "date", "remark", "direction");
		assertThat(sent.text("toId")).isEqualTo(other);
		assertThat(amount("/topup-wallet", "balance")).isEqualTo(699.5);
		assertThat(balance(other, "TOPUP")).isEqualTo("300.50");
		assertThat(get("/transfers").body()).hasSize(1);
		String receiver = signIn(other);
		assertThat(api.get("/members/" + other + "/transfers", receiver).body()).isEmpty();
		for (String direction : List.of("received", "all")) {
			Reply received = api.get("/members/" + other + "/transfers?direction=" + direction, receiver);
			assertThat(received.body()).hasSize(1);
			assertThat(received.body().get(0).get("fromId").asString()).isEqualTo(me);
			assertThat(received.body().get(0).get("direction").asString()).isEqualTo("received");
		}
		assertThat(get("/transfers?direction=received").body()).isEmpty();
		assertThat(get("/transfers?direction=up").status()).isEqualTo(422);
	}

	@Test
	void moneyNeverMovesOnABadAmount() {
		String other = member();
		fund(me, WalletType.TOPUP, "1000");
		fund(me, WalletType.INCOME, "1000");
		fund(other, WalletType.TOPUP, "1000");
		for (String bad : List.of("-100", "0", "0.001", "1000.01", "1e30", "1e999999999", "null", "\"\"", "\"abc\"")) {
			Reply transfer = post("/transfers", "{\"toId\":\"%s\",\"amount\":%s}".formatted(other, bad));
			assertThat(transfer.status()).as(bad).isIn(400, 422);
			assertThat(post("/conversions", "{\"amount\":%s}".formatted(bad)).status()).as(bad).isIn(400, 422);
			assertThat(post("/withdrawals", "{\"amount\":%s}".formatted(bad)).status()).as(bad).isIn(400, 422);
		}
		assertThat(message("/transfers", "{\"toId\":\"%s\",\"amount\":10}".formatted(me))).isEqualTo("You cannot transfer to your own ID");
		assertThat(post("/transfers", "{\"toId\":\"AYU999999\",\"amount\":10}").status()).isEqualTo(404);
		assertThat(balance(me, "TOPUP")).isEqualTo("1000.00");
		assertThat(balance(me, "INCOME")).isEqualTo("1000.00");
		assertThat(balance(other, "TOPUP")).isEqualTo("1000.00");
	}

	@Test
	void simultaneousTransfersCannotOverspend() {
		String other = member();
		fund(me, WalletType.TOPUP, "500");
		String body = "{\"toId\":\"%s\",\"amount\":100}".formatted(other);
		List<Integer> statuses = IntStream.range(0, 12).parallel().mapToObj(i -> post("/transfers", body).status()).toList();
		assertThat(statuses).filteredOn(s -> s == 201).hasSize(5);
		assertThat(statuses).filteredOn(s -> s == 422).hasSize(7);
		assertThat(balance(me, "TOPUP")).isEqualTo("0.00");
		assertThat(balance(other, "TOPUP")).isEqualTo("500.00");
	}

	@Test
	void oppositeTransfersDoNotDeadlock() {
		String other = member();
		String otherToken = signIn(other);
		fund(me, WalletType.TOPUP, "1000");
		fund(other, WalletType.TOPUP, "1000");
		List<Integer> statuses = IntStream.range(0, 30).parallel().mapToObj(i -> i % 2 == 0
				? api.post("/members/" + me + "/transfers", "{\"toId\":\"%s\",\"amount\":10}".formatted(other), token).status()
				: api.post("/members/" + other + "/transfers", "{\"toId\":\"%s\",\"amount\":10}".formatted(me), otherToken).status())
			.toList();
		assertThat(statuses).containsOnly(201);
		assertThat(balance(me, "TOPUP")).isEqualTo("1000.00");
	}

	@Test
	void incomeMovesToTheTopUpWallet() {
		fund(me, WalletType.INCOME, "800");
		Reply done = post("/conversions", "{\"amount\":500}");
		assertThat(done.status()).isEqualTo(201);
		assertThat(done.text("id")).startsWith("CNV");
		assertThat(balance(me, "INCOME")).isEqualTo("300.00");
		assertThat(balance(me, "TOPUP")).isEqualTo("500.00");
		assertThat(message("/conversions", "{\"amount\":301}")).isEqualTo("Insufficient wallet balance");
		assertThat(get("/conversions").body()).hasSize(1);
	}

	// ---------- withdrawals ----------

	@Test
	void aWithdrawalNeedsKycAndABankAccount() {
		fund(me, WalletType.INCOME, "5000");
		assertThat(message("/withdrawals", "{\"amount\":499}")).isEqualTo("Minimum withdrawal is ₹500");
		assertThat(message("/withdrawals", "{\"amount\":500}")).contains("Complete your KYC");
		approveKyc(me);
		assertThat(message("/withdrawals", "{\"amount\":500}")).contains("bank details");
		addBank(me);
		assertThat(message("/withdrawals", "{\"amount\":5001}")).isEqualTo("Insufficient wallet balance");
		assertThat(balance(me, "INCOME")).isEqualTo("5000.00");
		assertThat(post("/withdrawals", "{\"amount\":500}").status()).isEqualTo(201);
	}

	@Test
	void aWithdrawalIsPaidOrGivenBack() {
		readyToWithdraw("5000");
		Reply sent = post("/withdrawals", "{\"amount\":2010}");
		assertThat(sent.body().get("charges").asInt()).isEqualTo(101); // 100.50 rounds up
		assertThat(sent.body().get("net").asInt()).isEqualTo(1909);
		assertThat(sent.body().has("bank")).isFalse();
		assertThat(balance(me, "INCOME")).isEqualTo("2990.00");
		assertThat(amount("/wallet", "pendingWithdrawal")).isEqualTo(2010);
		assertThat(stored(sent.text("id"))).doesNotContain("50100234567812");

		// The account is the one the member had when asking, even if it changes afterwards
		api.send("PATCH", "/admin/members/" + me, "{\"bank\":{\"accountNumber\":\"999999999999\"}}", admin);
		assertThat(get("/withdrawals").body().get(0).at("/bank/accountNumber").asString()).isEqualTo("50100234567812");
		LocalDate today = LocalDate.now(BusinessTime.ZONE);
		String mine = "/admin/withdrawals?memberId=" + me.toLowerCase() + "&from=";
		assertThat(api.get(mine + today + "&to=" + today, admin).body()).hasSize(1);
		assertThat(api.get(mine + today.plusDays(1), admin).body()).isEmpty();
		String path = "/admin/withdrawals/" + sent.text("id") + "/review";
		Reply paid = api.send("PUT", path, "{\"status\":\"approved\",\"remark\":null,\"utr\":\"HDFCN52026\"}", admin);
		assertThat(paid.text("utr")).isEqualTo("HDFCN52026");
		assertThat(paid.body().at("/bank/accountNumber").asString()).isEqualTo("50100234567812");
		assertThat(paid.body().get("processedAt").isNull()).isFalse();
		assertThat(api.send("PUT", path, "{\"status\":\"rejected\",\"remark\":\"x\"}", admin).status()).isEqualTo(409);

		Reply second = post("/withdrawals", "{\"amount\":1000}");
		String secondPath = "/admin/withdrawals/" + second.text("id") + "/review";
		assertThat(api.send("PUT", secondPath, "{\"status\":\"rejected\"}", admin).status()).isEqualTo(422);
		assertThat(api.send("PUT", secondPath, "{\"status\":\"maybe\"}", admin).status()).isEqualTo(422);
		assertThat(balance(me, "INCOME")).isEqualTo("1990.00");
		api.send("PUT", secondPath, "{\"status\":\"rejected\",\"remark\":\"Bank details mismatch\"}", admin);
		assertThat(balance(me, "INCOME")).isEqualTo("2990.00");
		assertThat(get("/withdrawals").body().get(0).get("remark").asString()).isEqualTo("Bank details mismatch");
		assertThat(get("/wallet/ledger").body().get(0).get("source").asString()).isEqualTo("withdrawal-reversal");
	}

	@Test
	void approvingWithoutAReferenceGeneratesOne() {
		readyToWithdraw("1000");
		String id = post("/withdrawals", "{\"amount\":600}").text("id");
		Reply paid = api.send("PUT", "/admin/withdrawals/" + id + "/review", "{\"status\":\"approved\"}", admin);
		assertThat(paid.text("utr")).isEqualTo("PAY" + id.substring(3));
	}

	@Test
	void aWithdrawalBlockStopsMoneyLeaving() {
		String other = member();
		readyToWithdraw("5000");
		fund(me, WalletType.TOPUP, "500");
		api.send("PUT", "/admin/members/" + me + "/restrictions", "{\"login\":false,\"payout\":false,\"withdrawal\":true}", admin);
		assertThat(post("/withdrawals", "{\"amount\":500}").status()).isEqualTo(403);
		assertThat(post("/conversions", "{\"amount\":500}").status()).isEqualTo(403);
		assertThat(post("/transfers", "{\"toId\":\"%s\",\"amount\":10}".formatted(other)).status()).isEqualTo(403);
		assertThat(get("/wallet").status()).isEqualTo(200);
	}

	// ---------- repeated requests ----------

	@Test
	void aRepeatedKeyMovesMoneyOnce() {
		String other = member();
		fund(me, WalletType.TOPUP, "1000");
		String body = "{\"toId\":\"%s\",\"amount\":100}".formatted(other);
		List<Reply> replies = IntStream.range(0, 6).parallel().mapToObj(i -> withKey("key-1", "/transfers", body)).toList();
		assertThat(replies).allSatisfy(reply -> assertThat(reply.status()).isEqualTo(201));
		assertThat(replies.stream().map(reply -> reply.text("id")).distinct()).hasSize(1);
		assertThat(balance(me, "TOPUP")).isEqualTo("900.00");

		assertThat(withKey("key-1", "/transfers", body.replace("100}", "200}")).status()).isEqualTo(422);
		assertThat(withKey("key-2", "/transfers", body).status()).isEqualTo(201);
		assertThat(balance(me, "TOPUP")).isEqualTo("800.00");
		// Another member may use the same key
		assertThat(api.send("POST", "/members/" + other + "/transfers", body.replace(other, me), signIn(other), "Idempotency-Key", "key-1").status()).isEqualTo(201);
	}

	@Test
	void aFailedRequestCanBeRetriedWithTheSameKey() {
		String other = member();
		String body = "{\"toId\":\"%s\",\"amount\":100}".formatted(other);
		assertThat(withKey("retry", "/transfers", body).status()).isEqualTo(422);
		fund(me, WalletType.TOPUP, "100");
		assertThat(withKey("retry", "/transfers", body).status()).isEqualTo(201);
	}

	// ---------- reports and access ----------

	@Test
	void ledgerAndTransactionsCanBeFiltered() {
		String other = member();
		fund(me, WalletType.TOPUP, "1000");
		String transfer = post("/transfers", "{\"toId\":\"%s\",\"amount\":100}".formatted(other)).text("id");
		assertThat(get("/topup-wallet/ledger").body()).hasSize(2);
		assertThat(get("/topup-wallet/ledger?type=debit").body()).hasSize(1);
		assertThat(get("/topup-wallet/ledger?source=transfer").body()).hasSize(1);
		assertThat(get("/topup-wallet/ledger?to=2020-01-01").body()).isEmpty();
		assertThat(get("/topup-wallet/ledger?from=2020-01-01").body()).hasSize(2);

		var mine = api.get("/admin/transactions?category=Transfer&memberId=" + me, admin).body();
		assertThat(mine).hasSize(1);
		assertThat(mine.get(0).get("id").asString()).isEqualTo(transfer + "-D");
		assertThat(api.get("/admin/transactions?category=Transfer&memberId=" + other, admin).body().get(0).get("id").asString())
			.isEqualTo(transfer + "-C");
		var all = api.get("/admin/transactions", admin).body();
		assertThat(all.valueStream().map(row -> row.get("id").asString())).doesNotHaveDuplicates();
	}

	@Test
	void walletsArePrivate() {
		for (String path : List.of("/wallet", "/wallet/ledger", "/topup-wallet", "/topup-wallet/ledger", "/conversions",
				"/fund-requests", "/transfers", "/withdrawals")) {
			assertThat(get(path).status()).as(path).isEqualTo(200);
			assertThat(api.get("/members/AYU100245" + path, token).status()).as(path).isEqualTo(403);
			assertThat(api.get("/members/" + me + path, admin).status()).as(path).isEqualTo(403);
			assertThat(api.get("/members/" + me + path, null).status()).as(path).isEqualTo(401);
		}
		for (String path : List.of("/admin/withdrawals", "/admin/fund-requests", "/admin/transactions")) {
			assertThat(api.get(path, admin).status()).as(path).isEqualTo(200);
			assertThat(api.get(path, token).status()).as(path).isEqualTo(403);
		}
		assertThat(api.send("PUT", "/admin/fund-requests/FR1/review", "{\"status\":\"approved\"}", token).status()).isEqualTo(403);
	}

	@Test
	void companyBanksShowActiveAccountsOnly() {
		var banks = api.get("/company-banks", token).body();
		assertThat(banks).hasSize(1);
		assertThat(banks.get(0).propertyNames()).containsExactlyInAnyOrder("id", "bankName", "accountName", "accountNumber",
				"ifsc", "branch", "upi", "active");
		assertThat(api.get("/company-banks", null).status()).isEqualTo(401);
	}

	// ---------- helpers ----------

	private static int next() {
		return SEQUENCE.incrementAndGet();
	}

	private String member() {
		int n = next();
		Reply reply = api.post("/admin/members", """
				{"profile":{"name":"Wallet %d","email":"wallet%d@example.com","mobile":"7%09d","position":"left"},
				 "login":{"password":"Start@1234","mustChangePassword":false}}""".formatted(n, n, n), admin);
		assertThat(reply.status()).as(reply.raw().body()).isEqualTo(201);
		return reply.body().at("/member/id").asString();
	}

	private String signIn(String id) {
		return api.login(id, "Start@1234").text("token");
	}

	private void fund(String member, WalletType type, String amount) {
		long id = jdbc.sql("SELECT id FROM members WHERE code = :c").param("c", member).query(Long.class).single();
		transaction.executeWithoutResult(status -> ledger.credit(id, type, new BigDecimal(amount),
				new WalletLedger.Event("adjustment", "TEST" + next(), "Test funds")));
	}

	private void readyToWithdraw(String balance) {
		fund(me, WalletType.INCOME, balance);
		approveKyc(me);
		addBank(me);
	}

	private void approveKyc(String member) {
		jdbc.sql("UPDATE members SET kyc_status = 'APPROVED' WHERE code = :c").param("c", member).update();
	}

	private void addBank(String member) {
		api.send("PATCH", "/admin/members/" + member,
				"{\"bank\":{\"accountName\":\"Test\",\"accountNumber\":\"50100234567812\",\"ifsc\":\"HDFC0001234\",\"bankName\":\"HDFC Bank\"}}", admin);
	}

	private Reply get(String path) {
		return api.get("/members/" + me + path, token);
	}

	private Reply post(String path, String body) {
		return api.post("/members/" + me + path, body, token);
	}

	private Reply withKey(String key, String path, String body) {
		return api.send("POST", "/members/" + me + path, body, token, "Idempotency-Key", key);
	}

	private String message(String path, String body) {
		Reply reply = post(path, body);
		assertThat(reply.status()).isEqualTo(422);
		return reply.text("message");
	}

	private double amount(String path, String field) {
		return get(path).body().get(field).asDouble();
	}

	private String balance(String member, String type) {
		return jdbc.sql("SELECT balance::text FROM wallets w JOIN members m ON m.id = w.member_id WHERE m.code = :c AND w.type = :t")
			.param("c", member).param("t", type).query(String.class).single();
	}

	private String stored(String withdrawal) {
		return jdbc.sql("SELECT bank_snapshot::text FROM withdrawals WHERE code = :c").param("c", withdrawal).query(String.class).single();
	}

}
