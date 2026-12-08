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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.rewriter.RegistryDataRewriter;
import com.viaversion.viaversion.util.Key;
import java.util.Iterator;
import java.util.Map;

public final class RegistryDataRewriter26_4 extends RegistryDataRewriter {

    public RegistryDataRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);

        // minecraft:intentionally_empty was removed from sound_event in 26.4; sound fields became optional
        addHandler("cow_sound_variant", (key, tag) -> stripIntentionallyEmptySounds(tag));
        addHandler("chicken_sound_variant", (key, tag) -> stripNestedSoundSets(tag));
        addHandler("pig_sound_variant", (key, tag) -> stripNestedSoundSets(tag));
        addHandler("cat_sound_variant", (key, tag) -> stripNestedSoundSets(tag));
        addHandler("wolf_sound_variant", (key, tag) -> stripNestedSoundSets(tag));
        addHandler("sulfur_cube_archetype", (key, tag) -> {
            final CompoundTag soundSettings = tag.getCompoundTag("sound_settings");
            if (soundSettings != null) {
                stripIntentionallyEmptySounds(soundSettings);
            }
        });
        addTagHandler("block_transformer", (key, tag) -> {
            if (tag instanceof final ListTag<?> listTag) {
                for (final Tag element : listTag) {
                    if (element instanceof final CompoundTag transformData) {
                        stripIntentionallyEmptySoundField(transformData, "sound");
                    }
                }
            }
        });
    }

    @Override
    protected void handleParticleData(final CompoundTag particleData) {
        super.handleParticleData(particleData);
        final String type = particleData.getString("type");
        if (type != null && Key.equals(type, "current_down") && !particleData.contains("radius")) {
            particleData.putFloat("radius", 0.5F);
        }
    }

    private static void stripNestedSoundSets(final CompoundTag tag) {
        final CompoundTag adultSounds = tag.getCompoundTag("adult_sounds");
        if (adultSounds != null) {
            stripIntentionallyEmptySounds(adultSounds);
        }
        final CompoundTag babySounds = tag.getCompoundTag("baby_sounds");
        if (babySounds != null) {
            stripIntentionallyEmptySounds(babySounds);
        }
    }

    private static void stripIntentionallyEmptySounds(final CompoundTag tag) {
        final Iterator<Map.Entry<String, Tag>> iterator = tag.entrySet().iterator();
        while (iterator.hasNext()) {
            final Map.Entry<String, Tag> entry = iterator.next();
            if (isIntentionallyEmptySound(entry.getValue())) {
                iterator.remove();
            }
        }
    }

    private static void stripIntentionallyEmptySoundField(final CompoundTag tag, final String key) {
        final Tag value = tag.get(key);
        if (value != null && isIntentionallyEmptySound(value)) {
            tag.remove(key);
        }
    }

    private static boolean isIntentionallyEmptySound(final Tag tag) {
        if (tag instanceof final StringTag stringTag) {
            return Key.equals(stringTag.getValue(), "intentionally_empty");
        }
        if (tag instanceof final CompoundTag compoundTag) {
            final String soundId = compoundTag.getString("sound_id");
            return soundId != null && Key.equals(soundId, "intentionally_empty");
        }
        return false;
    }
}
