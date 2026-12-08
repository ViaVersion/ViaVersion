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
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.rewriter.text.NBTComponentRewriter;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.util.TagUtil;

public final class ComponentRewriter26_4 extends NBTComponentRewriter<ClientboundPacket26_3> {

    public ComponentRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);
    }

    @Override
    protected void handleShowItem(final UserConnection connection, final CompoundTag itemTag, final CompoundTag componentsTag) {
        super.handleShowItem(connection, itemTag, componentsTag);
        if (componentsTag == null) {
            return;
        }

        final CompoundTag consumable = TagUtil.getNamespacedCompoundTag(componentsTag, "consumable");
        if (consumable != null) {
            removeIntentionallyEmptySound(consumable, "sound");
        }

        final CompoundTag equippable = TagUtil.getNamespacedCompoundTag(componentsTag, "equippable");
        if (equippable != null) {
            removeIntentionallyEmptySound(equippable, "equip_sound");
            removeIntentionallyEmptySound(equippable, "shearing_sound");
        }
    }

    private static void removeIntentionallyEmptySound(final CompoundTag tag, final String key) {
        final Tag soundTag = tag.get(key);
        if (soundTag instanceof final StringTag stringTag && Key.equals(stringTag.getValue(), "intentionally_empty")) {
            tag.remove(key);
        } else if (soundTag instanceof final CompoundTag compoundTag) {
            final String soundId = compoundTag.getString("sound_id");
            if (soundId != null && Key.equals(soundId, "intentionally_empty")) {
                tag.remove(key);
            }
        }
    }
}
