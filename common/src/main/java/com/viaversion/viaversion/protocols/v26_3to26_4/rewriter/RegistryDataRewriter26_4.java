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
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.RegistryEntry;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.rewriter.RegistryDataRewriter;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.util.TagUtil;
import java.util.Iterator;
import java.util.Map;

public final class RegistryDataRewriter26_4 extends RegistryDataRewriter {

    // Previously used to explicitly play no sound, sounds have become optional instead
    private static final String EMPTY_SOUND = "intentionally_empty";
    private static final String HAS_SKY_OCCLUDER = "visual/has_sky_occluder";

    public RegistryDataRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);

        for (final String registry : new String[]{"cat_sound_variant", "chicken_sound_variant", "cow_sound_variant", "pig_sound_variant", "wolf_sound_variant", "sulfur_cube_archetype"}) {
            addHandler(registry, (key, tag) -> removeEmptySounds(tag));
        }
        addTagHandler("block_transformer", (key, tag) -> removeEmptySounds(tag));
        addEnchantmentEffectRewriter("explode", RegistryDataRewriter26_4::removeEmptySounds);
    }

    @Override
    public void updateEnchantments(final UserConnection connection, final RegistryEntry[] entries) {
        super.updateEnchantments(connection, entries);

        // Flowing fluids are now a property of the source fluid instead of their own fluid
        for (final RegistryEntry entry : entries) {
            if (entry.tag() != null) {
                TagUtil.handleDeep(entry.tag(), (key, tag) -> {
                    if ("fluids".equals(key)) {
                        updateFluids(tag);
                    }
                    return tag;
                });
            }
        }
    }

    @Override
    public void updateDimensionTypes(final RegistryEntry[] entries) {
        super.updateDimensionTypes(entries);

        // Previously implied by the overworld skybox
        for (final RegistryEntry entry : entries) {
            if (!(entry.tag() instanceof final CompoundTag tag)) {
                continue;
            }

            final String skybox = tag.getString("skybox", "overworld");
            if (!Key.equals(skybox, "overworld")) {
                continue;
            }

            CompoundTag attributes = tag.getCompoundTag("attributes");
            if (attributes == null) {
                attributes = new CompoundTag();
                tag.put("attributes", attributes);
            }
            if (!TagUtil.containsNamespaced(attributes, HAS_SKY_OCCLUDER)) {
                attributes.putBoolean(Key.namespaced(HAS_SKY_OCCLUDER), true);
            }
        }
    }

    private static void updateFluids(final Tag tag) {
        if (tag instanceof final StringTag stringTag) {
            stringTag.setValue(sourceFluid(stringTag.getValue()));
        } else if (tag instanceof final ListTag<?> listTag && listTag.getElementType() == StringTag.class) {
            for (final Tag element : listTag) {
                final StringTag fluid = (StringTag) element;
                fluid.setValue(sourceFluid(fluid.getValue()));
            }
        }
    }

    private static String sourceFluid(final String fluid) {
        return switch (Key.stripMinecraftNamespace(fluid)) {
            case "flowing_water" -> "minecraft:water";
            case "flowing_lava" -> "minecraft:lava";
            default -> fluid;
        };
    }

    private static void removeEmptySounds(final Tag tag) {
        if (tag instanceof final ListTag<?> listTag) {
            for (final Tag element : listTag) {
                removeEmptySounds(element);
            }
            return;
        }
        if (!(tag instanceof final CompoundTag compoundTag)) {
            return;
        }

        final Iterator<Map.Entry<String, Tag>> iterator = compoundTag.entrySet().iterator();
        while (iterator.hasNext()) {
            final Tag value = iterator.next().getValue();
            if (isEmptySound(value)) {
                iterator.remove();
            } else {
                removeEmptySounds(value);
            }
        }
    }

    private static boolean isEmptySound(final Tag tag) {
        if (tag instanceof final StringTag stringTag) {
            return isEmptySoundId(stringTag.getValue());
        }
        // Direct sound events
        if (tag instanceof final CompoundTag compoundTag) {
            final StringTag soundId = compoundTag.getStringTag("sound_id");
            return soundId != null && isEmptySoundId(soundId.getValue());
        }
        return false;
    }

    private static boolean isEmptySoundId(final String id) {
        // Compare as plain text, other strings in these entries (tag references, text) aren't valid identifiers
        return Key.stripMinecraftNamespace(id).equals(EMPTY_SOUND);
    }
}
