package com.ayuvexa.backend.common;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Encrypts single columns (PAN, bank account) with AES-256-GCM. The context, such as "pan:AYU100245", is
 * checked on reading, so an encrypted value copied to another member's row is rejected.
 */
@Component
public class FieldEncryption {

	private static final byte VERSION = 1; // allows the key or method to change later
	private static final int IV_BYTES = 12;
	private static final int TAG_BITS = 128;

	private final SecretKey key;
	private final SecureRandom random = new SecureRandom();

	FieldEncryption(@Value("${app.encryption-key}") String base64Key) {
		byte[] bytes;
		try {
			bytes = Base64.getDecoder().decode(base64Key.trim());
		}
		catch (IllegalArgumentException ex) {
			bytes = new byte[0];
		}
		if (bytes.length != 32) {
			throw new IllegalStateException("DATA_ENCRYPTION_KEY must be 32 random bytes in Base64");
		}
		this.key = new SecretKeySpec(bytes, "AES");
	}

	/** Null or blank text is stored as null. */
	public byte[] encrypt(String text, String context) {
		if (text == null || text.isBlank()) {
			return null;
		}
		byte[] iv = new byte[IV_BYTES];
		random.nextBytes(iv);
		byte[] encrypted = run(Cipher.ENCRYPT_MODE, iv, text.getBytes(StandardCharsets.UTF_8), context);
		return ByteBuffer.allocate(1 + IV_BYTES + encrypted.length).put(VERSION).put(iv).put(encrypted).array();
	}

	public String decrypt(byte[] stored, String context) {
		if (stored == null) {
			return null;
		}
		var buffer = ByteBuffer.wrap(stored);
		if (buffer.get() != VERSION) {
			throw new IllegalStateException("Unknown encryption version");
		}
		byte[] iv = new byte[IV_BYTES];
		buffer.get(iv);
		byte[] encrypted = new byte[buffer.remaining()];
		buffer.get(encrypted);
		return new String(run(Cipher.DECRYPT_MODE, iv, encrypted, context), StandardCharsets.UTF_8);
	}

	private byte[] run(int mode, byte[] iv, byte[] input, String context) {
		try {
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, iv));
			cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
			return cipher.doFinal(input);
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Could not process an encrypted value", ex);
		}
	}

}
