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
package com.viaversion.viaversion.protocols.v1_20_3to1_20_5.storage;

import com.viaversion.viaversion.api.minecraft.HolderSet;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.util.Key;
import java.util.HashMap;
import java.util.Map;
import org.checkerframework.checker.nullness.qual.Nullable;

public final class BlockTags {

    private static final int[] EMPTY_IDS = new int[0];
    private final Map<String, int[]> tags = new HashMap<>();
    private final boolean inlineIds;

    public BlockTags(final PacketWrapper wrapper) {
        // If not sent during the config phase, they may not have been fully processed by the client yet
        inlineIds = wrapper.getPacketType().state() == State.PLAY;

        final int length = wrapper.passthrough(Types.VAR_INT);
        for (int i = 0; i < length; i++) {
            final boolean blocks = Key.stripMinecraftNamespace(wrapper.passthrough(Types.STRING)).equals("block");
            final int tagsSize = wrapper.passthrough(Types.VAR_INT);
            for (int j = 0; j < tagsSize; j++) {
                final String key = wrapper.passthrough(Types.STRING);
                final int[] ids = wrapper.passthrough(Types.VAR_INT_ARRAY_PRIMITIVE);
                if (blocks) {
                    tags.put(Key.stripMinecraftNamespace(key), inlineIds ? ids : EMPTY_IDS);
                }
            }
        }
    }

    public @Nullable HolderSet holderSetFromTag(final String tagKey) {
        final int[] ids = tags.get(Key.stripMinecraftNamespace(tagKey));
        if (ids == null) {
            return null;
        }
        return inlineIds ? HolderSet.of(ids) : HolderSet.of(tagKey);
    }
}
