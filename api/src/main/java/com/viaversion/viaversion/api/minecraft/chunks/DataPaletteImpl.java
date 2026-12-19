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
package com.viaversion.viaversion.api.minecraft.chunks;

import com.google.common.base.Preconditions;
import com.viaversion.viaversion.util.CompactArrayUtil;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.function.IntUnaryOperator;

public final class DataPaletteImpl implements DataPalette {

    private static final int DEFAULT_INITIAL_SIZE = 16;

    private final IntArrayList palette;
    private final int sizeBits;
    private Int2IntMap inversePalette;
    private ChunkData values;

    public DataPaletteImpl(final int valuesLength) {
        this(valuesLength, DEFAULT_INITIAL_SIZE);
    }

    public DataPaletteImpl(final int valuesLength, final int initialSize) {
        values = new SingleChunkData(valuesLength);
        sizeBits = Integer.numberOfTrailingZeros(valuesLength) / 3;
        // Pre-size the palette array
        palette = new IntArrayList(initialSize);
    }

    private Int2IntMap inversePalette() {
        // Lazily build the inverse palette. Most palettes never need it
        if (inversePalette == null) {
            inversePalette = new Int2IntOpenHashMap(palette.size());
            inversePalette.defaultReturnValue(-1);
            for (int i = 0; i < palette.size(); i++) {
                inversePalette.put(palette.getInt(i), i);
            }
        }
        return inversePalette;
    }

    private Int2IntMap emptyInversePalette() {
        if (inversePalette == null) {
            inversePalette = new Int2IntOpenHashMap(palette.size());
            inversePalette.defaultReturnValue(-1);
        } else {
            inversePalette.clear();
        }
        return inversePalette;
    }

    @Override
    public int index(final int x, final int y, final int z) {
        return (y << this.sizeBits | z) << this.sizeBits | x;
    }

    @Override
    public int idAt(final int sectionCoordinate) {
        final int index = values.get(sectionCoordinate);
        return palette.getInt(index);
    }

    @Override
    public void setIdAt(final int sectionCoordinate, final int id) {
        int index = inversePalette().get(id);
        if (index == -1) {
            index = palette.size();
            palette.add(id);
            inversePalette.put(id, index);
        }

        values.set(sectionCoordinate, index);
    }

    @Override
    public int paletteIndexAt(final int packedCoordinate) {
        return values.get(packedCoordinate);
    }

    @Override
    public void setPaletteIndexAt(final int sectionCoordinate, final int index) {
        values.set(sectionCoordinate, index);
    }

    /**
     * Stores palette indexes from a compact long array, replacing all current values.
     * The data is kept packed unless written to; reads extract bits the slow way, since almost all work will use replaceIds or will only have a few reads.
     * <p>
     * Only valid for local palettes (bitsPerValue &lt;= 8).
     *
     * @param data          compact long array
     * @param bitsPerValue  bits per value
     * @param valuesPerLong packked values per long
     */
    public void setPaletteIndexes(final long[] data, final int bitsPerValue, final int valuesPerLong) {
        Preconditions.checkArgument(bitsPerValue <= 8, "Cannot pack global palette");
        values = new PackedChunkData(data, bitsPerValue, valuesPerLong, values.size());
    }

    @Override
    public long[] createPackedValues(final int bitsPerValue, final int entries, final boolean rawIds) {
        if (rawIds) {
            return CompactArrayUtil.createCompactArrayWithPadding(bitsPerValue, entries, this::idAt);
        }

        if (values instanceof final PackedChunkData packed && packed.bitsPerValue == bitsPerValue) {
            // Values were never modified and the width still matches - write them back as-is
            return packed.data;
        }

        final int valuesPerLong = (char) (64 / bitsPerValue);
        final long[] data = new long[(entries + valuesPerLong - 1) / valuesPerLong];
        values.packInto(data, bitsPerValue);
        return data;
    }

    @Override
    public int size() {
        return palette.size();
    }

    @Override
    public int idByIndex(final int index) {
        return palette.getInt(index);
    }

    @Override
    public void setIdByIndex(final int index, final int id) {
        final int oldId = palette.set(index, id);
        if (oldId == id || inversePalette == null) return;

        inversePalette.put(id, index);
        if (inversePalette.get(oldId) == index) {
            inversePalette.remove(oldId);
            for (int i = 0; i < palette.size(); i++) {
                if (palette.getInt(i) == oldId) {
                    inversePalette.put(oldId, i);
                    break;
                }
            }
        }
    }

    @Override
    public void replaceId(final int oldId, final int newId) {
        final int index = inversePalette().remove(oldId);
        if (index == -1) return;

        inversePalette.put(newId, index);
        for (int i = 0; i < palette.size(); i++) {
            if (palette.getInt(i) == oldId) {
                palette.set(i, newId);
            }
        }
    }

    @Override
    public void replaceIds(final IntUnaryOperator mapper) {
        final int oldSize = palette.size();
        if (oldSize == 0) {
            return;
        }

        int writeIndex = 0;
        int[] indexRemap = null;
        int firstCollision = 0;

        final int[] palette = this.palette.elements();
        final Int2IntMap inversePalette = emptyInversePalette();
        for (int readIndex = 0; readIndex < oldSize; readIndex++) {
            final int mappedId = mapper.applyAsInt(palette[readIndex]);
            final int existingIndex = inversePalette.putIfAbsent(mappedId, writeIndex);
            if (existingIndex == -1) {
                palette[writeIndex] = mappedId;
                if (indexRemap != null) {
                    indexRemap[readIndex - firstCollision] = writeIndex;
                }
                writeIndex++;
                continue;
            }

            // The mapped value already exists in the palette. The original index will be removed at the end
            if (indexRemap == null) {
                indexRemap = new int[oldSize - readIndex];
                firstCollision = readIndex;
            }
            indexRemap[readIndex - firstCollision] = existingIndex;
        }

        // If any mapped ids were already present (writeIndex < oldSize),
        // collapse the entries and set values to their shifted palette indexes
        if (indexRemap != null) {
            this.palette.removeElements(writeIndex, oldSize);
            final int len = values.size();
            for (int i = 0; i < len; i++) {
                final int oldIndex = values.get(i);
                if (oldIndex >= firstCollision) {
                    values.set(i, indexRemap[oldIndex - firstCollision]);
                }
            }
        }
    }

    @Override
    public void addId(final int id) {
        if (inversePalette != null) {
            inversePalette.put(id, palette.size());
        }
        palette.add(id);
    }

    private static final ThreadLocal<boolean[]> MATCHING_INDEXES = ThreadLocal.withInitial(() -> new boolean[ChunkSection.SIZE]);

    @Override
    public void forEachMatchingCoordinate(final IntPredicate idPredicate, final IntConsumer coordinateConsumer) {
        final int size = size();
        if (size > ChunkSection.SIZE) { // Shouldn't ever happen normally, but is technically possible...
            for (int idx = 0, len = this.values.size(); idx < len; idx++) {
                if (idPredicate.test(idAt(idx))) {
                    coordinateConsumer.accept(idx);
                }
            }
            return;
        }

        // Instead of going through every single coordinate value (4096 for block sections), check the palette ids first.
        // Reuse a thread-local array for quick checking against palette indexes.
        final boolean[] matching = MATCHING_INDEXES.get();
        boolean any = false;
        for (int i = 0; i < size; i++) {
            final boolean match = idPredicate.test(idByIndex(i));
            matching[i] = match;
            any |= match;
        }

        if (!any) {
            return;
        }

        for (int idx = 0, len = this.values.size(); idx < len; idx++) {
            if (matching[paletteIndexAt(idx)]) {
                coordinateConsumer.accept(idx);
            }
        }
    }

    @Override
    public void clear() {
        palette.clear();
        inversePalette = null;
    }

    /**
     * Returns a copy of this palette.
     *
     * @return copy of this palette
     */
    public DataPaletteImpl copy() {
        final DataPaletteImpl copy = new DataPaletteImpl(values.size(), palette.size());
        copy.palette.addElements(0, palette.elements(), 0, palette.size());
        copy.values = values.copyFor(copy);
        return copy;
    }

    interface ChunkData {
        int get(int idx);

        void set(int idx, int val);

        int size();

        /**
         * Packs all values into the given compact long array.
         */
        void packInto(long[] data, int bitsPerValue);

        /**
         * Returns a copy of this data, to be owned by the given palette.
         *
         * @param palette palette owning the copy
         * @return copy of this data
         */
        ChunkData copyFor(DataPaletteImpl palette);
    }

    private final class SingleChunkData implements ChunkData {

        private final int size;

        public SingleChunkData(int size) {
            this.size = size;
        }

        @Override
        public int get(int idx) {
            return 0;
        }

        @Override
        public void set(int idx, int val) {
            if (val != 0) {
                values = new ByteChunkData(size);
                values.set(idx, val);
            }
        }

        @Override
        public int size() {
            return size;
        }

        @Override
        public void packInto(final long[] data, final int bitsPerValue) {
            // All values are 0, nothing to write
        }

        @Override
        public ChunkData copyFor(final DataPaletteImpl palette) {
            return palette.new SingleChunkData(size);
        }
    }

    private final class ByteChunkData implements ChunkData {
        private final byte[] data;

        public ByteChunkData(int size) {
            this.data = new byte[size];
        }

        public ByteChunkData(byte[] data) {
            this.data = data;
        }

        @Override
        public int get(int idx) {
            return data[idx] & 0xFF;
        }

        @Override
        public void set(int idx, int val) {
            // Overflowed size of byte (over 256 different materials), go up to short
            if (val > 0xFF) {
                values = new ShortChunkData(data);
                values.set(idx, val);
                return;
            }
            data[idx] = (byte) val;
        }

        @Override
        public int size() {
            return data.length;
        }

        @Override
        public void packInto(final long[] out, final int bitsPerValue) {
            CompactArrayUtil.packWithPadding(data, out, bitsPerValue);
        }

        @Override
        public ChunkData copyFor(final DataPaletteImpl palette) {
            return palette.new ByteChunkData(data.clone());
        }
    }

    private static final class ShortChunkData implements ChunkData {
        private final short[] data;

        public ShortChunkData(byte[] data) {
            this.data = new short[data.length];
            for (int i = 0; i < data.length; i++) {
                this.data[i] = (short) (data[i] & 0xFF);
            }
        }

        private ShortChunkData(short[] data) {
            this.data = data;
        }

        @Override
        public int get(int idx) {
            return data[idx];
        }

        @Override
        public void set(int idx, int val) {
            data[idx] = (short) val;
        }

        @Override
        public int size() {
            return data.length;
        }

        @Override
        public void packInto(final long[] out, final int bitsPerValue) {
            CompactArrayUtil.packWithPadding(data, out, bitsPerValue);
        }

        @Override
        public ChunkData copyFor(final DataPaletteImpl palette) {
            return new ShortChunkData(data.clone());
        }
    }

    /**
     * Raw chunk data as read from the buffer.
     */
    private final class PackedChunkData implements ChunkData {
        private final long[] data;
        private final int bitsPerValue;
        private final int valuesPerLong;
        private final long maxEntryValue;
        private final int size;

        private PackedChunkData(final long[] data, final int bitsPerValue, final int valuesPerLong, final int size) {
            this.data = data;
            this.bitsPerValue = bitsPerValue;
            this.valuesPerLong = valuesPerLong;
            this.size = size;
            this.maxEntryValue = (1L << bitsPerValue) - 1;
        }

        @Override
        public int get(final int idx) {
            // Called so rarely that the cheap storage outweighs the more complex getter
            final int cellIndex = idx / valuesPerLong;
            final int bitIndex = (idx - cellIndex * valuesPerLong) * bitsPerValue;
            return (int) (data[cellIndex] >>> bitIndex & maxEntryValue);
        }

        @Override
        public void set(final int idx, final int val) {
            // First write access, actually read out for fast value access
            final ChunkData byteChunkData = extractData();
            values = byteChunkData;
            byteChunkData.set(idx, val);
        }

        private ChunkData extractData() {
            final byte[] unpackedData = new byte[size];
            CompactArrayUtil.unpackWithPadding(this.data, unpackedData, bitsPerValue);
            return new ByteChunkData(unpackedData);
        }

        @Override
        public int size() {
            return size;
        }

        @Override
        public void packInto(final long[] out, final int newBitsPerValue) {
            // Always called with bitsPerValue != newBitsPerValue, which should only really happen if the server sends an unncessarily high bit width,
            // or if the number of ids shrunk in replaceIds. Rare enough to not need its own special method
            extractData().packInto(out, newBitsPerValue);
        }

        @Override
        public ChunkData copyFor(final DataPaletteImpl palette) {
            // The long array is never modified, only replaced by another ChunkData on write, so it can be shared
            return palette.new PackedChunkData(data, bitsPerValue, valuesPerLong, size);
        }
    }
}
