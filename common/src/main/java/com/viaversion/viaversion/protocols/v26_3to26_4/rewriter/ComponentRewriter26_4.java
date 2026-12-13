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
import com.viaversion.nbt.tag.NumberTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.data.MaxDamage26_4;
import com.viaversion.viaversion.rewriter.text.NBTComponentRewriter;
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

        BlockItemPacketRewriter26_4.keepLongTooltipLines(componentsTag);

        final NumberTag damage = TagUtil.getNamespacedNumberTag(componentsTag, "damage");
        if (damage == null || TagUtil.containsNamespaced(componentsTag, "unbreakable")) {
            return;
        }

        final NumberTag customMaxDamage = TagUtil.getNamespacedNumberTag(componentsTag, "max_damage");
        final int maxDamage = customMaxDamage != null
            ? customMaxDamage.asInt()
            : MaxDamage26_4.maxDamage(protocol.getMappingData().getFullItemMappings().mappedId(itemTag.getString("id")));
        if (maxDamage > 0 && damage.asInt() >= maxDamage) {
            componentsTag.putInt(TagUtil.getNamespacedTagKey(componentsTag, "damage"), maxDamage - 1);
        }
    }
}
