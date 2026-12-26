package com.ayuvexa.backend.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.ayuvexa.backend.common.BusinessTime;
import org.junit.jupiter.api.Test;

class InvoiceTaxTest {

	@Test
	void splitsTheTaxThatIsAlreadyInThePrice() {
		assertThat(Invoices.tax(new BigDecimal("420.00"), new BigDecimal("5"), true))
			.isEqualTo(new Invoices.Tax(new BigDecimal("400.00"), new BigDecimal("10.00"), new BigDecimal("10.00"), new BigDecimal("0.00")));
		assertThat(Invoices.tax(new BigDecimal("420.00"), new BigDecimal("5"), false).igst()).isEqualByComparingTo("20");
		assertThat(Invoices.tax(new BigDecimal("98.00"), BigDecimal.ZERO, true).taxable()).isEqualByComparingTo("98");
	}

	@Test
	void thePartsAlwaysAddUp() {
		for (int paise = 1; paise < 60_000; paise += 7) {
			BigDecimal total = BigDecimal.valueOf(paise, 2);
			for (String rate : new String[] { "0", "5", "12", "18", "28" }) {
				for (boolean sameState : new boolean[] { true, false }) {
					var tax = Invoices.tax(total, new BigDecimal(rate), sameState);
					assertThat(tax.taxable().add(tax.cgst()).add(tax.sgst()).add(tax.igst())).isEqualByComparingTo(total);
					assertThat(tax.cgst()).isEqualByComparingTo(tax.sgst());
				}
			}
		}
	}

	@Test
	void theFinancialYearStartsInApril() {
		assertThat(BusinessTime.financialYear(LocalDate.of(2026, 12, 26))).isEqualTo("26-27");
		assertThat(BusinessTime.financialYear(LocalDate.of(2027, 3, 31))).isEqualTo("26-27");
		assertThat(BusinessTime.financialYear(LocalDate.of(2027, 4, 1))).isEqualTo("27-28");
	}

}
