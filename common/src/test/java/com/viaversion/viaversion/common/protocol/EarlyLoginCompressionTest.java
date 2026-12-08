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

import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.storage.EarlyLoginCompression;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.Random;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class EarlyLoginCompressionTest {

    private static final int THRESHOLD = 256;

    @Test
    void testBelowThreshold() {
        final byte[] data = randomData(100);
        final ByteBuf buf = Unpooled.buffer().writeBytes(data);
        final EarlyLoginCompression compression = new EarlyLoginCompression(THRESHOLD);
        compression.compress(buf);
        Assertions.assertEquals(0, Types.VAR_INT.readPrimitive(buf.duplicate()), "Packets below the threshold are not compressed");

        compression.decompress(buf);
        Assertions.assertArrayEquals(data, readAll(buf));
    }

    @Test
    void testAboveThreshold() {
        final byte[] data = new byte[10000]; // Compressible
        data[5000] = 1;
        final ByteBuf buf = Unpooled.buffer().writeBytes(data);
        final EarlyLoginCompression compression = new EarlyLoginCompression(THRESHOLD);
        compression.compress(buf);
        Assertions.assertEquals(data.length, Types.VAR_INT.readPrimitive(buf.duplicate()), "Packets above the threshold contain their uncompressed size");
        Assertions.assertTrue(buf.readableBytes() < data.length);

        compression.decompress(buf);
        Assertions.assertArrayEquals(data, readAll(buf));

        // The deflater and inflater are reused
        final byte[] otherData = randomData(1000);
        final ByteBuf otherBuf = Unpooled.buffer().writeBytes(otherData);
        compression.compress(otherBuf);
        compression.decompress(otherBuf);
        Assertions.assertArrayEquals(otherData, readAll(otherBuf));
    }

    private static byte[] randomData(final int length) {
        final byte[] data = new byte[length];
        new Random(length).nextBytes(data);
        return data;
    }

    private static byte[] readAll(final ByteBuf buf) {
        final byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        return bytes;
    }
}
