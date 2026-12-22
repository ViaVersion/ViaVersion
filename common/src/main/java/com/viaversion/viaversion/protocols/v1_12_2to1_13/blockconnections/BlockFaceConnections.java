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

import com.google.common.base.Preconditions;
import com.viaversion.viaversion.api.minecraft.BlockFace;
import java.util.Arrays;
import java.util.List;

/**
 * Block face connections packed into a single int: 4 bits (one per horizontal face, indexed by
 * {@link BlockFace#ordinal()}) for each connection type, plus flags for pre-1.12 stairs and fence gates.
 */
public final class BlockFaceConnections {
    private static final List<String> CONNECTION_TYPES = Arrays.asList("fence", "netherFence", "pane", "cobbleWall", "redstone", "allFalseIfStairPre1_12");
    private static final int MAGIC_STAIRS_ID = connectionTypeId("allFalseIfStairPre1_12");
    private static final int MAGIC_STAIRS_FLAG = 1 << 24;
    static final int FENCE_GATE_FLAG = 1 << 25;

    private BlockFaceConnections() {
    }

    public static int connectionTypeId(final String blockConnection) {
        final int connectionTypeId = CONNECTION_TYPES.indexOf(blockConnection);
        Preconditions.checkArgument(connectionTypeId != -1, "Unknown connection type: " + blockConnection);
        return connectionTypeId;
    }

    static int addToProfile(final int profile, final int connectionTypeId, final byte connections) {
        if (connectionTypeId == MAGIC_STAIRS_ID) {
            return profile | MAGIC_STAIRS_FLAG;
        }
        return profile | (connections & 0xF) << (connectionTypeId * 4);
    }

    static boolean connectsTo(final int profile, final int blockConnectionTypeId, final BlockFace face, final boolean pre1_12AbstractFence) {
        if (pre1_12AbstractFence) {
            if ((profile & MAGIC_STAIRS_FLAG) != 0) {
                return false;
            }
            if ((profile & FENCE_GATE_FLAG) != 0) {
                // Fences and walls connected to gates regardless of their facing before 1.12.
                return (profile & (0xF << (blockConnectionTypeId * 4))) != 0;
            }
        }
        return (profile & 1 << (blockConnectionTypeId * 4 + face.ordinal())) != 0;
    }
}
