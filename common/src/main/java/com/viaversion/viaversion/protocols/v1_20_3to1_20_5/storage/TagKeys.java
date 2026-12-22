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
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v1_20_3to1_20_5.packet.ClientboundConfigurationPackets1_20_5;
import com.viaversion.viaversion.util.Key;
import java.util.HashMap;
import java.util.Map;
import org.checkerframework.checker.nullness.qual.Nullable;

public final class TagKeys {

    private final Map<String, HolderSet> blockTags = new HashMap<>();

    public TagKeys(final PacketWrapper wrapper) {
        this(wrapper, null);
    }

    public TagKeys(final PacketWrapper wrapper, final @Nullable TagKeys previous) {
        final boolean configuration = wrapper.getPacketType() == ClientboundConfigurationPackets1_20_5.UPDATE_TAGS;
        final int length = wrapper.passthrough(Types.VAR_INT);
        for (int i = 0; i < length; i++) {
            final boolean blocks = Key.stripMinecraftNamespace(wrapper.passthrough(Types.STRING)).equals("block");
            final int tagsSize = wrapper.passthrough(Types.VAR_INT);
            for (int j = 0; j < tagsSize; j++) {
                final String key = wrapper.passthrough(Types.STRING);
                final int[] ids = wrapper.passthrough(Types.VAR_INT_ARRAY_PRIMITIVE);
                if (!blocks) {
                    continue;
                }

                // The client may decode an item before applying a play tag update on its main thread.
                // Only reference tags by name if they were already available during configuration.
                final String identifier = Key.stripMinecraftNamespace(key);
                if (configuration) {
                    blockTags.put(identifier, HolderSet.of(key));
                } else {
                    final HolderSet known = previous != null ? previous.blockTags.get(identifier) : null;
                    blockTags.put(identifier, known != null && known.hasTagKey() ? known : HolderSet.of(ids));
                }
            }
        }
    }

    public boolean isValidIdentifier(final String identifier) {
        return blockTags.containsKey(Key.stripMinecraftNamespace(identifier));
    }

    public @Nullable HolderSet blockTag(final String identifier) {
        final HolderSet tag = blockTags.get(Key.stripMinecraftNamespace(identifier));
        return tag != null && tag.hasIds() ? HolderSet.of(tag.ids().clone()) : tag;
    }
}
