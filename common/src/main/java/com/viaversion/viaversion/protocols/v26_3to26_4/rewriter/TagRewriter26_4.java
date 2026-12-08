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
package com.viaversion.viaversion.protocols.v26_3to26_4.rewriter;

import com.viaversion.viaversion.api.data.Mappings;
import com.viaversion.viaversion.api.minecraft.RegistryType;
import com.viaversion.viaversion.api.minecraft.TagData;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.rewriter.TagRewriter;
import com.viaversion.viaversion.util.Key;
import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class TagRewriter26_4 extends TagRewriter<ClientboundPacket26_3> {

    private static final String BLOCK_SOUND_SET_REGISTRY = "minecraft:block_sound_set";
    private static final String WOODEN_BLOCK_SOUND_SETS_TAG = "minecraft:sounds_wooden";

    public TagRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);
    }

    @Override
    public void handleGeneric(final PacketWrapper wrapper) {
        super.handleGeneric(wrapper);

        // The block sound set registry is sent by Via, add its tags as well
        wrapper.set(Types.VAR_INT, 0, wrapper.get(Types.VAR_INT, 0) + 1);
        wrapper.write(Types.STRING, BLOCK_SOUND_SET_REGISTRY);
        wrapper.write(Types.VAR_INT, 1);
        wrapper.write(Types.STRING, WOODEN_BLOCK_SOUND_SETS_TAG);
        wrapper.write(Types.VAR_INT_ARRAY_PRIMITIVE, Protocol26_3To26_4.MAPPINGS.woodenBlockSoundSetIds().clone());
    }

    @Override
    public void handle(final PacketWrapper wrapper, final RegistryType registryType) {
        if (registryType != RegistryType.FLUID) {
            super.handle(wrapper, registryType);
            return;
        }

        // Flowing fluids have been merged into their source fluids, which needs deduplication
        final Mappings fluidMappings = Protocol26_3To26_4.MAPPINGS.fluidMappings();
        final int size = wrapper.read(Types.VAR_INT);
        final List<TagData> tags = new ArrayList<>(size);
        final Set<String> currentTags = new HashSet<>(size);
        for (int i = 0; i < size; i++) {
            final String key = wrapper.read(Types.STRING);
            final int[] ids = wrapper.read(Types.VAR_INT_ARRAY_PRIMITIVE);
            final IntSet mappedIds = new IntLinkedOpenHashSet(ids.length);
            for (final int id : ids) {
                final int mappedId = fluidMappings != null ? fluidMappings.getNewId(id) : id;
                if (mappedId != -1) {
                    mappedIds.add(mappedId);
                }
            }

            tags.add(new TagData(key, mappedIds.toIntArray()));
            currentTags.add(Key.stripMinecraftNamespace(key));
        }

        final List<TagData> newTags = getNewTags(RegistryType.FLUID);
        if (newTags != null) {
            for (final TagData tag : newTags) {
                if (currentTags.add(Key.stripMinecraftNamespace(tag.identifier()))) {
                    tags.add(tag);
                }
            }
        }

        wrapper.write(Types.VAR_INT, tags.size());
        for (final TagData tag : tags) {
            wrapper.write(Types.STRING, tag.identifier());
            wrapper.write(Types.VAR_INT_ARRAY_PRIMITIVE, tag.entries().clone());
        }
    }
}
