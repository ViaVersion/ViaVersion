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
package com.viaversion.viaversion.protocols.v1_20to1_20_2.storage;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v1_19_3to1_19_4.packet.ServerboundPackets1_19_4;
import com.viaversion.viaversion.protocols.v1_20to1_20_2.Protocol1_20To1_20_2;
import com.viaversion.viaversion.protocols.v1_20to1_20_2.provider.ConfigurationCompletionProvider;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.checkerframework.checker.nullness.qual.Nullable;

public class ConfigurationState implements StorableObject {

    private static final int MAX_SERVERBOUND_QUEUED_PACKETS = Integer.getInteger("viaversion.maxQueuedServerboundConfigPackets", 1000);
    private static final int MAX_SERVERBOUND_QUEUED_BYTES = Integer.getInteger("viaversion.maxQueuedServerboundConfigPacketBytes", 1048576);
    private static final QueuedPacket[] EMPTY_PACKET_ARRAY = new QueuedPacket[0];
    private final List<QueuedPacket> packetQueue = new ArrayList<>();
    private BridgePhase bridgePhase = BridgePhase.NONE;
    private @Nullable Object pendingCompletion;
    private QueuedPacket joinGamePacket;
    private boolean queuedJoinGame;
    private CompoundTag lastDimensionRegistry;
    private ClientInformation clientInformation;
    private String brand;
    private boolean brandQueued;
    private int queuedServerboundBytes;
    private int queuedServerboundPackets;

    public BridgePhase bridgePhase() {
        return bridgePhase;
    }

    public void setBridgePhase(final BridgePhase bridgePhase) {
        this.bridgePhase = bridgePhase;
    }

    public @Nullable CompoundTag lastDimensionRegistry() {
        return lastDimensionRegistry;
    }

    /**
     * Sets the last dimension registry and returns whether it differs from the previously stored one.
     *
     * @param dimensionRegistry dimension registry to set
     * @return whether the dimension registry differs from the previously stored one
     */
    public boolean setLastDimensionRegistry(final CompoundTag dimensionRegistry) {
        final boolean equals = Objects.equals(this.lastDimensionRegistry, dimensionRegistry);
        this.lastDimensionRegistry = dimensionRegistry;
        return !equals;
    }

    public void setClientInformation(final ClientInformation clientInformation) {
        this.clientInformation = clientInformation;
    }

    /**
     * Stores the brand the client sent during the current configuration phase, which is queued separately.
     *
     * @param brand client brand
     */
    public void setQueuedBrand(final String brand) {
        this.brand = brand;
        this.brandQueued = true;
    }

    public void addClientboundPacketToQueue(final PacketWrapper wrapper) {
        packetQueue.add(toQueuedPacket(wrapper, true, false));
    }

    public void addServerboundPacketToQueue(final PacketWrapper wrapper) {
        final QueuedPacket queued = toQueuedPacket(wrapper, false, false);
        final int bytes = queued.buf().readableBytes();
        if (queuedServerboundPackets >= MAX_SERVERBOUND_QUEUED_PACKETS || queuedServerboundBytes + bytes > MAX_SERVERBOUND_QUEUED_BYTES) {
            queued.buf().release();
            wrapper.user().disconnect("Sent too many packets during config phase");
            return;
        }
        queuedServerboundPackets++;
        queuedServerboundBytes += bytes;
        packetQueue.add(queued);
    }

    private QueuedPacket toQueuedPacket(final PacketWrapper wrapper, final boolean clientbound, final boolean skipCurrentPipeline) {
        // Caching packet buffers is cursed, copy to heap buffers to make sure we don't start leaking in dumb cases
        final ByteBuf copy = Unpooled.buffer();
        final PacketType packetType = wrapper.getPacketType();
        final int packetId = wrapper.getId();
        // Don't write the packet id to the buffer
        //noinspection deprecation
        wrapper.setId(-1);
        try {
            wrapper.writeToBuffer(copy);
            return new QueuedPacket(copy, clientbound, packetType, packetId, skipCurrentPipeline);
        } catch (final Throwable t) {
            copy.release();
            throw t;
        }
    }

    public void setJoinGamePacket(final PacketWrapper wrapper) {
        final QueuedPacket packet = toQueuedPacket(wrapper, true, true);
        if (joinGamePacket != null) {
            joinGamePacket.buf().release();
        }
        joinGamePacket = packet;
        queuedJoinGame = true;
    }

    @Override
    public void onRemove() {
        for (final QueuedPacket packet : packetQueue) {
            packet.buf().release();
        }
        packetQueue.clear();
        if (joinGamePacket != null) {
            joinGamePacket.buf().release();
            joinGamePacket = null;
        }
        resetBridge();
    }

    public void finishConfiguration(final UserConnection connection, final ConfigurationCompletionProvider provider) {
        final Object completion = new Object();
        pendingCompletion = completion;
        bridgePhase = BridgePhase.FINISHING_CONFIGURATION;
        provider.completeConfiguration(connection, () -> {
            if (pendingCompletion != completion) {
                return;
            }

            final Channel channel = connection.getChannel();
            if (connection.isPendingDisconnect() || (channel != null && !channel.isOpen())) {
                onRemove();
                return;
            }

            sendQueuedPackets(connection, true);
        });
    }

    public void sendQueuedPackets(final UserConnection connection) {
        sendQueuedPackets(connection, false);
    }

    private void sendQueuedPackets(final UserConnection connection, final boolean finishingConfiguration) {
        final boolean hasJoinGamePacket = joinGamePacket != null;
        if (hasJoinGamePacket) {
            packetQueue.add(0, joinGamePacket);
            joinGamePacket = null;
        }

        int insertIndex = hasJoinGamePacket ? 1 : 0;
        if (!brandQueued) {
            // The client only sends its brand in the first configuration phase, older clients sent it after every join game
            final PacketWrapper brandPacket = brandPacket(connection);
            if (brandPacket != null) {
                packetQueue.add(insertIndex++, toQueuedPacket(brandPacket, false, true));
            }
        }

        final PacketWrapper clientInformationPacket = clientInformationPacket(connection);
        if (clientInformationPacket != null) {
            packetQueue.add(insertIndex, toQueuedPacket(clientInformationPacket, false, true));
        }

        final QueuedPacket[] queuedPackets = packetQueue.toArray(EMPTY_PACKET_ARRAY);
        packetQueue.clear();
        if (finishingConfiguration) {
            // Sending the join can synchronously cause the platform to send play packets back.
            resetBridge();
        }

        try {
            for (final QueuedPacket packet : queuedPackets) {
                final PacketWrapper queuedWrapper;
                if (packet.packetType() != null) {
                    queuedWrapper = PacketWrapper.create(packet.packetType(), packet.buf(), connection);
                } else {
                    //noinspection deprecation
                    queuedWrapper = PacketWrapper.create(packet.packetId(), packet.buf(), connection);
                }

                if (packet.clientbound()) {
                    queuedWrapper.send(Protocol1_20To1_20_2.class, packet.skipCurrentPipeline());
                } else {
                    queuedWrapper.sendToServer(Protocol1_20To1_20_2.class, packet.skipCurrentPipeline());
                }
            }
        } finally {
            for (final QueuedPacket packet : queuedPackets) {
                packet.buf().release();
            }
        }
    }

    private void resetBridge() {
        bridgePhase = BridgePhase.NONE;
        pendingCompletion = null;
        queuedJoinGame = false;
        brandQueued = false;
        queuedServerboundBytes = 0;
        queuedServerboundPackets = 0;
    }

    public boolean queuedOrSentJoinGame() {
        return queuedJoinGame;
    }

    public enum BridgePhase {
        NONE, PROFILE_SENT, CONFIGURATION, REENTERING_CONFIGURATION, FINISHING_CONFIGURATION
    }

    public @Nullable PacketWrapper clientInformationPacket(final UserConnection connection) {
        if (clientInformation == null) {
            // Should never be null, but we also shouldn't error
            return null;
        }

        final PacketWrapper settingsPacket = PacketWrapper.create(ServerboundPackets1_19_4.CLIENT_INFORMATION, connection);
        settingsPacket.write(Types.STRING, clientInformation.language);
        settingsPacket.write(Types.BYTE, clientInformation.viewDistance);
        settingsPacket.write(Types.VAR_INT, clientInformation.chatVisibility);
        settingsPacket.write(Types.BOOLEAN, clientInformation.showChatColors);
        settingsPacket.write(Types.UNSIGNED_BYTE, clientInformation.modelCustomization);
        settingsPacket.write(Types.VAR_INT, clientInformation.mainHand);
        settingsPacket.write(Types.BOOLEAN, clientInformation.textFiltering);
        settingsPacket.write(Types.BOOLEAN, clientInformation.allowListing);
        return settingsPacket;
    }

    public @Nullable PacketWrapper brandPacket(final UserConnection connection) {
        if (brand == null) {
            return null;
        }

        final PacketWrapper brandPacket = PacketWrapper.create(ServerboundPackets1_19_4.CUSTOM_PAYLOAD, connection);
        brandPacket.write(Types.STRING, "minecraft:brand");
        brandPacket.write(Types.STRING, brand);
        return brandPacket;
    }

    public static final class QueuedPacket {
        private final ByteBuf buf;
        private final boolean clientbound;
        private final PacketType packetType;
        private final int packetId;
        private final boolean skipCurrentPipeline;

        private QueuedPacket(final ByteBuf buf, final boolean clientbound, @Nullable final PacketType packetType,
                             final int packetId, final boolean skipCurrentPipeline) {
            this.buf = buf;
            this.clientbound = clientbound;
            this.packetType = packetType;
            this.packetId = packetId;
            this.skipCurrentPipeline = skipCurrentPipeline;
        }

        public ByteBuf buf() {
            return buf;
        }

        public boolean clientbound() {
            return clientbound;
        }

        public int packetId() {
            return packetId;
        }

        public @Nullable PacketType packetType() {
            return packetType;
        }

        public boolean skipCurrentPipeline() {
            return skipCurrentPipeline;
        }
    }

    public static final class ClientInformation {
        private final String language;
        private final byte viewDistance;
        private final int chatVisibility;
        private final boolean showChatColors;
        private final short modelCustomization;
        private final int mainHand;
        private final boolean textFiltering;
        private final boolean allowListing;

        public ClientInformation(final String language, final byte viewDistance, final int chatVisibility,
                                 final boolean showChatColors, final short modelCustomization, final int mainHand,
                                 final boolean textFiltering, final boolean allowListing) {
            this.language = language;
            this.viewDistance = viewDistance;
            this.chatVisibility = chatVisibility;
            this.showChatColors = showChatColors;
            this.modelCustomization = modelCustomization;
            this.mainHand = mainHand;
            this.textFiltering = textFiltering;
            this.allowListing = allowListing;
        }
    }
}
