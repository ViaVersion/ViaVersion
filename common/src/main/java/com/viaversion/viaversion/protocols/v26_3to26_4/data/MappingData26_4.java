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
import com.viaversion.viaversion.api.data.BiMappings;
import com.viaversion.viaversion.api.data.IntArrayMappings;
import com.viaversion.viaversion.api.data.MappingDataBase;
import com.viaversion.viaversion.api.data.MappingDataLoader;
import java.util.stream.IntStream;

public final class MappingData26_4 extends MappingDataBase {

    private CompoundTag blockSoundSetRegistry;
    private CompoundTag dispenseBehaviorRegistry;

    public MappingData26_4() {
        super("26.3", "26.4");
    }

    @Override
    protected void loadExtras(final CompoundTag data) {
        // Existing ids are unchanged, but the new freezing effect and potions have to be removed from serverbound items
        mobEffectMappings = unchangedMappings(40, 41);
        potionMappings = unchangedMappings(46, 48);

        blockSoundSetRegistry = MappingDataLoader.INSTANCE.loadNBTFromFile("block-sound-set-registry-26.4.nbt");
        dispenseBehaviorRegistry = MappingDataLoader.INSTANCE.loadNBTFromFile("dispense-behavior-registry-26.4.nbt");
    }

    private static BiMappings unchangedMappings(final int size, final int mappedSize) {
        return BiMappings.of(IntArrayMappings.of(IntStream.range(0, size).toArray(), mappedSize));
    }

    public CompoundTag blockSoundSetRegistry() {
        return blockSoundSetRegistry;
    }

    public CompoundTag dispenseBehaviorRegistry() {
        return dispenseBehaviorRegistry;
    }
}
