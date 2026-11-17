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
package com.viaversion.viaversion.protocols.v26_3to26_4.provider;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.platform.providers.Provider;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.base.ServerboundLoginPackets;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import javax.crypto.SecretKey;

/**
 * Handles the key exchange of servers older than 26.4 on client-side platforms, which 26.4+ clients can't do.
 */
public interface LegacyKeyExchangeProvider extends Provider {

    LegacyKeyExchangeProvider UNSUPPORTED = new LegacyKeyExchangeProvider() {
    };

    /**
     * Called when a server older than 26.4 requests encryption, instead of passing the request on to the client.
     * <p>
     * If {@link LegacyKeyExchange#shouldAuthenticate()} is true, the platform has to join the session server with
     * {@link LegacyKeyExchange#serverHash()} first. It then calls {@link LegacyKeyExchange#sendResponse()} and enables
     * encryption with {@link LegacyKeyExchange#secretKey()} right after, as old servers do.
     *
     * @param connection  user connection
     * @param keyExchange key exchange
     */
    default void handleKeyExchange(final UserConnection connection, final LegacyKeyExchange keyExchange) {
        throw new UnsupportedOperationException("This platform does not support joining online mode servers older than 26.4");
    }

    final class LegacyKeyExchange {
        private final UserConnection connection;
        private final String serverHash;
        private final SecretKey secretKey;
        private final byte[] encryptedSecretKey;
        private final byte[] encryptedChallenge;
        private final boolean shouldAuthenticate;

        public LegacyKeyExchange(
            final UserConnection connection, final String serverHash, final SecretKey secretKey,
            final byte[] encryptedSecretKey, final byte[] encryptedChallenge, final boolean shouldAuthenticate
        ) {
            this.connection = connection;
            this.serverHash = serverHash;
            this.secretKey = secretKey;
            this.encryptedSecretKey = encryptedSecretKey;
            this.encryptedChallenge = encryptedChallenge;
            this.shouldAuthenticate = shouldAuthenticate;
        }

        /**
         * Returns the hash to join the session server with.
         *
         * @return server hash
         */
        public String serverHash() {
            return serverHash;
        }

        /**
         * Returns the shared secret to encrypt the connection with, used as both key and IV of AES/CFB8 in both directions.
         *
         * @return shared secret
         */
        public SecretKey secretKey() {
            return secretKey;
        }

        public boolean shouldAuthenticate() {
            return shouldAuthenticate;
        }

        /**
         * Sends the encrypted secret to the server, after which the server enables encryption.
         */
        public void sendResponse() {
            final PacketWrapper key = PacketWrapper.create(ServerboundLoginPackets.ENCRYPTION_KEY, connection);
            key.write(Types.BYTE_ARRAY_PRIMITIVE, encryptedSecretKey);
            key.write(Types.BYTE_ARRAY_PRIMITIVE, encryptedChallenge);
            key.sendToServer(Protocol26_3To26_4.class);
        }
    }
}
