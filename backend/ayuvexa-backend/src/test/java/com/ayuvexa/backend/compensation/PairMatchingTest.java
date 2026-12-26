package com.ayuvexa.backend.compensation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The first rows are the examples of specification section 5.4. */
class PairMatchingTest {

	@ParameterizedTest
	@CsvSource(nullValues = "none", value = {
			// left, right, percent, cap, matched, carryLeft, carryRight, bonus, capped
			"100, 700, 100, 5000, 100, 0, 600, 100, 0",
			"900, 800, 100, 5000, 800, 100, 0, 800, 0",
			"8000, 6500, 100, 5000, 6500, 1500, 0, 5000, 1500",
			"8000, 6500, 100, none, 6500, 1500, 0, 6500, 0",
			"-200, 500, 100, 5000, 0, -200, 500, 0, 0",
			"0, 0, 100, 5000, 0, 0, 0, 0, 0",
			"25, 25, 10, 5000, 25, 0, 0, 3, 0", // 2.5 rounds up
			"100, 100, 100, 0, 100, 0, 0, 0, 100",
			"100, 100, 100, -5, 100, 0, 0, 0, 100" })
	void followsTheSpecification(long left, long right, BigDecimal percent, BigDecimal cap, long matched,
			long carryLeft, long carryRight, BigDecimal bonus, BigDecimal capped) {
		var result = PairMatching.match(left, right, percent, cap);
		assertThat(result.matchedBv()).isEqualTo(matched);
		assertThat(result.carryLeft()).isEqualTo(carryLeft);
		assertThat(result.carryRight()).isEqualTo(carryRight);
		assertThat(result.bonus()).isEqualByComparingTo(bonus);
		assertThat(result.capped()).isEqualByComparingTo(capped);
	}

}
