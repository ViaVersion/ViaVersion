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
package com.viaversion.viaversion.common.connection;

import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.common.PlatformTestBase;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class UserConnectionWriteToBufferTest extends PlatformTestBase {

    @Test
    void writeToBufferHandlesZeroSmallBoundaryAndLargeRemainingBytes() throws Exception {
        final UserConnectionImpl connection = new UserConnectionImpl(null, false);
        final Method writeToBuffer = UserConnectionImpl.class.getDeclaredMethod(
            "writeToBuffer", PacketWrapperImpl.class, ByteBuf.class, int.class, int.class);
        writeToBuffer.setAccessible(true);

        for (final int tailLen : new int[]{0, 17, 4096, 5000}) {
            final ByteBuf buf = Unpooled.buffer();
            try {
                Types.VAR_INT.writePrimitive(buf, 0x05);
                Types.VAR_INT.writePrimitive(buf, 111);
                final byte[] expectedTail = new byte[tailLen];
                for (int i = 0; i < tailLen; i++) {
                    expectedTail[i] = (byte) (i * 31 + 7);
                }
                buf.writeBytes(expectedTail);

                final int readId = Types.VAR_INT.readPrimitive(buf);
                final int valuesIdx = buf.readerIndex();
                final PacketWrapperImpl wrapper = new PacketWrapperImpl(0x200, buf, connection);
                assertEquals(111, wrapper.read(Types.VAR_INT));
                wrapper.write(Types.VAR_INT, 222);
                writeToBuffer.invoke(connection, wrapper, buf, readId, valuesIdx);

                assertEquals(0x200, Types.VAR_INT.readPrimitive(buf));
                assertEquals(222, Types.VAR_INT.readPrimitive(buf));
                final byte[] actualTail = new byte[tailLen];
                buf.readBytes(actualTail);
                assertArrayEquals(expectedTail, actualTail, "tailLen=" + tailLen);
                assertFalse(buf.isReadable());
            } finally {
                buf.release();
            }
        }
    }
}
