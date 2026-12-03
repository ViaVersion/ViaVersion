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
package com.viaversion.viaversion.protocols.v26_3to26_4.storage;

import com.viaversion.viaversion.connection.ProtocolStorablesBase;
import com.viaversion.viaversion.protocols.v26_3to26_4.crypto.SessionKeys26_4;
import java.security.KeyPair;
import java.security.PublicKey;
import org.checkerframework.checker.nullness.qual.Nullable;

public final class ProtocolStorables26_4 extends ProtocolStorablesBase {

    private String username;
    private KeyExchange keyExchange;
    private SessionKeys26_4 sessionKeys;
    private byte[] pendingEncryptedSecretKey;
    private byte[] pendingEncryptedChallenge;
    private long biomeZoomSeed;

    public long biomeZoomSeed() {
        return biomeZoomSeed;
    }

    public void setBiomeZoomSeed(final long biomeZoomSeed) {
        this.biomeZoomSeed = biomeZoomSeed;
    }

    public @Nullable String username() {
        return username;
    }

    public void setUsername(final String username) {
        this.username = username;
    }

    public @Nullable KeyExchange keyExchange() {
        return keyExchange;
    }

    public void setKeyExchange(final KeyExchange keyExchange) {
        this.keyExchange = keyExchange;
    }

    public @Nullable SessionKeys26_4 sessionKeys() {
        return sessionKeys;
    }

    public void setPendingEncryptionKey(final SessionKeys26_4 sessionKeys, final byte[] encryptedSecretKey, final byte[] encryptedChallenge) {
        this.sessionKeys = sessionKeys;
        this.pendingEncryptedSecretKey = encryptedSecretKey;
        this.pendingEncryptedChallenge = encryptedChallenge;
    }

    public boolean hasPendingEncryptionKey() {
        return pendingEncryptedSecretKey != null;
    }

    public byte @Nullable [] pendingEncryptedSecretKey() {
        return pendingEncryptedSecretKey;
    }

    public byte @Nullable [] pendingEncryptedChallenge() {
        return pendingEncryptedChallenge;
    }

    public void clearPendingEncryptionKey() {
        this.keyExchange = null;
        this.sessionKeys = null;
        this.pendingEncryptedSecretKey = null;
        this.pendingEncryptedChallenge = null;
    }

    /**
     * Key exchange done with the client.
     *
     * @param keyPair            own key pair sent to the client
     * @param salt               salt sent to the client
     * @param shouldAuthenticate whether authentication was requested
     * @param serverId           server id of the server's request
     * @param serverKey          public key of the server's request
     * @param challenge          challenge of the server's request
     */
    public record KeyExchange(KeyPair keyPair, long salt, boolean shouldAuthenticate, String serverId, PublicKey serverKey, byte[] challenge) {
    }
}
