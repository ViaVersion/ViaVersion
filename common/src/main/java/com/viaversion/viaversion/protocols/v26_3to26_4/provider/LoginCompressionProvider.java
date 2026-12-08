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
import com.viaversion.viaversion.protocols.v26_3to26_4.storage.EarlyLoginCompression;

/**
 * Handles the point at which compression is enabled during login, which changed in 26.4.
 * <p>
 * Up to 26.3, compression is enabled right after the login compression packet, so that the login finished packet is
 * already compressed. As of 26.4, compression is only enabled after the login has been acknowledged.
 * <ul>
 *     <li>Older server, 26.4+ client: the platform has to hold back the server's compression handlers, see
 *     {@link #delayCompression(UserConnection)} and {@link #enableDelayedCompression(UserConnection)}</li>
 *     <li>26.4+ server, older client: Via compresses packets itself until the server enables compression, see
 *     {@link #compressEarly(UserConnection, int)}</li>
 * </ul>
 */
public class LoginCompressionProvider implements Provider {

    /**
     * Called when the server sent the login compression packet. The platform has to make sure that compression is only
     * applied after {@link #enableDelayedCompression(UserConnection)} has been called.
     *
     * @param connection user connection
     * @return whether compression can be delayed on this platform, the connection is closed otherwise
     */
    public boolean delayCompression(final UserConnection connection) {
        return false;
    }

    /**
     * Called when the client acknowledged the login, after which both sides expect compressed packets.
     *
     * @param connection user connection
     */
    public void enableDelayedCompression(final UserConnection connection) {
    }

    /**
     * Called when the server sent the login compression packet, but only enables compression after the login has been
     * acknowledged, while the client enables it right away. Until then, Via's codec handlers compress outgoing and
     * decompress incoming packets themselves.
     * <p>
     * Platforms using custom codec handlers need to apply {@link EarlyLoginCompression} themselves.
     *
     * @param connection user connection
     * @param threshold  compression threshold
     * @return whether compression can be applied early on this platform, the connection is closed otherwise
     */
    public boolean compressEarly(final UserConnection connection, final int threshold) {
        if (connection.isClientSide()) {
            // Compression handlers on the client side are owned by the platform before Via's handlers
            return false;
        }

        connection.put(new EarlyLoginCompression(threshold));
        return true;
    }
}
