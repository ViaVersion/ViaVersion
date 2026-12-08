/*
 * This file is part of ViaVersion - https://github.com/ViaVersion/ViaVersion
 * Copyright (C) 2016-2026 ViaVersion and contributors
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.viaversion.viaversion.api.type.types.chunk;

import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.LongArrayType;
import com.viaversion.viaversion.api.type.types.VarIntType;
import com.viaversion.viaversion.util.CompactArrayUtil;
import com.viaversion.viaversion.util.MathUtil;
import io.netty.buffer.ByteBuf;

/**
 * Paletted container of 16x16x16 values, as used by both block states and biomes as of 26.4.
 * <p>
 * Every bit count up to 8 uses a local palette, anything above it uses the global palette. Unlike in older versions,
 * the global palette bits of biomes may be lower than the maximum local bit count, so it is never inferred from the bit count alone.
 */
public final class PaletteType26_4 extends PaletteTypeBase {
    private static final int SIZE = ChunkSection.SIZE;
    private static final int MAX_LOCAL_BITS = 8;
    private static final int MIN_BLOCK_BITS = 4;
    private final PaletteType type;
    private final int globalPaletteBits;

    public PaletteType26_4(final PaletteType type, final int globalPaletteBits) {
        this.type = type;
        this.globalPaletteBits = globalPaletteBits;
    }

    @Override
    public DataPalette read(final ByteBuf buffer) {
        int bitsPerValue = buffer.readByte();
        if (bitsPerValue == 0) {
            // Single value storage without values
            final DataPaletteImpl palette = new DataPaletteImpl(SIZE, 1);
            palette.addId(Types.VAR_INT.readPrimitive(buffer));
            return palette;
        }

        final boolean global = bitsPerValue < 0 || bitsPerValue > MAX_LOCAL_BITS;
        final DataPaletteImpl palette;
        if (global) {
            bitsPerValue = globalPaletteBits;
            palette = new DataPaletteImpl(SIZE);
        } else {
            if (type == PaletteType.BLOCKS && bitsPerValue < MIN_BLOCK_BITS) {
                bitsPerValue = MIN_BLOCK_BITS; // Linear block palette values are always 4 bits
            }

            final int paletteLength = Types.VAR_INT.readPrimitive(buffer);
            palette = new DataPaletteImpl(SIZE, paletteLength);
            for (int i = 0; i < paletteLength; i++) {
                palette.addId(Types.VAR_INT.readPrimitive(buffer));
            }
        }

        final int valuesPerLong = (char) (64 / bitsPerValue);
        final long[] values = LongArrayType.readFixedLength(buffer, (SIZE + valuesPerLong - 1) / valuesPerLong);
        if (global) {
            CompactArrayUtil.iterateCompactArrayWithPadding(bitsPerValue, SIZE, values, palette::setIdAt);
        } else {
            palette.setPaletteIndexes(values, bitsPerValue, valuesPerLong);
        }
        return palette;
    }

    @Override
    public void write(final ByteBuf buffer, final DataPalette palette) {
        final int size = palette.size();
        if (size == 1) {
            buffer.writeByte(0);
            Types.VAR_INT.writePrimitive(buffer, palette.idByIndex(0));
            return;
        }

        final int localBitsPerValue = localBitsPerValue(size);
        final boolean global = localBitsPerValue > MAX_LOCAL_BITS;
        final int bitsPerValue = global ? globalPaletteBits : localBitsPerValue;
        buffer.writeByte(bitsPerValue);
        if (!global) {
            Types.VAR_INT.writePrimitive(buffer, size);
            for (int i = 0; i < size; i++) {
                Types.VAR_INT.writePrimitive(buffer, palette.idByIndex(i));
            }
        }

        LongArrayType.writeFixedLength(buffer, palette.createPackedValues(bitsPerValue, SIZE, global));
    }

    @Override
    public int serializedSize(final DataPalette palette) {
        final int size = palette.size();
        if (size == 1) {
            return Byte.BYTES + VarIntType.varIntLength(palette.idByIndex(0));
        }

        final int localBitsPerValue = localBitsPerValue(size);
        final boolean global = localBitsPerValue > MAX_LOCAL_BITS;
        final int bitsPerValue = global ? globalPaletteBits : localBitsPerValue;
        int serializedSize = Byte.BYTES;
        if (!global) {
            serializedSize += VarIntType.varIntLength(size);
            for (int i = 0; i < size; i++) {
                serializedSize += VarIntType.varIntLength(palette.idByIndex(i));
            }
        }

        final int valuesPerLong = 64 / bitsPerValue;
        return serializedSize + Long.BYTES * ((SIZE + valuesPerLong - 1) / valuesPerLong);
    }

    private int localBitsPerValue(final int size) {
        // Linear block palettes always use at least 4 bits
        final int min = type == PaletteType.BLOCKS ? MIN_BLOCK_BITS : 1;
        return Math.max(min, MathUtil.ceilLog2(size));
    }
}
