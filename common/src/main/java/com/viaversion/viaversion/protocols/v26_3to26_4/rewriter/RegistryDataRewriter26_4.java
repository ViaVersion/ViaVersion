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
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.rewriter.RegistryDataRewriter;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.util.TagUtil;

public final class RegistryDataRewriter26_4 extends RegistryDataRewriter {

    public RegistryDataRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);
    }

    @Override
    public void updateDialogBody(final UserConnection connection, final CompoundTag tag) {
        super.updateDialogBody(connection, tag);
        if (!Key.equals(tag.getString("type"), "item")) {
            return;
        }

        final CompoundTag itemTag = tag.getCompoundTag("item");
        final CompoundTag componentsTag = itemTag != null ? itemTag.getCompoundTag("components") : null;
        if (componentsTag == null) {
            return;
        }

        CompoundTag tooltipDisplay = TagUtil.getNamespacedCompoundTag(componentsTag, "tooltip_display");
        if (tooltipDisplay == null) {
            tooltipDisplay = new CompoundTag();
            componentsTag.put("minecraft:tooltip_display", tooltipDisplay);
        }
        tooltipDisplay.putBoolean("split_lines", false);
    }
}
