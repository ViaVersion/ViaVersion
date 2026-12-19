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
package com.viaversion.viaversion.protocols.v1_12_2to1_13.blockconnections;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.NumberTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.IdRanges;
import com.viaversion.viaversion.api.data.MappingDataLoader;
import com.viaversion.viaversion.api.minecraft.BlockChangeRecord1_8;
import com.viaversion.viaversion.api.minecraft.BlockFace;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.chunks.Chunk;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.Protocol1_12_2To1_13;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.blockconnections.providers.BlockConnectionProvider;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.blockconnections.providers.PacketBlockConnectionProvider;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.blockconnections.providers.UserBlockData;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.data.BlockStates1_13;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.packet.ClientboundPackets1_13;
import com.viaversion.viaversion.util.Key;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntMaps;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import org.checkerframework.checker.nullness.qual.Nullable;

public final class ConnectionData {
    public static BlockConnectionProvider blockConnectionProvider;
    static final Object2IntMap<String> KEY_TO_ID = new Object2IntOpenHashMap<>(8582);
    private static final BlockFace[] FACES = BlockFace.values();
    private static final BlockChangeRecord1_8[] EMPTY_RECORDS = new BlockChangeRecord1_8[0];
    // Indexed by block state id for fast lookups in hot paths
    private static ConnectionHandler[] connectionHandlers = new ConnectionHandler[0];
    private static int[] connectionProfiles;
    private static boolean[] occludingStates;
    private static Map<String, List<ConnectorInitAction>> initActions;

    static {
        KEY_TO_ID.defaultReturnValue(-1);
    }

    public static void update(UserConnection user, BlockPosition position) {
        UserBlockData blockData = blockConnectionProvider.forUser(user);
        Boolean inSync = null;

        for (BlockFace face : FACES) {
            BlockPosition pos = position.getRelative(face);
            int blockState = blockData.getBlockData(pos.x(), pos.y(), pos.z());
            ConnectionHandler handler = getConnectionHandler(blockState);
            if (handler == null) {
                continue;
            }

            int newBlockState = handler.connect(user, blockData, pos, blockState);
            if (newBlockState == blockState) {
                if (inSync == null) {
                    inSync = blockConnectionProvider.storesBlocks(user, position);
                }
                // Blocks-states are the same, and known to be stored and not de-synced, skip update
                if (inSync) {
                    continue;
                }
            }

            updateBlockStorage(user, pos.x(), pos.y(), pos.z(), newBlockState);

            PacketWrapper blockUpdatePacket = PacketWrapper.create(ClientboundPackets1_13.BLOCK_UPDATE, null, user);
            blockUpdatePacket.write(Types.BLOCK_POSITION1_8, pos);
            blockUpdatePacket.write(Types.VAR_INT, newBlockState);
            blockUpdatePacket.send(Protocol1_12_2To1_13.class);
        }
    }

    public static void updateBlockStorage(UserConnection userConnection, int x, int y, int z, int blockState) {
        if (!needStoreBlocks()) return;
        if (isWelcome(blockState)) {
            blockConnectionProvider.storeBlock(userConnection, x, y, z, blockState);
        } else {
            blockConnectionProvider.removeBlock(userConnection, x, y, z);
        }
    }

    public static void clearBlockStorage(UserConnection connection) {
        if (!needStoreBlocks()) return;
        blockConnectionProvider.clearStorage(connection);
    }

    public static void markModified(UserConnection connection, BlockPosition pos) {
        if (!needStoreBlocks()) return;
        blockConnectionProvider.modifiedBlock(connection, pos);
    }

    public static boolean needStoreBlocks() {
        return blockConnectionProvider.storesBlocks(null, null);
    }

    public static void connectBlocks(UserConnection user, Chunk chunk) {
        int xOff = chunk.getX() << 4;
        int zOff = chunk.getZ() << 4;
        // Read blocks within the chunk from its own palettes, only hitting the block storage for neighboring chunks
        UserBlockData blockData = new ChunkUserBlockData(chunk, blockConnectionProvider.forUser(user));

        for (int s = 0; s < chunk.getSections().length; s++) {
            ChunkSection section = chunk.getSections()[s];
            if (section == null) {
                continue;
            }

            DataPalette blocks = section.palette(PaletteType.BLOCKS);
            int yOff = s << 4;

            blocks.forEachMatchingCoordinate(ConnectionData::connects, idx -> {
                int id = blocks.idAt(idx);
                BlockPosition position = new BlockPosition(xOff + ChunkSection.xFromIndex(idx), yOff + ChunkSection.yFromIndex(idx), zOff + ChunkSection.zFromIndex(idx));
                int connectedId = connectionHandlers[id].connect(user, blockData, position, id);
                if (connectedId != id) {
                    blocks.setIdAt(idx, connectedId); // A bit scary, but safe for the visited positions specifically
                }
            });
        }
    }

    /**
     * Stores the chunk's blocks, to be called after {@link #connectBlocks(UserConnection, Chunk)} and before neighbor updates.
     *
     * @param user  user connection
     * @param chunk chunk with its blocks already connected
     */
    public static void storeBlocks(UserConnection user, Chunk chunk) {
        if (!needStoreBlocks()) {
            return;
        }

        for (int s = 0; s < chunk.getSections().length; s++) {
            ChunkSection section = chunk.getSections()[s];
            if (section == null) {
                continue;
            }

            DataPalette blocks = section.palette(PaletteType.BLOCKS);
            boolean willSave = false;
            for (int p = 0; p < blocks.size(); p++) {
                if (isWelcome(blocks.idByIndex(p))) {
                    willSave = true;
                    break;
                }
            }

            if (willSave) {
                // Copy, since chunks will be edited by later protocols
                blockConnectionProvider.storeSection(user, chunk.getX(), s, chunk.getZ(), copy(blocks));
            } else if (!chunk.isFullChunk()) { // Chunk update
                // Remove any previously stored data
                blockConnectionProvider.unloadChunkSection(user, chunk.getX(), s, chunk.getZ());
            }
        }
    }

    private static DataPalette copy(DataPalette palette) {
        if (palette instanceof DataPaletteImpl impl) {
            return impl.copy();
        }

        DataPaletteImpl copy = new DataPaletteImpl(ChunkSection.SIZE, palette.size());
        for (int i = 0; i < palette.size(); i++) {
            copy.addId(palette.idByIndex(i));
        }
        for (int i = 0; i < ChunkSection.SIZE; i++) {
            copy.setPaletteIndexAt(i, palette.paletteIndexAt(i));
        }
        return copy;
    }

    public static void init(Protocol1_12_2To1_13 protocol) {
        final ProtocolVersion version = Via.getAPI().getServerVersion().lowestSupportedProtocolVersion();
        if (!Via.getConfig().isServersideBlockConnections() || (version.isKnown() && version.newerThan(ProtocolVersion.v1_12_2))) {
            return;
        }

        Via.getPlatform().getLogger().info("Loading block connection mappings ...");
        CompoundTag blockStatesData = MappingDataLoader.INSTANCE.loadNBT("blockstates-1.13.nbt");
        BlockStates1_13.forEach(blockStatesData, KEY_TO_ID::put);

        final int blockStates = KEY_TO_ID.size();
        connectionHandlers = new ConnectionHandler[blockStates];

        int[] profiles = new int[blockStates];
        boolean[] occluding = new boolean[blockStates];

        CompoundTag data = MappingDataLoader.INSTANCE.loadNBT("blockConnections.nbt");
        for (CompoundTag profileTag : data.getListTag("profiles", CompoundTag.class)) {
            int profile = 0;
            for (Entry<String, Tag> entry : profileTag.entrySet()) {
                String key = entry.getKey();
                if (key.equals("ids")) {
                    continue;
                }

                profile = BlockFaceConnections.addToProfile(profile, Integer.parseInt(key), ((NumberTag) entry.getValue()).asByte());
            }

            final int finalProfile = profile;
            IdRanges.forEachId(profileTag.getByteArrayTag("ids"), id -> profiles[id] = finalProfile);
        }

        IdRanges.forEachId(data.getByteArrayTag("occluding-states"), id -> occluding[id] = true);
        connectionProfiles = profiles;
        occludingStates = occluding;

        initActions = new HashMap<>();
        PumpkinConnectionHandler.init();
        BasicFenceConnectionHandler.init();
        NetherFenceConnectionHandler.init();
        WallConnectionHandler.init();
        MelonConnectionHandler.init();
        GlassConnectionHandler.init();
        ChestConnectionHandler.init();
        DoorConnectionHandler.init();
        RedstoneConnectionHandler.init();
        StairConnectionHandler.init();
        FlowerConnectionHandler.init();
        ChorusPlantConnectionHandler.init();
        TripwireConnectionHandler.init();
        SnowyGrassConnectionHandler.init();
        FireConnectionHandler.init();
        if (Via.getConfig().isVineClimbFix()) {
            VineConnectionHandler.init();
        }

        for (Object2IntMap.Entry<String> entry : Object2IntMaps.fastIterable(KEY_TO_ID)) {
            String key = entry.getKey();
            int bracketIndex = key.indexOf('[');
            String identifier = Key.namespaced(bracketIndex == -1 ? key : key.substring(0, bracketIndex));
            if (identifier.endsWith("_fence_gate")) {
                profiles[entry.getIntValue()] |= BlockFaceConnections.FENCE_GATE_FLAG;
            }
            List<ConnectorInitAction> actions = initActions.get(identifier);
            if (actions == null) {
                continue;
            }

            WrappedBlockData wrappedBlockData = WrappedBlockData.fromString(key, entry.getIntValue());
            for (ConnectorInitAction action : actions) {
                action.check(wrappedBlockData);
            }
        }
        initActions = null;

        if (Via.getConfig().getBlockConnectionMethod().equalsIgnoreCase("packet")) {
            blockConnectionProvider = new PacketBlockConnectionProvider(protocol);
            Via.getManager().getProviders().register(BlockConnectionProvider.class, blockConnectionProvider);
        }
    }

    static void registerInitAction(String key, ConnectorInitAction action) {
        initActions.computeIfAbsent(key, k -> new ArrayList<>(4)).add(action);
    }

    static void registerConnectionHandler(int blockState, ConnectionHandler handler) {
        connectionHandlers[blockState] = handler;
    }

    static int blockStateCount() {
        return connectionHandlers.length;
    }

    public static boolean isWelcome(int blockState) {
        int[] profiles = connectionProfiles;
        return (profiles != null && blockState >= 0 && blockState < profiles.length && profiles[blockState] != 0)
            || getConnectionHandler(blockState) != null;
    }

    public static boolean connects(int blockState) {
        return getConnectionHandler(blockState) != null;
    }

    static boolean connectsTo(int blockState, int blockConnectionTypeId, BlockFace face, boolean pre1_12AbstractFence) {
        int[] profiles = connectionProfiles;
        if (profiles == null || blockState < 0 || blockState >= profiles.length) {
            return false;
        }

        return BlockFaceConnections.connectsTo(profiles[blockState], blockConnectionTypeId, face, pre1_12AbstractFence);
    }

    static boolean occludes(int blockState) {
        boolean[] occluding = occludingStates;
        return occluding != null && blockState >= 0 && blockState < occluding.length && occluding[blockState];
    }

    public static int connect(UserConnection user, BlockPosition position, int blockState) {
        ConnectionHandler handler = getConnectionHandler(blockState);
        return handler != null ? handler.connect(user, blockConnectionProvider.forUser(user), position, blockState) : blockState;
    }

    public static @Nullable ConnectionHandler getConnectionHandler(int blockState) {
        ConnectionHandler[] handlers = connectionHandlers;
        return blockState >= 0 && blockState < handlers.length ? handlers[blockState] : null;
    }

    public static int getId(String key) {
        return KEY_TO_ID.getOrDefault(Key.stripMinecraftNamespace(key), -1);
    }

    @FunctionalInterface
    interface ConnectorInitAction {

        void check(WrappedBlockData blockData);
    }

    public static Object2IntMap<String> getKeyToId() {
        return KEY_TO_ID;
    }

    private static final class ChunkUserBlockData implements UserBlockData {
        private final UserBlockData storageData;
        private final DataPalette[] palettes;
        private final int chunkX;
        private final int chunkZ;

        private ChunkUserBlockData(Chunk chunk, UserBlockData storageData) {
            this.storageData = storageData;
            this.chunkX = chunk.getX();
            this.chunkZ = chunk.getZ();

            ChunkSection[] sections = chunk.getSections();
            this.palettes = new DataPalette[sections.length];
            for (int i = 0; i < sections.length; i++) {
                if (sections[i] != null) {
                    palettes[i] = sections[i].palette(PaletteType.BLOCKS);
                }
            }
        }

        @Override
        public int getBlockData(int x, int y, int z) {
            int sectionY = y >> 4;
            if ((x >> 4) == chunkX && (z >> 4) == chunkZ && sectionY >= 0 && sectionY < palettes.length) {
                DataPalette palette = palettes[sectionY];
                if (palette != null) {
                    return palette.idAt(ChunkSection.index(x & 0xF, y & 0xF, z & 0xF));
                }
            }
            return storageData.getBlockData(x, y, z);
        }
    }

    public static final class NeighbourUpdater {
        private final UserConnection user;
        private final UserBlockData userBlockData;

        public NeighbourUpdater(UserConnection user) {
            this.user = user;
            this.userBlockData = blockConnectionProvider.forUser(user);
        }

        public void updateChunkSectionNeighbours(int chunkX, int chunkZ, int chunkSectionY) {
            int chunkMinY = chunkSectionY << 4;
            List<BlockChangeRecord1_8> updates = new ArrayList<>();
            for (int chunkDeltaX = -1; chunkDeltaX <= 1; chunkDeltaX++) {
                for (int chunkDeltaZ = -1; chunkDeltaZ <= 1; chunkDeltaZ++) {
                    int distance = Math.abs(chunkDeltaX) + Math.abs(chunkDeltaZ);
                    if (distance == 0) continue;

                    // Only blocks with a connection handler are updated
                    if (!blockConnectionProvider.hasConnectableBlocks(user, chunkX + chunkDeltaX, chunkSectionY, chunkZ + chunkDeltaZ)) {
                        continue;
                    }

                    int chunkMinX = (chunkX + chunkDeltaX) << 4;
                    int chunkMinZ = (chunkZ + chunkDeltaZ) << 4;
                    if (distance == 2) { // Corner
                        for (int blockY = chunkMinY; blockY < chunkMinY + 16; blockY++) {
                            int blockPosX = chunkDeltaX == 1 ? 0 : 15;
                            int blockPosZ = chunkDeltaZ == 1 ? 0 : 15;
                            updateBlock(chunkMinX + blockPosX, blockY, chunkMinZ + blockPosZ, updates);
                        }
                    } else {
                        for (int blockY = chunkMinY; blockY < chunkMinY + 16; blockY++) {
                            int xStart, xEnd;
                            int zStart, zEnd;
                            if (chunkDeltaX == 1) {
                                xStart = 0;
                                xEnd = 2;
                                zStart = 0;
                                zEnd = 16;
                            } else if (chunkDeltaX == -1) {
                                xStart = 14;
                                xEnd = 16;
                                zStart = 0;
                                zEnd = 16;
                            } else if (chunkDeltaZ == 1) {
                                xStart = 0;
                                xEnd = 16;
                                zStart = 0;
                                zEnd = 2;
                            } else {
                                xStart = 0;
                                xEnd = 16;
                                zStart = 14;
                                zEnd = 16;
                            }
                            for (int blockX = xStart; blockX < xEnd; blockX++) {
                                for (int blockZ = zStart; blockZ < zEnd; blockZ++) {
                                    updateBlock(chunkMinX + blockX, blockY, chunkMinZ + blockZ, updates);
                                }
                            }
                        }
                    }

                    if (!updates.isEmpty()) {
                        PacketWrapper wrapper = PacketWrapper.create(ClientboundPackets1_13.CHUNK_BLOCKS_UPDATE, null, user);
                        wrapper.write(Types.INT, chunkX + chunkDeltaX);
                        wrapper.write(Types.INT, chunkZ + chunkDeltaZ);
                        wrapper.write(Types.BLOCK_CHANGE_ARRAY, updates.toArray(EMPTY_RECORDS));
                        wrapper.send(Protocol1_12_2To1_13.class);
                        updates.clear();
                    }
                }
            }
        }

        private void updateBlock(int x, int y, int z, List<BlockChangeRecord1_8> records) {
            int blockState = userBlockData.getBlockData(x, y, z);
            ConnectionHandler handler = getConnectionHandler(blockState);
            if (handler == null) {
                return;
            }

            int newBlockState = handler.connect(user, userBlockData, new BlockPosition(x, y, z), blockState);
            if (blockState != newBlockState || !blockConnectionProvider.storesBlocks(user, null)) {
                records.add(new BlockChangeRecord1_8(x & 0xF, y, z & 0xF, newBlockState));
                updateBlockStorage(user, x, y, z, newBlockState);
            }
        }
    }
}
