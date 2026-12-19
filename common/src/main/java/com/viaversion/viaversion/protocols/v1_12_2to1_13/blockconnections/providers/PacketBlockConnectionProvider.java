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
package com.viaversion.viaversion.protocols.v1_12_2to1_13.blockconnections.providers;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.Protocol1_12_2To1_13;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.storage.BlockConnectionStorage;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.storage.ProtocolStorables1_13;
import org.checkerframework.checker.nullness.qual.Nullable;

public class PacketBlockConnectionProvider extends BlockConnectionProvider {

    private final Protocol1_12_2To1_13 protocol;

    public PacketBlockConnectionProvider(final Protocol1_12_2To1_13 protocol) {
        this.protocol = protocol;
    }

    private BlockConnectionStorage storage(final UserConnection connection) {
        final ProtocolStorables1_13 storables = connection.storables(protocol);
        return storables.blockConnectionStorage();
    }

    @Override
    public void storeBlock(UserConnection connection, int x, int y, int z, int blockState) {
        storage(connection).store(x, y, z, blockState);
    }

    @Override
    public void storeSection(UserConnection connection, int chunkX, int chunkSectionY, int chunkZ, DataPalette blocks) {
        storage(connection).storeSection(chunkX, chunkSectionY, chunkZ, blocks);
    }

    @Override
    public boolean hasConnectableBlocks(UserConnection connection, int chunkX, int chunkSectionY, int chunkZ) {
        return storage(connection).hasConnectableBlocks(chunkX, chunkSectionY, chunkZ);
    }

    @Override
    public void removeBlock(UserConnection connection, int x, int y, int z) {
        storage(connection).remove(x, y, z);
    }

    @Override
    public int getBlockData(UserConnection connection, int x, int y, int z) {
        return storage(connection).get(x, y, z);
    }

    @Override
    public void clearStorage(UserConnection connection) {
        storage(connection).clear();
    }

    public void modifiedBlock(UserConnection connection, BlockPosition position) {
        storage(connection).markModified(position);
    }

    @Override
    public void unloadChunk(UserConnection connection, int x, int z) {
        storage(connection).unloadChunk(x, z);
    }

    @Override
    public void unloadChunkSection(UserConnection connection, int chunkX, int chunkY, int chunkZ) {
        storage(connection).unloadSection(chunkX, chunkY, chunkZ);
    }

    @Override
    public boolean storesBlocks(UserConnection connection, @Nullable BlockPosition pos) {
        if (pos == null || connection == null) return true;

        return !storage(connection).recentlyModified(pos);
    }

    @Override
    public UserBlockData forUser(UserConnection connection) {
        final BlockConnectionStorage storage = storage(connection);
        return (x, y, z) -> storage.get(x, y, z);
    }
}
