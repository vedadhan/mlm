package com.ayuvexa.backend.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class FieldEncryptionTest {

	private final FieldEncryption encryption = new FieldEncryption("AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=");

	@Test
	void readsBackWhatItWroteAndNeverRepeatsItself() {
		byte[] first = encryption.encrypt("ABCPM1234K", "pan:AYU100245");
		byte[] second = encryption.encrypt("ABCPM1234K", "pan:AYU100245");
		assertThat(encryption.decrypt(first, "pan:AYU100245")).isEqualTo("ABCPM1234K");
		assertThat(first).isNotEqualTo(second);
		assertThat(encryption.encrypt(" ", "pan:AYU100245")).isNull();
		assertThat(encryption.decrypt(null, "pan:AYU100245")).isNull();
	}

	@Test
	void rejectsValuesThatWereMovedOrChanged() {
		byte[] stored = encryption.encrypt("ABCPM1234K", "pan:AYU100245");
		assertThatThrownBy(() -> encryption.decrypt(stored, "pan:AYU100246")).isInstanceOf(IllegalStateException.class);
		stored[stored.length - 1] ^= 1;
		assertThatThrownBy(() -> encryption.decrypt(stored, "pan:AYU100245")).isInstanceOf(IllegalStateException.class);
	}

}
