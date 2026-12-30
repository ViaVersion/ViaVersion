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
package com.viaversion.viaversion.protocols.v1_20to1_20_2.provider;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.platform.providers.Provider;

public class ConfigurationCompletionProvider implements Provider {
    /**
     * Releases the legacy join and queued packets after the client acknowledges the end of configuration.
     * An override may defer completion until the platform can encode play packets on this connection.
     * Run the completion once on the connection's event loop, or omit it if the connection closes first.
     *
     * @param connection connection whose configuration is finishing
     * @param completion releases the queued packets
     */
    public void completeConfiguration(final UserConnection connection, final Runnable completion) {
        completion.run();
    }
}
