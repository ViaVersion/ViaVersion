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

/**
 * Makes 26.4+ servers use the client's protocol version in the login key exchange.
 * <p>
 * Both sides sign the key exchange with their own protocol version, so it needs to be updated.
 */
public interface KeyExchangeVersionProvider extends Provider {

    KeyExchangeVersionProvider NOOP = new KeyExchangeVersionProvider() {
    };

    /**
     * Called before the server handles the login hello packet and creates its side of the key exchange.
     *
     * @param connection      user connection
     * @param protocolVersion protocol version of the client, including the snapshot bit
     */
    default void beforeKeyExchange(final UserConnection connection, final int protocolVersion) {
    }
}
