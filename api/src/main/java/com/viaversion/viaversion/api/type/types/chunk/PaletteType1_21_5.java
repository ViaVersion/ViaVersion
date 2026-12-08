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

import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.type.types.LongArrayType;
import io.netty.buffer.ByteBuf;

// Values are written without the explicit length, as the length is always known
public final class PaletteType1_21_5 extends PaletteType1_18 {

    public PaletteType1_21_5(final PaletteType type, final int globalPaletteBits) {
        super(type, globalPaletteBits);
    }

    public PaletteType1_21_5(final PaletteType type, final int globalPaletteBits, final int entryCount, final int highestBitsPerValue) {
        super(type, globalPaletteBits, entryCount, highestBitsPerValue);
    }

    @Override
    protected long[] readValues(final ByteBuf buffer, final int expectedLength) {
        return expectedLength != 0 ? LongArrayType.readFixedLength(buffer, expectedLength) : EMPTY_VALUES;
    }

    @Override
    protected void writeValues(final ByteBuf buffer, final long[] values) {
        LongArrayType.writeFixedLength(buffer, values);
    }

    @Override
    protected int serializedValuesSize(final int values) {
        return Long.BYTES * values;
    }
}
