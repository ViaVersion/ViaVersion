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
package com.viaversion.viaversion.bukkit.providers;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.protocols.v26_3to26_4.provider.KeyExchangeVersionProvider;
import io.netty.util.AttributeKey;

public final class PaperKeyExchangeVersionProvider implements KeyExchangeVersionProvider {

    // See io.papermc.paper.network.ChannelAttributes
    private static final AttributeKey<Integer> KEY_EXCHANGE_PROTOCOL_VERSION = AttributeKey.valueOf("paper:key_exchange_protocol_version");

    @Override
    public void beforeKeyExchange(final UserConnection connection, final int protocolVersion) {
        connection.getChannel().attr(KEY_EXCHANGE_PROTOCOL_VERSION).set(protocolVersion);
    }
}
