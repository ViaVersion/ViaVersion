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
package com.viaversion.viaversion.protocols.v1_12_2to1_13.blockconnections;

import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.blockconnections.providers.UserBlockData;

public class GlassConnectionHandler extends AbstractFenceConnectionHandler {

    static void init() {
        new GlassConnectionHandler("pane").registerInitAction("minecraft:white_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:orange_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:magenta_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:light_blue_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:yellow_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:lime_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:pink_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:gray_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:light_gray_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:cyan_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:purple_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:blue_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:brown_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:green_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:red_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:black_stained_glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:glass_pane");
        new GlassConnectionHandler("pane").registerInitAction("minecraft:iron_bars");
    }

    public GlassConnectionHandler(String blockConnections) {
        super(blockConnections);
    }

    @Override
    protected byte getStates(UserConnection user, UserBlockData blockData, BlockPosition position) {
        byte states = super.getStates(user, blockData, position);
        if (states != 0) return states;

        ProtocolInfo protocolInfo = user.getProtocolInfo();
        return protocolInfo.serverProtocolVersion().olderThanOrEqualTo(ProtocolVersion.v1_8)
            && protocolInfo.serverProtocolVersion().isKnown() ? 0xF : states;
    }
}
