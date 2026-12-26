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

import io.netty.buffer.ByteBuf;
import org.checkerframework.checker.nullness.qual.Nullable;

/**
 * The section data of a level chunk (or of one chunks_biomes entry) holds a different number of sections than
 * the dimension the client is in. Seen when a server sends a chunk of the previous dimension right after a respawn
 * (the client then reads 16 sections with the overworld height of 24, or the reverse). A vanilla client never decodes
 * such a chunk because it is outside its new view range; the packet handlers drop it instead of disconnecting the player.
 * <p>
 * Thrown only when the mismatch is certain: the section data ends exactly on a section boundary before the expected
 * count, or bytes are left after the expected count and they decode as whole, non-zero sections. Stackless.
 */
public final class ChunkSectionCountMismatchException extends RuntimeException {

    private static final int MAX_EXTRA_SECTIONS = 4096;
    private final int expectedSections;
    private final int actualSections;
    private final boolean positioned;
    private final int chunkX;
    private final int chunkZ;

    public ChunkSectionCountMismatchException(final int expectedSections, final int actualSections) {
        this(expectedSections, actualSections, false, 0, 0);
    }

    private ChunkSectionCountMismatchException(final int expectedSections, final int actualSections, final boolean positioned, final int chunkX, final int chunkZ) {
        super("section data holds " + actualSections + " sections, the current dimension has " + expectedSections, null, false, false);
        this.expectedSections = expectedSections;
        this.actualSections = actualSections;
        this.positioned = positioned;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
    }

    /**
     * Returns the same mismatch with the chunk position attached.
     *
     * @param chunkX chunk x
     * @param chunkZ chunk z
     * @return mismatch carrying the chunk position
     */
    public ChunkSectionCountMismatchException at(final int chunkX, final int chunkZ) {
        return new ChunkSectionCountMismatchException(expectedSections, actualSections, true, chunkX, chunkZ);
    }

    public int expectedSections() {
        return expectedSections;
    }

    public int actualSections() {
        return actualSections;
    }

    /**
     * @return whether {@link #chunkX()} and {@link #chunkZ()} are known
     */
    public boolean positioned() {
        return positioned;
    }

    public int chunkX() {
        return chunkX;
    }

    public int chunkZ() {
        return chunkZ;
    }

    /**
     * Returns the mismatch in the cause chain of the given throwable, or null.
     *
     * @param throwable throwable, possibly wrapping a mismatch
     * @return the mismatch, or null
     */
    public static @Nullable ChunkSectionCountMismatchException find(@Nullable Throwable throwable) {
        for (int depth = 0; throwable != null && depth < 16; depth++) {
            if (throwable instanceof ChunkSectionCountMismatchException mismatch) {
                return mismatch;
            }
            throwable = throwable.getCause();
        }
        return null;
    }

    /**
     * Throws when the section data ran out exactly on a section boundary before section {@code index}.
     *
     * @param data     section data slice
     * @param index    index of the section about to be read
     * @param expected expected section count
     */
    static void checkBeforeSection(final ByteBuf data, final int index, final int expected) {
        if (!data.isReadable()) {
            throw new ChunkSectionCountMismatchException(expected, index);
        }
    }

    /**
     * Throws when bytes are left after the expected sections and they decode as whole sections that are not all zero
     * (zero padding is left alone, like before). Leftover bytes that do not decode as whole sections are ignored.
     *
     * @param data     section data slice, positioned after the expected sections
     * @param expected expected section count
     * @param reader   reads one section from the buffer
     */
    static void checkLeftover(final ByteBuf data, final int expected, final SectionReader reader) {
        if (!data.isReadable() || allZero(data)) {
            return;
        }

        final ByteBuf probe = data.duplicate();
        int extra = 0;
        try {
            while (probe.isReadable() && extra < MAX_EXTRA_SECTIONS) {
                reader.read(probe);
                extra++;
            }
        } catch (final RuntimeException e) {
            return; // not whole sections: trailing bytes, keep the old behaviour
        }
        if (!probe.isReadable() && extra > 0) {
            throw new ChunkSectionCountMismatchException(expected, expected + extra);
        }
    }

    private static boolean allZero(final ByteBuf data) {
        for (int i = data.readerIndex(); i < data.writerIndex(); i++) {
            if (data.getByte(i) != 0) {
                return false;
            }
        }
        return true;
    }

    @FunctionalInterface
    interface SectionReader {
        void read(ByteBuf buffer);
    }
}
