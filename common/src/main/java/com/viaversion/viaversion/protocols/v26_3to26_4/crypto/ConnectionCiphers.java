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
package com.viaversion.viaversion.protocols.v26_3to26_4.crypto;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.handler.codec.MessageToByteEncoder;
import io.netty.handler.codec.MessageToMessageDecoder;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.ShortBufferException;

public final class ConnectionCiphers {

    public static final String DECRYPT_HANDLER = "decrypt";
    public static final String ENCRYPT_HANDLER = "encrypt";
    private static final String SPLITTER_HANDLER = "splitter";
    private static final String PREPENDER_HANDLER = "prepender";
    private static final String VIA_DECRYPT_HANDLER = "via-decrypt";
    private static final String VIA_ENCRYPT_HANDLER = "via-encrypt";

    /**
     * Adds our own cipher handlers for clients that enable encryption before the server does.
     * Once the server has enabled its encryption, {@link #removeServerCiphers(ChannelPipeline)} has to be called.
     *
     * @param pipeline      channel pipeline
     * @param decryptCipher cipher for data received from the client
     * @param encryptCipher cipher for data sent to the client
     */
    public static void add(final ChannelPipeline pipeline, final Cipher decryptCipher, final Cipher encryptCipher) {
        pipeline.addBefore(SPLITTER_HANDLER, VIA_DECRYPT_HANDLER, new Decoder(decryptCipher));
        pipeline.addBefore(PREPENDER_HANDLER, VIA_ENCRYPT_HANDLER, new Encoder(encryptCipher));
    }

    /**
     * Removes the server's cipher handlers, keeping the ones added with {@link #add(ChannelPipeline, Cipher, Cipher)}.
     * Must be called on the event loop, right after the server enabled encryption.
     *
     * @param pipeline channel pipeline
     * @throws IllegalStateException if the server has not enabled encryption
     */
    public static void removeServerCiphers(final ChannelPipeline pipeline) {
        pipeline.remove(DECRYPT_HANDLER);
        pipeline.remove(ENCRYPT_HANDLER);
    }

    /**
     * Replaces the server's cipher handlers. Must be called on the event loop, right after the server enabled encryption.
     *
     * @param pipeline      channel pipeline
     * @param decryptCipher cipher for data received from the client
     * @param encryptCipher cipher for data sent to the client
     * @throws IllegalStateException if the server has not enabled encryption
     */
    public static void replace(final ChannelPipeline pipeline, final Cipher decryptCipher, final Cipher encryptCipher) {
        pipeline.replace(DECRYPT_HANDLER, DECRYPT_HANDLER, new Decoder(decryptCipher));
        pipeline.replace(ENCRYPT_HANDLER, ENCRYPT_HANDLER, new Encoder(encryptCipher));
    }

    private static final class Decoder extends MessageToMessageDecoder<ByteBuf> {
        private final Cipher cipher;

        private Decoder(final Cipher cipher) {
            this.cipher = cipher;
        }

        @Override
        protected void decode(final ChannelHandlerContext ctx, final ByteBuf in, final List<Object> out) throws ShortBufferException {
            final int length = in.readableBytes();
            final byte[] input = new byte[length];
            in.readBytes(input);

            final ByteBuf output = ctx.alloc().heapBuffer(cipher.getOutputSize(length));
            try {
                output.writerIndex(cipher.update(input, 0, length, output.array(), output.arrayOffset()));
                out.add(output);
            } catch (final Throwable t) {
                output.release();
                throw t;
            }
        }
    }

    private static final class Encoder extends MessageToByteEncoder<ByteBuf> {
        private final Cipher cipher;

        private Encoder(final Cipher cipher) {
            this.cipher = cipher;
        }

        @Override
        protected void encode(final ChannelHandlerContext ctx, final ByteBuf in, final ByteBuf out) throws ShortBufferException {
            final int length = in.readableBytes();
            final byte[] input = new byte[length];
            in.readBytes(input);

            final int outputSize = cipher.getOutputSize(length);
            out.ensureWritable(outputSize);
            final byte[] output = new byte[outputSize];
            final int written = cipher.update(input, 0, length, output, 0);
            out.writeBytes(output, 0, written);
        }
    }
}
