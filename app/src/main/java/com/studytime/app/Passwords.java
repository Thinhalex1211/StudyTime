package com.studytime.app;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

final class Passwords {
    static final int ITERATIONS = 600_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private Passwords() { }

    static byte[] newSalt() {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return salt;
    }

    static byte[] hash(char[] password, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException error) {
            throw new IllegalStateException("Không thể xử lý mật khẩu trên thiết bị này", error);
        } finally {
            spec.clearPassword();
        }
    }

    static boolean matches(char[] password, byte[] salt, int iterations, byte[] expected) {
        byte[] candidate = hash(password, salt, iterations);
        try {
            return MessageDigest.isEqual(expected, candidate);
        } finally {
            Arrays.fill(candidate, (byte) 0);
        }
    }
}
