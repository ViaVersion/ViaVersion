/*
 * This file is part of ViaVersion - https://github.com/ViaVersion/ViaVersion
 * Copyright (C) 2016-2026 ViaVersion and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.viaversion.viaversion.protocols.v26_3to26_4.crypto;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.X509EncodedKeySpec;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Pre-26.4 login encryption (RSA encrypted shared secret, AES/CFB8 with the secret as IV).
 */
public final class LegacyEncryption {

    private static final SecureRandom RANDOM = new SecureRandom();

    public static KeyPair createKeyPair() {
        try {
            final KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(1024);
            return generator.generateKeyPair();
        } catch (final GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static SecretKey createSecretKey() {
        try {
            final KeyGenerator generator = KeyGenerator.getInstance("AES");
            generator.init(128);
            return generator.generateKey();
        } catch (final GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static byte[] createChallenge() {
        final byte[] challenge = new byte[4];
        RANDOM.nextBytes(challenge);
        return challenge;
    }

    public static PublicKey decodePublicKey(final byte[] encoded) throws GeneralSecurityException {
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(encoded));
    }

    public static SecretKey decodeSecretKey(final byte[] encoded) {
        return new SecretKeySpec(encoded, "AES");
    }

    public static byte[] encrypt(final Key key, final byte[] data) throws GeneralSecurityException {
        final Cipher cipher = Cipher.getInstance(key.getAlgorithm());
        cipher.init(Cipher.ENCRYPT_MODE, key);
        return cipher.doFinal(data);
    }

    public static byte[] decrypt(final Key key, final byte[] data) throws GeneralSecurityException {
        final Cipher cipher = Cipher.getInstance(key.getAlgorithm());
        cipher.init(Cipher.DECRYPT_MODE, key);
        return cipher.doFinal(data);
    }

    /**
     * Returns the hash clients join the server with on the session server.
     *
     * @param serverId  server id sent by the server
     * @param publicKey server public key
     * @param secretKey shared secret
     * @return server hash
     */
    public static String serverHash(final String serverId, final PublicKey publicKey, final SecretKey secretKey) throws GeneralSecurityException {
        final MessageDigest digest = MessageDigest.getInstance("SHA-1");
        digest.update(serverId.getBytes(StandardCharsets.ISO_8859_1));
        digest.update(secretKey.getEncoded());
        digest.update(publicKey.getEncoded());
        return new BigInteger(digest.digest()).toString(16);
    }

    /**
     * Creates the stream cipher used in both directions.
     *
     * @param opMode    {@link Cipher#ENCRYPT_MODE} or {@link Cipher#DECRYPT_MODE}
     * @param secretKey shared secret
     * @return cipher
     */
    public static Cipher cipher(final int opMode, final SecretKey secretKey) throws GeneralSecurityException {
        final Cipher cipher = Cipher.getInstance("AES/CFB8/NoPadding");
        cipher.init(opMode, secretKey, new IvParameterSpec(secretKey.getEncoded()));
        return cipher;
    }
}
