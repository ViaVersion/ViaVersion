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
import com.viaversion.viaversion.bukkit.handlers.BukkitChannelInitializer;
import com.viaversion.viaversion.protocols.v26_3to26_4.provider.LoginCompressionProvider;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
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

        // Called while decoding the login acknowledgement, so the next packet in both directions is already compressed.
        // The removed handlers can't be added back: they aren't sharable, and Paper closes their native compressor once
        // they are removed. Let the server create fresh ones instead; its compression event then fixes Via's handler order.
        final ChannelPipeline pipeline = connection.getChannel().pipeline();
        final ChannelHandler packetHandler = pipeline.get(MINECRAFT_PACKET_HANDLER);
        if (packetHandler == null) {
            throw new IllegalStateException("Missing " + MINECRAFT_PACKET_HANDLER + " handler, can't enable compression");
        }
        try {
            final Method setupCompression = packetHandler.getClass().getMethod("setupCompression", int.class, boolean.class);
            setupCompression.invoke(packetHandler, heldCompression.threshold, heldCompression.validateDecompressed);
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to enable delayed compression", e);
        }
    }

    private static final String MINECRAFT_PACKET_HANDLER = "packet_handler";

    private static @Nullable Object fieldValue(final Object handler, final String name) {
        for (Class<?> type = handler.getClass(); type != null; type = type.getSuperclass()) {
            try {
                final Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(handler);
            } catch (final NoSuchFieldException ignored) {
            } catch (final ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return null;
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
        // Remember how the server set them up, the same values are used when compression is enabled again
        if (fieldValue(heldCompression.decompressor, "threshold") instanceof Integer threshold) {
            heldCompression.threshold = threshold;
        }
        if (fieldValue(heldCompression.decompressor, "validateDecompressed") instanceof Boolean validate) {
            heldCompression.validateDecompressed = validate;
        }
    }

    private static final class HeldCompression implements StorableObject {
        private @Nullable ChannelHandler compressor;
        private @Nullable ChannelHandler decompressor;
        private int threshold = 256;
        private boolean validateDecompressed = true;
    }
}
