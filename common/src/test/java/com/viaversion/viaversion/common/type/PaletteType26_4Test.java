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

import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.type.types.chunk.PaletteType26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class PaletteType26_4Test {

    @Test
    void testSingleValue() {
        final DataPalette palette = createPalette(1);
        final ByteBuf buf = roundTrip(new PaletteType26_4(PaletteType.BIOMES, 7), palette);
        Assertions.assertEquals(0, buf.getByte(0), "Single value palettes use 0 bits");
        Assertions.assertEquals(2, buf.readableBytes());
    }

    @Test
    void testLocalPaletteWithGlobalBitCount() {
        // 100 biomes need 7 bits, the same as the global palette, but still have to use a local palette
        final DataPalette palette = createPalette(100);
        final ByteBuf buf = roundTrip(new PaletteType26_4(PaletteType.BIOMES, 7), palette);
        Assertions.assertEquals(7, buf.getByte(0));
    }

    @Test
    void testGlobalPalette() {
        final DataPalette palette = createPalette(300);
        final ByteBuf buf = roundTrip(new PaletteType26_4(PaletteType.BIOMES, 10), palette);
        Assertions.assertEquals(10, buf.getByte(0));
    }

    @Test
    void testBlockPalette() {
        final DataPalette palette = createPalette(3);
        final ByteBuf buf = roundTrip(new PaletteType26_4(PaletteType.BLOCKS, 15), palette);
        Assertions.assertEquals(4, buf.getByte(0), "Linear block palettes always use at least 4 bits");
    }

    private static ByteBuf roundTrip(final PaletteType26_4 type, final DataPalette palette) {
        final ByteBuf buf = Unpooled.buffer();
        type.write(buf, palette);
        Assertions.assertEquals(type.serializedSize(palette), buf.readableBytes(), "Serialized size mismatch");

        final ByteBuf readBuf = buf.duplicate();
        final DataPalette read = type.read(readBuf);
        Assertions.assertEquals(0, readBuf.readableBytes(), "Not all data was read");
        for (int i = 0; i < ChunkSection.SIZE; i++) {
            Assertions.assertEquals(palette.idAt(i), read.idAt(i), "Value mismatch at index " + i);
        }
        return buf;
    }

    private static DataPalette createPalette(final int distinctValues) {
        final DataPaletteImpl palette = new DataPaletteImpl(ChunkSection.SIZE);
        for (int i = 0; i < ChunkSection.SIZE; i++) {
            palette.setIdAt(i, (i * 31) % distinctValues);
        }
        return palette;
    }
}
