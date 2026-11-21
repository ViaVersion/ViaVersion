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
 * Applies encryption and compression for old clients connected to 26.4+ servers on non-server platforms.
 * <p>
 * Old clients enable encryption right after sending the key and compression right after receiving the threshold,
 * while 26.4+ servers only enable them once the client has applied them. Platforms need to hold back enabling them
 * when connected to a 26.4+ server and do so in these methods instead. For each set of options, inbound options are
 * applied first, then the acknowledgement is sent, then outbound options are applied.
 */
public interface ConnectionOptionsProvider extends Provider {

    ConnectionOptionsProvider NOOP = new ConnectionOptionsProvider() {
    };
    byte ENCRYPTION = 1;
    byte COMPRESSION = 2;

    /**
     * Called before the acknowledgement is sent to the server.
     *
     * @param connection           user connection
     * @param options              options bitmask, see {@link #ENCRYPTION} and {@link #COMPRESSION}
     * @param compressionThreshold compression threshold, or -1 if not yet received
     */
    default void applyInbound(final UserConnection connection, final byte options, final int compressionThreshold) {
    }

    /**
     * Called right after the acknowledgement has been sent to the server.
     *
     * @param connection           user connection
     * @param options              options bitmask, see {@link #ENCRYPTION} and {@link #COMPRESSION}
     * @param compressionThreshold compression threshold, or -1 if not yet received
     */
    default void applyOutbound(final UserConnection connection, final byte options, final int compressionThreshold) {
    }
}
