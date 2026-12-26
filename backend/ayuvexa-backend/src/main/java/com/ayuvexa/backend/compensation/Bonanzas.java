package com.ayuvexa.backend.compensation;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import com.ayuvexa.backend.auth.CurrentUser;
import com.ayuvexa.backend.common.AuditLog;
import com.ayuvexa.backend.common.Json;
import com.ayuvexa.backend.common.error.ApiException;
import com.ayuvexa.backend.compensation.Incomes.NewIncome;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Rewards for offers and contests, which an administrator enters by hand. */
@Service
public class Bonanzas {

	private static final int MAX_MEMBERS = 1_000;

	private final JdbcClient jdbc;
	private final Incomes incomes;
	private final IncomeReader reader;
	private final AuditLog audit;

	Bonanzas(JdbcClient jdbc, Incomes incomes, IncomeReader reader, AuditLog audit) {
		this.jdbc = jdbc;
		this.incomes = incomes;
		this.reader = reader;
		this.audit = audit;
	}

	private record Winner(long id, String code) {
	}

	/** The same amount for everyone; naming a member twice does not pay twice. All or nobody. */
	@Transactional
	public List<Income> create(CurrentUser admin, List<String> memberIds, BigDecimal gross, String description) {
		Set<String> codes = new LinkedHashSet<>();
		for (String id : memberIds == null ? List.<String>of() : memberIds) {
			codes.add(Json.blankIfNull(id).trim().toUpperCase(Locale.ROOT));
		}
		if (codes.isEmpty() || codes.size() > MAX_MEMBERS) {
			throw ApiException.invalid("Select between 1 and " + MAX_MEMBERS + " members");
		}
		if (description == null || description.isBlank() || description.trim().length() > 255) {
			throw ApiException.invalid("Enter a description of at most 255 characters");
		}
		List<Winner> winners = jdbc.sql("SELECT id, code FROM members WHERE code = ANY(:codes) ORDER BY id")
			.param("codes", codes.toArray(String[]::new)).query(Winner.class).list();
		if (winners.size() < codes.size()) {
			winners.forEach(winner -> codes.remove(winner.code()));
			throw ApiException.notFound("Member not found: " + codes.iterator().next());
		}
		String batch = "BONANZA:" + UUID.randomUUID() + ":";
		incomes.create(winners.stream()
			.map(winner -> NewIncome.of(winner.id(), "bonanza", description.trim(), gross, batch + winner.code()))
			.toList());
		List<Income> created = reader.bySource(winners.stream().map(winner -> batch + winner.code()).toList());
		audit.record(admin, "income.bonanza", "income", created.get(0).id(), null, created);
		return created;
	}

}
