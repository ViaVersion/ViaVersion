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
package com.viaversion.viaversion.common.type;

import com.viaversion.viaversion.api.minecraft.chunks.Chunk;
import com.viaversion.viaversion.api.minecraft.chunks.Chunk1_21_5;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSectionImpl;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl;
import com.viaversion.viaversion.api.minecraft.chunks.Heightmap;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.chunk.ChunkBiomesType1_21_5;
import com.viaversion.viaversion.api.type.types.chunk.ChunkBiomesType26_4;
import com.viaversion.viaversion.api.type.types.chunk.ChunkSectionCountMismatchException;
import com.viaversion.viaversion.api.type.types.chunk.ChunkSectionType26_4;
import com.viaversion.viaversion.api.type.types.chunk.ChunkType26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * A level chunk (or a chunks_biomes entry) whose section data holds another dimension's height, for example a Nether
 * chunk (16 sections) read with the overworld height (24 sections), used to fail deep in the section reader with
 * {@code IndexOutOfBoundsException: readerIndex(N) + length(2) exceeds writerIndex(N)}. The 1.21.5+ chunk types now
 * report it as a stackless {@link ChunkSectionCountMismatchException}, only when the mismatch is certain.
 */
class ChunkSectionCountMismatchTest {

    private static final int BLOCK_BITS = 15;
    private static final int BIOME_BITS = 7;
    private static final int STONE = 1;
    private static final int PLAINS = 40;

    @Test
    void netherChunkReadWithOverworldHeight264() {
        final ByteBuf buf = chunk264(16, 3, -7);
        final ChunkSectionCountMismatchException e = Assertions.assertThrows(ChunkSectionCountMismatchException.class,
            () -> new ChunkType26_4(24, BLOCK_BITS, BIOME_BITS).read(buf));
        Assertions.assertEquals(24, e.expectedSections());
        Assertions.assertEquals(16, e.actualSections());
        Assertions.assertTrue(e.positioned());
        Assertions.assertEquals(3, e.chunkX());
        Assertions.assertEquals(-7, e.chunkZ());
        Assertions.assertEquals(0, e.getStackTrace().length, "stackless");
    }

    @Test
    void overworldChunkReadWithNetherHeight264() {
        final ByteBuf buf = chunk264(24, 0, 0);
        final ChunkSectionCountMismatchException e = Assertions.assertThrows(ChunkSectionCountMismatchException.class,
            () -> new ChunkType26_4(16, BLOCK_BITS, BIOME_BITS).read(buf));
        Assertions.assertEquals(16, e.expectedSections());
        Assertions.assertEquals(24, e.actualSections());
    }

    @Test
    void matchingHeightsStillRead() {
        for (final int sections : new int[]{16, 24, 4}) {
            final ByteBuf buf = chunk264(sections, 1, 2);
            final Chunk chunk = new ChunkType26_4(sections, BLOCK_BITS, BIOME_BITS).read(buf);
            Assertions.assertEquals(sections, chunk.getSections().length);
            Assertions.assertEquals(0, buf.readableBytes());
        }
    }

    @Test
    void zeroPaddingAndTrailingBytesKeepTheOldBehaviour() {
        // 8 zero bytes after the sections: an all-zero section would also parse, keep it as padding (old behaviour)
        Assertions.assertEquals(24, new ChunkType26_4(24, BLOCK_BITS, BIOME_BITS).read(chunk264(24, 0, 0, new byte[8])).getSections().length);
        // bytes that are not whole sections are ignored like before
        Assertions.assertEquals(24, new ChunkType26_4(24, BLOCK_BITS, BIOME_BITS).read(chunk264(24, 0, 0, new byte[]{1, 2, 3})).getSections().length);
    }

    @Test
    void sectionCutInTheMiddleIsNotMasked() {
        final ByteBuf data = sectionData264(24);
        final ByteBuf cut = data.slice(0, data.readableBytes() - 3); // last section truncated
        final ByteBuf buf = Unpooled.buffer();
        buf.writeInt(0);
        buf.writeInt(0);
        Types.VAR_INT.writePrimitive(buf, 0); // heightmaps
        Types.VAR_INT.writePrimitive(buf, cut.readableBytes());
        buf.writeBytes(cut);
        Types.VAR_INT.writePrimitive(buf, 0);
        Assertions.assertThrows(IndexOutOfBoundsException.class, () -> new ChunkType26_4(24, BLOCK_BITS, BIOME_BITS).read(buf));
    }

    @Test
    void biomeEntriesOfAnotherHeight() {
        final ByteBuf buf = Unpooled.buffer();
        new ChunkBiomesType26_4(16, BIOME_BITS).write(buf, biomes(16, ChunkSection.SIZE));
        final ChunkSectionCountMismatchException e = Assertions.assertThrows(ChunkSectionCountMismatchException.class,
            () -> new ChunkBiomesType26_4(24, BIOME_BITS).read(buf));
        Assertions.assertEquals(16, e.actualSections());

        final ByteBuf buf2 = Unpooled.buffer();
        new ChunkBiomesType1_21_5(24, BIOME_BITS).write(buf2, biomes(24, ChunkSection.BIOME_SIZE));
        Assertions.assertEquals(24, Assertions.assertThrows(ChunkSectionCountMismatchException.class,
            () -> new ChunkBiomesType1_21_5(16, BIOME_BITS).read(buf2)).actualSections());

        final ByteBuf ok = Unpooled.buffer();
        new ChunkBiomesType26_4(24, BIOME_BITS).write(ok, biomes(24, ChunkSection.SIZE));
        Assertions.assertEquals(24, new ChunkBiomesType26_4(24, BIOME_BITS).read(ok).length);
    }

    private static ByteBuf chunk264(final int sections, final int x, final int z) {
        return chunk264(sections, x, z, new byte[0]);
    }

    private static ByteBuf chunk264(final int sections, final int x, final int z, final byte[] trailing) {
        final ByteBuf data = sectionData264(sections);
        data.writeBytes(trailing);
        final ByteBuf buf = Unpooled.buffer();
        buf.writeInt(x);
        buf.writeInt(z);
        Types.VAR_INT.writePrimitive(buf, 0); // no heightmaps
        Types.VAR_INT.writePrimitive(buf, data.readableBytes());
        buf.writeBytes(data);
        Types.VAR_INT.writePrimitive(buf, 0); // no block entities
        return buf;
    }

    private static ByteBuf sectionData264(final int sections) {
        final ChunkSectionType26_4 sectionType = new ChunkSectionType26_4(BLOCK_BITS, BIOME_BITS);
        final ByteBuf data = Unpooled.buffer();
        for (final ChunkSection section : chunk(sections, 0, 0, ChunkSection.SIZE).getSections()) {
            sectionType.write(data, section);
        }
        return data;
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
