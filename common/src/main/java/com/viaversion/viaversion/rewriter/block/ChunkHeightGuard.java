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
package com.viaversion.viaversion.rewriter.block;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.entity.EntityTracker;
import com.viaversion.viaversion.api.minecraft.ChunkPosition;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.chunk.ChunkSectionCountMismatchException;
import com.viaversion.viaversion.exception.InformativeException;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import org.checkerframework.checker.nullness.qual.Nullable;

/**
 * Per connection record of level chunks dropped because their section data does not match the height of the dimension
 * the client is in, for example a chunk of the previous dimension sent by the server right after a respawn.
 * <p>
 * Without this, such a chunk fails in the section reader ({@code readerIndex(N) + length(2) exceeds writerIndex(N)})
 * and the player is disconnected. A vanilla client never decodes that chunk either, since it lies outside its new view
 * range, so dropping it matches vanilla. Light updates of a dropped chunk are dropped as well, until a valid chunk
 * arrives at that position or the dimension changes.
 * <p>
 * The first drop is logged once per connection, at FINE, or at INFO when debug mode is enabled.
 */
public final class ChunkHeightGuard implements StorableObject {

    private static final int MAX_TRACKED = 4096;
    private final LongSet droppedChunks = new LongOpenHashSet();
    private @Nullable Protocol<?, ?, ?, ?> protocol;
    private int droppedChunkPackets;
    private int droppedBiomeEntries;
    private int droppedLightPackets;
    private boolean logged;

    /**
     * Cancels a level chunk packet whose section data does not match the current dimension height.
     *
     * @param wrapper  level chunk packet
     * @param protocol protocol handling it
     * @param tracker  entity tracker of that protocol (current world)
     * @param mismatch the mismatch thrown by the chunk type
     */
    public static void dropChunk(final PacketWrapper wrapper, final Protocol<?, ?, ?, ?> protocol, final EntityTracker tracker,
                                 final ChunkSectionCountMismatchException mismatch) {
        wrapper.cancel();
        final ChunkHeightGuard guard = guard(wrapper.user());
        guard.droppedChunkPackets++;
        if (mismatch.positioned()) {
            guard.track(mismatch.chunkX(), mismatch.chunkZ());
        }
        guard.logOnce(protocol, tracker, "level chunk", mismatch);
    }

    /**
     * Records a dropped chunks_biomes entry (the handler leaves the entry out of the packet).
     *
     * @param connection user connection
     * @param protocol   protocol handling it
     * @param tracker    entity tracker of that protocol (current world)
     * @param mismatch   the mismatch, positioned at the entry's chunk
     */
    public static void dropBiomes(final UserConnection connection, final Protocol<?, ?, ?, ?> protocol, final EntityTracker tracker,
                                  final ChunkSectionCountMismatchException mismatch) {
        final ChunkHeightGuard guard = guard(connection);
        guard.droppedBiomeEntries++;
        guard.logOnce(protocol, tracker, "chunks_biomes entry", mismatch);
    }

    /**
     * A valid level chunk arrived at this position: its light updates pass again.
     */
    public static void validChunk(final UserConnection connection, final int chunkX, final int chunkZ) {
        final ChunkHeightGuard guard = connection.get(ChunkHeightGuard.class);
        if (guard != null && !guard.droppedChunks.isEmpty()) {
            guard.droppedChunks.remove(ChunkPosition.chunkKey(chunkX, chunkZ));
        }
    }

    /**
     * Returns whether a light update for this chunk must be dropped (its level chunk was dropped), and counts it.
     */
    public static boolean dropLight(final UserConnection connection, final int chunkX, final int chunkZ) {
        final ChunkHeightGuard guard = connection.get(ChunkHeightGuard.class);
        if (guard == null || guard.droppedChunks.isEmpty() || !guard.droppedChunks.contains(ChunkPosition.chunkKey(chunkX, chunkZ))) {
            return false;
        }
        guard.droppedLightPackets++;
        return true;
    }

    /**
     * The client changed dimension (login/respawn): positions recorded in the previous dimension are forgotten.
     */
    public static void dimensionChanged(final UserConnection connection) {
        final ChunkHeightGuard guard = connection.get(ChunkHeightGuard.class);
        if (guard != null) {
            guard.droppedChunks.clear();
        }
    }

    /**
     * Rewrites a chunks_biomes packet entry by entry; an entry holding another dimension's height is left out (the
     * packet is cancelled when no entry is left).
     *
     * @param wrapper          chunks_biomes packet
     * @param protocol         protocol handling it
     * @param tracker          entity tracker of that protocol (current world)
     * @param biomesType       type of the incoming entries (current world height)
     * @param mappedBiomesType type of the outgoing entries (current world height)
     * @param converter        converts each section's biome palette
     */
    public static void handleChunksBiomes(final PacketWrapper wrapper, final Protocol<?, ?, ?, ?> protocol, final EntityTracker tracker,
                                          final Type<DataPalette[]> biomesType, final Type<DataPalette[]> mappedBiomesType,
                                          final UnaryOperator<DataPalette> converter) {
        handleChunksBiomes(wrapper, protocol, tracker, biomesType, mappedBiomesType, (position, palettes) -> {
            for (int j = 0; j < palettes.length; j++) {
                palettes[j] = converter.apply(palettes[j]);
            }
        });
    }

    /**
     * Same as above, the converter receives the chunk position and the entry's palettes and converts them in place.
     */
    public static void handleChunksBiomes(final PacketWrapper wrapper, final Protocol<?, ?, ?, ?> protocol, final EntityTracker tracker,
                                          final Type<DataPalette[]> biomesType, final Type<DataPalette[]> mappedBiomesType,
                                          final BiConsumer<ChunkPosition, DataPalette[]> converter) {
        final int size = wrapper.read(Types.VAR_INT);
        final List<ChunkPosition> positions = new ArrayList<>(Math.min(Math.max(size, 0), 64));
        final List<DataPalette[]> entries = new ArrayList<>(Math.min(Math.max(size, 0), 64));
        for (int i = 0; i < size; i++) {
            final ChunkPosition position = wrapper.read(Types.CHUNK_POSITION);
            final DataPalette[] palettes;
            try {
                palettes = wrapper.read(biomesType);
            } catch (final InformativeException e) {
                final ChunkSectionCountMismatchException mismatch = ChunkSectionCountMismatchException.find(e);
                if (mismatch == null) {
                    throw e;
                }
                dropBiomes(wrapper.user(), protocol, tracker, mismatch.at(position.chunkX(), position.chunkZ()));
                continue;
            }
            converter.accept(position, palettes);
            positions.add(position);
            entries.add(palettes);
        }

        if (entries.isEmpty()) {
            wrapper.cancel();
            return;
        }
        wrapper.write(Types.VAR_INT, entries.size());
        for (int i = 0; i < entries.size(); i++) {
            wrapper.write(Types.CHUNK_POSITION, positions.get(i));
            wrapper.write(mappedBiomesType, entries.get(i));
        }
    }

    /**
     * Light update handler: reads the chunk position and cancels the packet when that chunk was dropped.
     *
     * @param wrapper light update packet, positioned at the chunk x
     */
    public static void handleLightUpdate(final PacketWrapper wrapper) {
        final int chunkX = wrapper.passthrough(Types.VAR_INT);
        final int chunkZ = wrapper.passthrough(Types.VAR_INT);
        if (dropLight(wrapper.user(), chunkX, chunkZ)) {
            wrapper.cancel();
        }
    }

    public int droppedChunkPackets() {
        return droppedChunkPackets;
    }

    public int droppedBiomeEntries() {
        return droppedBiomeEntries;
    }

    public int droppedLightPackets() {
        return droppedLightPackets;
    }

    private static ChunkHeightGuard guard(final UserConnection connection) {
        ChunkHeightGuard guard = connection.get(ChunkHeightGuard.class);
        if (guard == null) {
            guard = new ChunkHeightGuard();
            connection.put(guard);
        }
        return guard;
    }

    private void track(final int chunkX, final int chunkZ) {
        if (droppedChunks.size() >= MAX_TRACKED) {
            droppedChunks.clear();
        }
        droppedChunks.add(ChunkPosition.chunkKey(chunkX, chunkZ));
    }

    private void logOnce(final Protocol<?, ?, ?, ?> protocol, final EntityTracker tracker, final String what,
                         final ChunkSectionCountMismatchException mismatch) {
        this.protocol = protocol;
        if (logged) {
            return;
        }
        logged = true;
        final String position = mismatch.positioned() ? " at chunk " + mismatch.chunkX() + "," + mismatch.chunkZ() : "";
        protocol.getLogger().log(level(), "Dropped a " + what + position + " holding " + mismatch.actualSections()
            + " sections while the client is in " + tracker.currentWorld() + " (" + mismatch.expectedSections()
            + " sections): a chunk of another dimension sent after a respawn; a vanilla client ignores it too."
            + " Logged once per connection.");
    }

    private static Level level() {
        return Via.getManager().debugHandler().enabled() ? Level.INFO : Level.FINE;
    }

    @Override
    public void onRemove() {
        final Protocol<?, ?, ?, ?> protocol = this.protocol;
        if (protocol != null && droppedChunkPackets + droppedBiomeEntries > 1) {
            protocol.getLogger().log(level(), "Chunk height guard summary for this connection: " + droppedChunkPackets
                + " level chunk(s), " + droppedBiomeEntries + " chunks_biomes entr(y/ies), " + droppedLightPackets
                + " light update(s) dropped.");
        }
    }
}
