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
package com.viaversion.viaversion.protocols.v26_3to26_4.data;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.data.MappingDataBase;
import com.viaversion.viaversion.api.data.MappingDataLoader;
import com.viaversion.viaversion.api.data.Mappings;
import com.viaversion.viaversion.util.Key;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import org.checkerframework.checker.nullness.qual.Nullable;

public final class MappingData26_4 extends MappingDataBase {

    private static final List<String> WOODEN_BLOCK_SOUND_SETS = List.of("wood", "nether_wood", "stem", "cherry_wood", "bamboo_wood");
    private CompoundTag registryEntries;
    private Mappings fluidMappings;
    private int[] woodenBlockSoundSetIds;

    public MappingData26_4() {
        super("26.3", "26.4");
    }

    @Override
    protected void loadExtras(final CompoundTag data) {
        registryEntries = MappingDataLoader.INSTANCE.loadNBTFromFile("registry-entries-26.4.nbt");
        fluidMappings = loadMappings(data, "fluids");

        // Block sound sets are added in order, so their ids are known
        final List<String> blockSoundSets = registryEntries.getCompoundTag("block_sound_set").keySet().stream().map(Key::stripMinecraftNamespace).toList();
        final IntList woodenIds = new IntArrayList(WOODEN_BLOCK_SOUND_SETS.size());
        for (final String blockSoundSet : WOODEN_BLOCK_SOUND_SETS) {
            final int id = blockSoundSets.indexOf(blockSoundSet);
            if (id != -1) {
                woodenIds.add(id);
            }
        }
        woodenBlockSoundSetIds = woodenIds.toIntArray();
    }

    /**
     * Returns registry entries 26.4 clients require, but 26.3 servers don't send, keyed by registry.
     *
     * @param registryKey registry key
     * @return registry entries keyed by entry key
     */
    public CompoundTag registryEntries(final String registryKey) {
        return registryEntries.getCompoundTag(registryKey);
    }

    public @Nullable Mappings fluidMappings() {
        return fluidMappings;
    }

    public int[] woodenBlockSoundSetIds() {
        return woodenBlockSoundSetIds;
    }
}
