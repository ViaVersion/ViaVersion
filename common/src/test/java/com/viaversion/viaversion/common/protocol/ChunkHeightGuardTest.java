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

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.entity.DimensionData;
import com.viaversion.viaversion.api.data.entity.EntityTracker;
import com.viaversion.viaversion.api.minecraft.ChunkPosition;
import com.viaversion.viaversion.api.minecraft.chunks.Chunk;
import com.viaversion.viaversion.api.minecraft.chunks.Chunk1_21_5;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSectionImpl;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl;
import com.viaversion.viaversion.api.minecraft.chunks.Heightmap;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.protocol.packet.Direction;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.chunk.ChunkBiomesType1_21_5;
import com.viaversion.viaversion.api.type.types.chunk.ChunkBiomesType26_4;
import com.viaversion.viaversion.api.type.types.chunk.ChunkType26_1;
import com.viaversion.viaversion.common.PlatformTestBase;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.data.entity.DimensionDataImpl;
import com.viaversion.viaversion.exception.CancelException;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.rewriter.block.ChunkHeightGuard;
import com.viaversion.viaversion.util.MathUtil;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 26.3 server, 26.4 client: a level chunk of the previous dimension sent right after a respawn is dropped instead of
 * disconnecting the player, together with the light updates of that chunk, and a chunks_biomes entry of another height
 * is left out of the packet. Other chunk read errors still surface.
 */
class ChunkHeightGuardTest extends PlatformTestBase {

    private static final int BIOME_BITS = 7;
    private static final int STONE = 1;
    private static final int PLAINS = 40;

    private UserConnection connection;
    private Protocol26_3To26_4 protocol;

    @BeforeEach
    void connection() {
        final UserConnectionImpl user = new UserConnectionImpl(null);
        user.getProtocolInfo().setProtocolVersion(ProtocolVersion.v26_4);
        user.getProtocolInfo().setServerProtocolVersion(ProtocolVersion.v26_3);
        protocol = Via.getManager().getProtocolManager().getProtocol(Protocol26_3To26_4.class);
        protocol.init(user);
        final EntityTracker tracker = protocol.getEntityRewriter().tracker(user);
        final Map<String, DimensionData> dimensions = new HashMap<>();
        dimensions.put("overworld", new DimensionDataImpl(0, -64, 384));
        dimensions.put("the_nether", new DimensionDataImpl(1, 0, 256));
        tracker.setDimensions(dimensions);
        tracker.setBiomesSent(65);
        this.connection = user;
    }

    @Test
    void staleNetherChunkAfterRespawnIsDropped() throws Exception {
        respawn(1, "minecraft:the_nether");
        Assertions.assertTrue(passes(levelChunk263(16, 5, 5)), "nether chunk in the nether");
        respawn(0, "minecraft:overworld");

        // the stale nether chunk arrives after the overworld respawn: dropped, no exception
        Assertions.assertFalse(passes(levelChunk263(16, 5, 5)), "stale nether chunk must be cancelled");
        final ChunkHeightGuard guard = connection.get(ChunkHeightGuard.class);
        Assertions.assertNotNull(guard);
        Assertions.assertEquals(1, guard.droppedChunkPackets());

        // its light update is dropped, another chunk's is not
        Assertions.assertFalse(passes(lightUpdate(5, 5)), "light update of the dropped chunk");
        Assertions.assertTrue(passes(lightUpdate(6, 5)), "light update of another chunk");
        Assertions.assertEquals(1, guard.droppedLightPackets());

        // the real overworld chunk at that position passes, and its light again
        Assertions.assertTrue(passes(levelChunk263(24, 5, 5)), "overworld chunk");
        Assertions.assertTrue(passes(lightUpdate(5, 5)), "light update after the valid chunk");

        // the reverse direction: an overworld chunk after the nether respawn
        respawn(1, "minecraft:the_nether");
        Assertions.assertFalse(passes(levelChunk263(24, 9, 9)), "stale overworld chunk in the nether");
        Assertions.assertEquals(2, guard.droppedChunkPackets());
        respawn(0, "minecraft:overworld");
        Assertions.assertTrue(passes(lightUpdate(9, 9)), "dimension change forgets the dropped positions");
    }

    @Test
    void staleBiomeEntryIsLeftOut() throws Exception {
        respawn(0, "minecraft:overworld");
        final ByteBuf buf = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(buf, 2);
        Types.CHUNK_POSITION.write(buf, new ChunkPosition(1, 1));
        new ChunkBiomesType1_21_5(16, BIOME_BITS).write(buf, biomes(16, ChunkSection.BIOME_SIZE)); // nether entry
        Types.CHUNK_POSITION.write(buf, new ChunkPosition(2, 2));
        new ChunkBiomesType1_21_5(24, BIOME_BITS).write(buf, biomes(24, ChunkSection.BIOME_SIZE));

        final PacketWrapper wrapper = PacketWrapper.create(ClientboundPackets26_3.CHUNKS_BIOMES, buf, connection);
        protocol.transform(Direction.CLIENTBOUND, State.PLAY, wrapper);
        final ByteBuf out = Unpooled.buffer();
        wrapper.setPacketType(null);
        wrapper.writeToBuffer(out);
        Assertions.assertEquals(1, Types.VAR_INT.readPrimitive(out), "one entry kept");
        Assertions.assertEquals(new ChunkPosition(2, 2), Types.CHUNK_POSITION.read(out));
        Assertions.assertEquals(24, new ChunkBiomesType26_4(24, BIOME_BITS).read(out).length);
        Assertions.assertEquals(1, connection.get(ChunkHeightGuard.class).droppedBiomeEntries());

        // only stale entries: the packet is cancelled
        final ByteBuf only = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(only, 1);
        Types.CHUNK_POSITION.write(only, new ChunkPosition(1, 1));
        new ChunkBiomesType1_21_5(16, BIOME_BITS).write(only, biomes(16, ChunkSection.BIOME_SIZE));
        Assertions.assertFalse(passes(PacketWrapper.create(ClientboundPackets26_3.CHUNKS_BIOMES, only, connection)));
    }

    @Test
    void otherChunkErrorsStillSurface() {
        respawn(0, "minecraft:overworld");
        final ByteBuf buf = Unpooled.buffer();
        buf.writeInt(0);
        buf.writeInt(0);
        Types.VAR_INT.writePrimitive(buf, 0);
        Types.VAR_INT.writePrimitive(buf, 3);
        buf.writeBytes(new byte[]{0, 5, 0}); // a section cut after 3 bytes
        final PacketWrapper wrapper = PacketWrapper.create(ClientboundPackets26_3.LEVEL_CHUNK_WITH_LIGHT, buf, connection);
        Assertions.assertThrows(InformativeException.class, () -> protocol.transform(Direction.CLIENTBOUND, State.PLAY, wrapper));
    }

    private void respawn(final int dimensionId, final String world) {
        protocol.getEntityRewriter().trackWorldDataByKey1_20_5(connection, dimensionId, world);
    }

    private boolean passes(final PacketWrapper wrapper) throws Exception {
        try {
            protocol.transform(Direction.CLIENTBOUND, State.PLAY, wrapper);
            return !wrapper.isCancelled();
        } catch (final CancelException e) {
            return false;
        }
    }

    private PacketWrapper levelChunk263(final int sections, final int x, final int z) {
        final int blockBits = MathUtil.ceilLog2(protocol.getMappingData().getBlockStateMappings().size());
        final ByteBuf buf = Unpooled.buffer();
        new ChunkType26_1(sections, blockBits, BIOME_BITS).write(buf, chunk(sections, x, z, ChunkSection.BIOME_SIZE));
        buf.writeBytes(new byte[]{0, 0, 0, 0, 0, 0}); // light data placeholder (masks, arrays): passed through untouched
        return PacketWrapper.create(ClientboundPackets26_3.LEVEL_CHUNK_WITH_LIGHT, buf, connection);
    }

    private PacketWrapper lightUpdate(final int x, final int z) {
        final ByteBuf buf = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(buf, x);
        Types.VAR_INT.writePrimitive(buf, z);
        buf.writeBytes(new byte[]{0, 0, 0, 0, 0, 0});
        return PacketWrapper.create(ClientboundPackets26_3.LIGHT_UPDATE, buf, connection);
    }

    private static Chunk chunk(final int sections, final int x, final int z, final int biomeSize) {
        final ChunkSection[] array = new ChunkSection[sections];
        for (int i = 0; i < sections; i++) {
            final ChunkSectionImpl section = new ChunkSectionImpl();
            final DataPaletteImpl blocks = new DataPaletteImpl(ChunkSection.SIZE);
            for (int j = 0; j < ChunkSection.SIZE; j++) {
                blocks.setIdAt(j, (j + i) % 3 == 0 ? STONE : 0); // indirect palette: a realistic section
            }
            section.addPalette(PaletteType.BLOCKS, blocks);
            section.addPalette(PaletteType.BIOMES, biomePalette(biomeSize, PLAINS + (i & 1)));
            section.setNonAirBlocksCount(ChunkSection.SIZE / 3);
            array[i] = section;
        }
        return new Chunk1_21_5(x, z, array, new Heightmap[0], new ArrayList<>());
    }

    private static DataPalette[] biomes(final int sections, final int size) {
        final DataPalette[] palettes = new DataPalette[sections];
        for (int i = 0; i < sections; i++) {
            palettes[i] = biomePalette(size, PLAINS + (i & 1));
        }
        return palettes;
    }

    private static DataPalette biomePalette(final int size, final int biome) {
        final DataPaletteImpl palette = new DataPaletteImpl(size, 1);
        palette.addId(biome);
        return palette;
    }
}
