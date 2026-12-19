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
package com.viaversion.viaversion.common.protocol;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.minecraft.Environment;
import com.viaversion.viaversion.api.minecraft.chunks.Chunk;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.protocol.packet.Direction;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.types.chunk.ChunkType1_9_3;
import com.viaversion.viaversion.api.type.types.chunk.ChunkType1_13;
import com.viaversion.viaversion.common.PlatformTestBase;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.exception.CancelException;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.Protocol1_12_2To1_13;
import com.viaversion.viaversion.protocols.v1_12to1_12_1.packet.ClientboundPackets1_12_1;
import com.viaversion.viaversion.util.ChunkUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class TrappedChestTest extends PlatformTestBase {

    @Test
    void distinguishesChestBlockEntitiesInChunk() throws CancelException {
        final Protocol1_12_2To1_13 protocol = Via.getManager().getProtocolManager().getProtocol(Protocol1_12_2To1_13.class);
        final UserConnectionImpl user = new UserConnectionImpl(null);
        protocol.init(user);

        final Chunk chunk = ChunkUtil.createEmptyChunk(-1, 2);
        addChest(chunk, -11, 54);
        addChest(chunk, -7, 146);

        final PacketWrapper wrapper = PacketWrapper.create(ClientboundPackets1_12_1.LEVEL_CHUNK, user);
        wrapper.write(ChunkType1_9_3.forEnvironment(Environment.NORMAL), chunk);
        wrapper.resetReader();
        protocol.transform(Direction.CLIENTBOUND, State.PLAY, wrapper);

        final Chunk translated = wrapper.get(ChunkType1_13.forEnvironment(Environment.NORMAL), 0);
        assertEquals("minecraft:chest", translated.getBlockEntities().get(0).getString("id"));
        assertEquals("minecraft:trapped_chest", translated.getBlockEntities().get(1).getString("id"));
    }

    private static void addChest(final Chunk chunk, final int x, final int blockId) {
        final CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:chest");
        tag.putInt("x", x);
        tag.putInt("y", 20);
        tag.putInt("z", 38);
        chunk.getBlockEntities().add(tag);
        chunk.getSections()[1].palette(PaletteType.BLOCKS).setIdAt(x & 15, 4, 6, (blockId << 4) | 2);
    }
}
