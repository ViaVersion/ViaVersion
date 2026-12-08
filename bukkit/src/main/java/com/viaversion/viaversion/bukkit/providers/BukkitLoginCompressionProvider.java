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
package com.viaversion.viaversion.bukkit.providers;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.platform.ViaInjector;
import com.viaversion.viaversion.bukkit.handlers.BukkitChannelInitializer;
import com.viaversion.viaversion.protocols.v26_3to26_4.provider.LoginCompressionProvider;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import org.checkerframework.checker.nullness.qual.Nullable;

/**
 * Removes the server's compression handlers once they are added during login and adds them back after the client
 * acknowledged the login, as 26.4 clients don't expect the login finished packet to be compressed.
 */
public final class BukkitLoginCompressionProvider extends LoginCompressionProvider {

    @Override
    public boolean delayCompression(final UserConnection connection) {
        if (connection.isClientSide()) {
            return false;
        }

        connection.put(new HeldCompression());
        return true;
    }

    @Override
    public void enableDelayedCompression(final UserConnection connection) {
        final HeldCompression heldCompression = connection.remove(HeldCompression.class);
        if (heldCompression == null || heldCompression.compressor == null) {
            return;
        }

        // Called while decoding the login acknowledgement, so the next packet in both directions is already compressed
        final ViaInjector injector = Via.getManager().getInjector();
        final ChannelPipeline pipeline = connection.getChannel().pipeline();
        pipeline.addBefore(injector.getDecoderName(), BukkitChannelInitializer.MINECRAFT_DECOMPRESSOR, heldCompression.decompressor);
        pipeline.addBefore(injector.getEncoderName(), BukkitChannelInitializer.MINECRAFT_COMPRESSOR, heldCompression.compressor);
    }

    /**
     * Removes the server's compression handlers if they have been added while compression is delayed.
     *
     * @param connection user connection
     * @param pipeline   channel pipeline
     */
    public static void holdCompression(final UserConnection connection, final ChannelPipeline pipeline) {
        final HeldCompression heldCompression = connection.get(HeldCompression.class);
        if (heldCompression == null || heldCompression.compressor != null || pipeline.get(BukkitChannelInitializer.MINECRAFT_COMPRESSOR) == null) {
            return;
        }

        heldCompression.compressor = pipeline.remove(BukkitChannelInitializer.MINECRAFT_COMPRESSOR);
        heldCompression.decompressor = pipeline.remove(BukkitChannelInitializer.MINECRAFT_DECOMPRESSOR);
    }

    private static final class HeldCompression implements StorableObject {
        private @Nullable ChannelHandler compressor;
        private @Nullable ChannelHandler decompressor;
    }
}
