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
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.VarIntType;
import com.viaversion.viaversion.common.PlatformTestBase;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PacketWrapperTest extends PlatformTestBase {

    @Test
    void resetReaderPrependAndRewindPreserveOrder() {
        final UserConnectionImpl connection = new UserConnectionImpl(null, false);
        final PacketWrapperImpl wrapper = new PacketWrapperImpl(0x12, null, connection);

        for (int i = 0; i < 24; i++) {
            wrapper.write(Types.VAR_INT, i);
        }
        assertEquals(10, wrapper.get(Types.VAR_INT, 10));
        wrapper.set(Types.VAR_INT, 10, 999);
        assertEquals(999, wrapper.get(Types.VAR_INT, 10));
        assertTrue(wrapper.is(Types.VAR_INT, 23));
        assertFalse(wrapper.is(Types.VAR_INT, 24));

        // O(1) swap when read queue is empty
        wrapper.resetReader();
        assertTrue(wrapper.isReadable(Types.VAR_INT, 23));
        assertEquals(0, wrapper.read(Types.VAR_INT));
        assertEquals(1, wrapper.read(Types.VAR_INT));

        // Prepend with shift (readHead < count)
        wrapper.write(Types.VAR_INT, 100);
        wrapper.write(Types.VAR_INT, 101);
        wrapper.write(Types.VAR_INT, 102);
        wrapper.resetReader();
        assertEquals(100, wrapper.read(Types.VAR_INT));
        assertEquals(101, wrapper.read(Types.VAR_INT));
        assertEquals(102, wrapper.read(Types.VAR_INT));
        assertEquals(2, wrapper.read(Types.VAR_INT));

        // Prepend in-place (readHead >= count)
        wrapper.write(Types.VAR_INT, 200);
        wrapper.write(Types.VAR_INT, 201);
        wrapper.resetReader();
        assertEquals(200, wrapper.read(Types.VAR_INT));
        assertEquals(201, wrapper.read(Types.VAR_INT));

        // Prepend with array growth
        for (int i = 300; i < 320; i++) {
            wrapper.write(Types.VAR_INT, i);
        }
        wrapper.resetReader();
        for (int i = 300; i < 320; i++) {
            assertEquals(i, wrapper.read(Types.VAR_INT));
        }

        // Passthrough + rewind
        assertEquals(3, wrapper.passthrough(Types.VAR_INT));
        assertEquals(4, wrapper.passthrough(Types.VAR_INT));
        wrapper.rewindReader(1);
        assertEquals(4, wrapper.read(Types.VAR_INT));
        assertEquals(5, wrapper.read(Types.VAR_INT));

        final ByteBuf out = Unpooled.buffer();
        try {
            wrapper.writeProcessedValues(out);
            assertEquals(0x12, Types.VAR_INT.readPrimitive(out));
            assertEquals(3, Types.VAR_INT.readPrimitive(out));
            for (int i = 6; i < 24; i++) {
                assertEquals(i == 10 ? 999 : i, Types.VAR_INT.readPrimitive(out));
            }
            assertFalse(out.isReadable());
        } finally {
            out.release();
        }

        // Zero-alloc drain when writeSize == 0 (both readHead == 0 and readHead > 0)
        wrapper.clearPacket();
        wrapper.write(Types.INT, 10);
        wrapper.write(Types.INT, 20);
        wrapper.write(Types.INT, 30);
        wrapper.resetReader();
        assertEquals(10, wrapper.read(Types.INT));
        final ByteBuf out2 = Unpooled.buffer();
        try {
            wrapper.writeProcessedValues(out2);
            assertEquals(0x12, Types.VAR_INT.readPrimitive(out2));
            assertEquals(20, out2.readInt());
            assertEquals(30, out2.readInt());
            assertFalse(out2.isReadable());
            assertEquals(20, wrapper.get(Types.INT, 0));
            assertEquals(30, wrapper.get(Types.INT, 1));
        } finally {
            out2.release();
        }
    }

    @Test
    void passthroughPreservesOriginalTypeAndConsumeReadsOnly() {
        final UserConnectionImpl connection = new UserConnectionImpl(null, false);
        final PacketWrapperImpl wrapper = new PacketWrapperImpl(0, null, connection);
        final VarIntType altVarInt = new VarIntType();

        wrapper.write(Types.VAR_INT, 300);
        wrapper.resetReader();
        assertEquals(300, wrapper.passthrough(altVarInt));
        assertTrue(wrapper.is(Types.VAR_INT, 0));
        assertFalse(wrapper.is(altVarInt, 0));

        wrapper.clearPacket();
        wrapper.write(Types.INT, 7);
        wrapper.write(Types.INT, 8);
        wrapper.resetReader();
        wrapper.consumeReadsOnly(() -> {
            assertEquals(7, wrapper.passthrough(Types.INT));
            wrapper.write(Types.INT, 999);
            wrapper.rewindReader(1);
        });
        assertEquals(8, wrapper.read(Types.INT));
        assertTrue(wrapper.areStoredPacketValuesEmpty());
    }

    @Test
    void passthroughAllCopiesStoredValuesAndRemainingBytes() {
        final UserConnectionImpl connection = new UserConnectionImpl(null, false);
        final PacketWrapperImpl empty = new PacketWrapperImpl(5, null, connection);
        empty.passthroughAll();
        assertTrue(empty.areStoredPacketValuesEmpty());

        final ByteBuf in = Unpooled.buffer();
        try {
            Types.INT.writePrimitive(in, 42);
            in.writeBytes(new byte[]{1, 2, 3, 4});
            final PacketWrapperImpl wrapper = new PacketWrapperImpl(5, in, connection);
            wrapper.write(Types.SHORT, (short) 9);
            wrapper.resetReader();
            wrapper.passthroughAll();

            final ByteBuf out = Unpooled.buffer();
            try {
                wrapper.writeToBuffer(out);
                assertEquals(5, Types.VAR_INT.readPrimitive(out));
                assertEquals((short) 9, out.readShort());
                assertEquals(42, out.readInt());
                final byte[] tail = new byte[4];
                out.readBytes(tail);
                assertArrayEquals(new byte[]{1, 2, 3, 4}, tail);
                assertFalse(out.isReadable());
            } finally {
                out.release();
            }
        } finally {
            in.release();
        }
    }

    @Test
    void informativeExceptionSnapshotSurvivesClearPacket() {
        final UserConnectionImpl connection = new UserConnectionImpl(null, false);
        final boolean prevDebug = Via.getManager().debugHandler().enabled();
        Via.getManager().debugHandler().setEnabled(true);
        try {
            final PacketWrapperImpl wrapper = new PacketWrapperImpl(7, null, connection);
            wrapper.write(Types.VAR_INT, 12345);
            wrapper.resetReader();
            InformativeException caught = null;
            try {
                wrapper.write(Types.VAR_INT, 777);
                wrapper.read(Types.STRING);
            } catch (final InformativeException ex) {
                caught = ex;
            }
            wrapper.clearPacket();
            assertNotNull(caught);
            assertTrue(caught.getMessage().contains("777"), caught.getMessage());
        } finally {
            Via.getManager().debugHandler().setEnabled(prevDebug);
        }
    }
}
