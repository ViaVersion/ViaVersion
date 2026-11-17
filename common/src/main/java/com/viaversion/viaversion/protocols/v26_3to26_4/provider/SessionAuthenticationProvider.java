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
 * Lets online mode servers authenticate clients across the 26.4 login encryption change.
 */
public interface SessionAuthenticationProvider extends Provider {

    SessionAuthenticationProvider UNSUPPORTED = new SessionAuthenticationProvider() {
        @Override
        public boolean isSupported() {
            return false;
        }

        @Override
        public void redirectSessionCheck(final UserConnection connection, final String serverHash, final String sessionHash) {
            throw new UnsupportedOperationException();
        }
    };

    /**
     * Returns whether the platform can redirect session checks. If not, clients can't join online mode servers across 26.4.
     *
     * @return whether session checks can be redirected
     */
    boolean isSupported();

    /**
     * Redirects the server's next session check for the given server hash to the hash the client joined with.
     * Only called if {@link #isSupported()} returns true.
     *
     * @param connection  user connection
     * @param serverHash  hash the server will check the session with
     * @param sessionHash hash the client joined the session server with
     */
    void redirectSessionCheck(final UserConnection connection, final String serverHash, final String sessionHash);
}
