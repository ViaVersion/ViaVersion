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

import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.VarIntType;
import com.viaversion.viaversion.util.CompactArrayUtil;
import com.viaversion.viaversion.util.MathUtil;
import io.netty.buffer.ByteBuf;

public class PaletteType1_18 extends PaletteTypeBase {
    protected final int globalPaletteBits;
    protected final PaletteType type;
    protected final int size;
    protected final int highestBitsPerValue;

    public PaletteType1_18(final PaletteType type, final int globalPaletteBits) {
        this(type, type.size(), type.highestBitsPerValue(), globalPaletteBits);
    }

    public PaletteType1_18(final PaletteType type, final int size, final int highestBitsPerValue, final int globalPaletteBits) {
        this.globalPaletteBits = globalPaletteBits;
        this.type = type;
        this.size = size;
        this.highestBitsPerValue = highestBitsPerValue;
    }

    @Override
    public DataPalette read(final ByteBuf buffer) {
        int bitsPerValue = buffer.readByte();
        final DataPaletteImpl palette;
        if (bitsPerValue == 0) {
            // Single value storage
            palette = new DataPaletteImpl(size, 1);
            palette.addId(Types.VAR_INT.readPrimitive(buffer));
            readValues(buffer, 0, false, palette);
            return palette;
        }

        final boolean globalPalette = bitsPerValue < 0 || bitsPerValue > highestBitsPerValue;
        if (globalPalette) {
            bitsPerValue = globalPaletteBits;
        } else if (type == PaletteType.BLOCKS && bitsPerValue < 4) {
            bitsPerValue = 4; // Linear block palette values are always 4 bits
        }

        // Read palette
        if (!globalPalette) {
            final int paletteLength = Types.VAR_INT.readPrimitive(buffer);
            palette = new DataPaletteImpl(size, paletteLength);
            for (int i = 0; i < paletteLength; i++) {
                palette.addId(Types.VAR_INT.readPrimitive(buffer));
            }
        } else {
            palette = new DataPaletteImpl(size);
        }

        // Read values
        readValues(buffer, bitsPerValue, globalPalette, palette);
        return palette;
    }

    @Deprecated(forRemoval = true)
    protected void readValues(final ByteBuf buffer, final int bitsPerValue, final DataPaletteImpl palette) {
        readValues(buffer, bitsPerValue, bitsPerValue == globalPaletteBits, palette);
    }

    protected void readValues(final ByteBuf buffer, final int bitsPerValue, final boolean globalPalette, final DataPaletteImpl palette) {
        final long[] values = Types.LONG_ARRAY_PRIMITIVE.read(buffer);
        if (values.length == 0 || bitsPerValue == 0) {
            return;
        }

        final int valuesPerLong = (char) (64 / bitsPerValue);
        final int expectedLength = (size + valuesPerLong - 1) / valuesPerLong;
        if (values.length == expectedLength) {
            if (globalPalette) {
                CompactArrayUtil.iterateCompactArrayWithPadding(bitsPerValue, size, values, palette::setIdAt);
            } else {
                palette.setPaletteIndexes(values, bitsPerValue, valuesPerLong);
            }
        }
    }

    @Override
    public void write(final ByteBuf buffer, final DataPalette palette) {
        final int paletteSize = palette.size();
        if (paletteSize == 1) {
            // Single value palette
            buffer.writeByte(0); // 0 bit storage
            Types.VAR_INT.writePrimitive(buffer, palette.idByIndex(0));
            writeValues(buffer, palette, 0, false);
            return;
        }

        int bitsPerValue = indirectBitsPerValue(paletteSize);
        final boolean globalPalette = bitsPerValue > highestBitsPerValue;
        if (globalPalette) {
            bitsPerValue = globalPaletteBits;
        }
        buffer.writeByte(bitsPerValue);

        if (!globalPalette) {
            // Write palette
            Types.VAR_INT.writePrimitive(buffer, paletteSize);
            for (int i = 0; i < paletteSize; i++) {
                Types.VAR_INT.writePrimitive(buffer, palette.idByIndex(i));
            }
        }

        writeValues(buffer, palette, bitsPerValue, globalPalette);
    }

    @Deprecated(forRemoval = true)
    protected void writeValues(final ByteBuf buffer, final DataPalette palette, final int bitsPerValue) {
        writeValues(buffer, palette, bitsPerValue, bitsPerValue == globalPaletteBits);
    }

    protected void writeValues(final ByteBuf buffer, final DataPalette palette, final int bitsPerValue, final boolean globalPalette) {
        if (bitsPerValue == 0) {
            // Single value storage with the first palette entry
            Types.VAR_INT.writePrimitive(buffer, 0);
            return;
        }

        final long[] values = palette.createPackedValues(bitsPerValue, size, globalPalette);
        Types.LONG_ARRAY_PRIMITIVE.write(buffer, values);
    }

    private int indirectBitsPerValue(final int paletteSize) {
        // 1, 2, and 3 bit linear block palettes can't be read by the client
        final int min = type == PaletteType.BLOCKS ? 4 : 1;
        return Math.max(min, MathUtil.ceilLog2(paletteSize));
    }

    @Override
    public int serializedSize(final DataPalette palette) {
        // This is a bit of extra work, but worth it to avoid otherwise having to allocate and write to an extra buffer.
        // On top of saving memory, it provides small but measurable speedup compared to writing to a separate buffer and then back
        final int paletteSize = palette.size();
        final int serializedValuesSize;
        int serializedTypesSize = 0;
        if (paletteSize == 1) {
            serializedTypesSize = VarIntType.varIntLength(palette.idByIndex(0));
            serializedValuesSize = serializedValuesSize(0);
        } else {
            int bitsPerValue = indirectBitsPerValue(paletteSize);
            final boolean globalPalette = bitsPerValue > highestBitsPerValue;
            if (globalPalette) {
                bitsPerValue = globalPaletteBits;
            } else {
                serializedTypesSize = VarIntType.varIntLength(paletteSize);
                for (int i = 0; i < paletteSize; i++) {
                    serializedTypesSize += VarIntType.varIntLength(palette.idByIndex(i));
                }
            }

            final int valuesPerLong = 64 / bitsPerValue;
            final int values = (size + valuesPerLong - 1) / valuesPerLong;
            serializedValuesSize = serializedValuesSize(values);
        }

        return Byte.BYTES + serializedTypesSize + serializedValuesSize;
    }

    protected int serializedValuesSize(final int values) {
        return VarIntType.varIntLength(values) + (Long.BYTES * values);
    }
}
