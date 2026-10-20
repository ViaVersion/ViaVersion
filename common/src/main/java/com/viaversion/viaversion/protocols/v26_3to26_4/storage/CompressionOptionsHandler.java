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

import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.base.ClientboundLoginPackets;
import com.viaversion.viaversion.protocols.base.ServerboundLoginPackets;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandler;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import java.util.HashSet;
import java.util.Set;

// Vanilla enables compression in the send promise, Paper and Velocity enable compression right after the write.
// Make sure whichever way it is done, it works.
public final class CompressionOptionsHandler extends ChannelDuplexHandler {

    public static final String NAME = "via-compression-options";
    private static final String ACKNOWLEDGEMENT_NAME = "via-compression-options-ack";
    private final Set<String> initialHandlers = new HashSet<>();
    private final byte compressionOption;
    private ChannelPromise compressionPromise;
    private boolean compressionEnabled;

    public CompressionOptionsHandler(final byte compressionOption) {
        this.compressionOption = compressionOption;
    }

    @Override
    public void handlerAdded(final ChannelHandlerContext ctx) {
        initialHandlers.addAll(ctx.pipeline().names());
    }

    @Override
    public void write(final ChannelHandlerContext ctx, final Object msg, final ChannelPromise promise) {
        if (!(msg instanceof final ByteBuf buf)) {
            ctx.write(msg, promise);
            return;
        }

        if (compressionPromise == null) {
            // The first packet is the threshold, have the client apply it right after
            compressionPromise = promise;
            ctx.write(buf);

            final ByteBuf applyOptions = ctx.alloc().buffer();
            Types.VAR_INT.writePrimitive(applyOptions, ClientboundLoginPackets.APPLY_OPTIONS.getId());
            applyOptions.writeByte(compressionOption);
            ctx.write(applyOptions);
            return;
        }

        checkCompressionEnabled(ctx.pipeline());
        if (compressionEnabled) {
            ctx.write(buf, promise);
            return;
        }

        final ByteBuf prefixed = ctx.alloc().buffer(buf.readableBytes() + 1);
        prefixed.writeByte(0); // Data length, 0 for uncompressed
        prefixed.writeBytes(buf);
        buf.release();
        ctx.write(prefixed, promise);
    }

    @Override
    public void userEventTriggered(final ChannelHandlerContext ctx, final Object evt) throws Exception {
        if (compressionPromise != null) {
            checkCompressionEnabled(ctx.pipeline());
        }
        super.userEventTriggered(ctx, evt);
    }

    private void checkCompressionEnabled(final ChannelPipeline pipeline) {
        if (compressionEnabled) {
            return;
        }

        for (final String name : pipeline.names()) {
            if (initialHandlers.contains(name)) {
                continue;
            }

            final ChannelHandler handler = pipeline.get(name);
            if (handler instanceof ChannelInboundHandler) {
                // The server added its decompressor (and compressor) without waiting for the client
                compressionEnabled = true;
                pipeline.addBefore(name, ACKNOWLEDGEMENT_NAME, new AcknowledgementHandler());
                return;
            }
        }
    }

    /**
     * Removes the handler and lets the server enable compression if it hasn't yet.
     *
     * @param pipeline channel pipeline
     */
    public void release(final ChannelPipeline pipeline) {
        if (pipeline.context(this) != null) {
            pipeline.remove(this);
        }
        if (compressionPromise != null) {
            compressionPromise.trySuccess();
        }
    }

    private final class AcknowledgementHandler extends ChannelInboundHandlerAdapter {

        @Override
        public void channelRead(final ChannelHandlerContext ctx, final Object msg) {
            final ChannelPipeline pipeline = ctx.pipeline();
            pipeline.remove(this);
            if (msg instanceof final ByteBuf buf && buf.readableBytes() == 1 && buf.getByte(buf.readerIndex()) == ServerboundLoginPackets.OPTIONS_APPLIED.getId()) {
                // Uncompressed acknowledgement, not reaching Via
                buf.release();
                release(pipeline);
                return;
            }
            ctx.fireChannelRead(msg);
        }
    }
}
