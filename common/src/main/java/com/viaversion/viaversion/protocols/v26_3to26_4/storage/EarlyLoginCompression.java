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
package com.viaversion.viaversion.protocols.v26_3to26_4.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import org.checkerframework.checker.nullness.qual.Nullable;

/**
 * Compresses outgoing and decompresses incoming login packets in Via's own codec handlers, for clients that enable
 * compression right after the login compression packet while the server only does so after the login has been acknowledged.
 * <p>
 * Only active while the connection is in the login state, the server's own compression takes over afterwards.
 */
public final class EarlyLoginCompression implements StorableObject {

    private static final int MAX_DECOMPRESSED_SIZE = 8 * 1024 * 1024;
    private final byte[] buffer = new byte[8192];
    private final Deflater deflater = new Deflater();
    private final Inflater inflater = new Inflater();
    private final int threshold;

    public EarlyLoginCompression(final int threshold) {
        this.threshold = threshold;
    }

    /**
     * Returns the early login compression of the connection if it is currently active.
     *
     * @param connection user connection
     * @param state      current state of the direction being handled
     * @return early login compression if active, else null
     */
    public static @Nullable EarlyLoginCompression active(final UserConnection connection, final State state) {
        return state == State.LOGIN ? connection.get(EarlyLoginCompression.class) : null;
    }

    /**
     * Compresses the given packet in place.
     *
     * @param buf packet buffer, including the packet id
     */
    public void compress(final ByteBuf buf) {
        final int length = buf.readableBytes();
        final byte[] data = new byte[length];
        buf.readBytes(data);
        buf.clear();
        if (length < threshold) {
            Types.VAR_INT.writePrimitive(buf, 0);
            buf.writeBytes(data);
            return;
        }

        Types.VAR_INT.writePrimitive(buf, length);
        deflater.setInput(data);
        deflater.finish();
        while (!deflater.finished()) {
            final int written = deflater.deflate(buffer);
            buf.writeBytes(buffer, 0, written);
        }
        deflater.reset();
    }

    /**
     * Decompresses the given packet in place.
     *
     * @param buf compressed packet buffer
     */
    public void decompress(final ByteBuf buf) {
        final int length = Types.VAR_INT.readPrimitive(buf);
        if (length == 0) {
            buf.discardReadBytes();
            return;
        }
        if (length < threshold) {
            throw new DecoderException("Badly compressed packet - size of " + length + " is below threshold of " + threshold);
        }
        if (length > MAX_DECOMPRESSED_SIZE) {
            throw new DecoderException("Badly compressed packet - size of " + length + " is larger than protocol maximum of " + MAX_DECOMPRESSED_SIZE);
        }

        final byte[] compressed = new byte[buf.readableBytes()];
        buf.readBytes(compressed);
        final byte[] data = new byte[length];
        inflater.setInput(compressed);
        try {
            final int inflated = inflater.inflate(data);
            if (inflated != length || !inflater.finished()) {
                throw new DecoderException("Badly compressed packet - actual length of uncompressed payload " + inflated + " does not match declared size " + length);
            }
        } catch (final DataFormatException e) {
            throw new DecoderException("Badly compressed packet", e);
        } finally {
            inflater.reset();
        }

        buf.clear();
        buf.writeBytes(data);
    }

    @Override
    public void onRemove() {
        deflater.end();
        inflater.end();
    }
}
