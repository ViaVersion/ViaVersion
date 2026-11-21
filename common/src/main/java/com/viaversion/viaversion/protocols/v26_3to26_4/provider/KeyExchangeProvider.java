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
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.base.ServerboundLoginPackets;
import com.viaversion.viaversion.protocols.v26_3to26_4.crypto.SessionKeys26_4;
import java.security.PublicKey;

@FunctionalInterface
public interface KeyExchangeProvider extends Provider {

    KeyExchangeProvider UNSUPPORTED = (connection, keyExchange) -> {
        throw new UnsupportedOperationException("This platform does not support joining online mode 26.4+ servers");
    };

    /**
     * Called when a 26.4+ server requests encryption, instead of passing the request on to the client.
     * <p>
     * If {@link KeyExchange#shouldAuthenticate()} is true, the platform has to join the session server with
     * {@link SessionKeys26_4#authenticationDigest()} first, then call {@link KeyExchange#sendResponse()}. Encryption is
     * enabled once the server applies it through the {@link ConnectionOptionsProvider}, with
     * {@link SessionKeys26_4#clientboundCipher(int)} for inbound and {@link SessionKeys26_4#serverboundCipher(int)} for outbound data.
     *
     * @param connection  user connection
     * @param keyExchange key exchange
     */
    void handleKeyExchange(final UserConnection connection, final KeyExchange keyExchange);

    final class KeyExchange {
        private final Class<? extends Protocol> protocolClass;
        private final UserConnection connection;
        private final SessionKeys26_4 sessionKeys;
        private final PublicKey clientKey;
        private final boolean shouldAuthenticate;

        public KeyExchange(
            final Class<? extends Protocol> protocolClass, final UserConnection connection,
            final SessionKeys26_4 sessionKeys, final PublicKey clientKey, final boolean shouldAuthenticate
        ) {
            this.protocolClass = protocolClass;
            this.connection = connection;
            this.sessionKeys = sessionKeys;
            this.clientKey = clientKey;
            this.shouldAuthenticate = shouldAuthenticate;
        }

        public SessionKeys26_4 sessionKeys() {
            return sessionKeys;
        }

        public boolean shouldAuthenticate() {
            return shouldAuthenticate;
        }

        /**
         * Sends the client key and signature to the server.
         */
        public void sendResponse() {
            final PacketWrapper key = PacketWrapper.create(ServerboundLoginPackets.ENCRYPTION_KEY, connection);
            key.write(Types.BYTE_ARRAY_PRIMITIVE, clientKey.getEncoded());
            key.write(Types.KEY_SIGNATURE_BYTES, sessionKeys.integrityDigest());
            key.sendToServer(protocolClass);
        }
    }
}
