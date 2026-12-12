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
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.platform.providers.ViaProviders;
import com.viaversion.viaversion.api.protocol.packet.Direction;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.common.PlatformTestBase;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.exception.CancelException;
import com.viaversion.viaversion.platform.ViaDecodeHandler;
import com.viaversion.viaversion.protocol.ProtocolPipelineImpl;
import com.viaversion.viaversion.protocols.v1_8to1_9.Protocol1_8To1_9;
import com.viaversion.viaversion.protocols.v1_8to1_9.packet.ServerboundPackets1_8;
import com.viaversion.viaversion.protocols.v1_8to1_9.provider.MovementTransmitterProvider;
import com.viaversion.viaversion.protocols.v1_8to1_9.storage.MovementTracker;
import com.viaversion.viaversion.protocols.v1_21to1_21_2.Protocol1_21To1_21_2;
import com.viaversion.viaversion.protocols.v1_21to1_21_2.packet.ServerboundPackets1_21_2;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class IdleMovementTest extends PlatformTestBase {

    private final Protocol1_21To1_21_2 protocol = Via.getManager().getProtocolManager().getProtocol(Protocol1_21To1_21_2.class);
    private final EmbeddedChannel channel = new EmbeddedChannel(new ChannelInboundHandlerAdapter());
    private final UserConnection connection = new UserConnectionImpl(channel);

    @BeforeEach
    void setup() {
        connection.getPacketTracker().setPacketLimiterEnabled(false); // TestPlatform has no rate limit configuration
        connection.getProtocolInfo().setProtocolVersion(ProtocolVersion.v1_21_2);
        connection.getProtocolInfo().setServerProtocolVersion(ProtocolVersion.v1_8);
        final ProtocolPipelineImpl pipeline = new ProtocolPipelineImpl(connection);
        pipeline.add(protocol);
        pipeline.add(Via.getManager().getProtocolManager().getProtocol(Protocol1_8To1_9.class));
        channel.pipeline().addFirst(ViaDecodeHandler.NAME, new ViaDecodeHandler(connection));
        Via.getConfig().set("simulate-pt", true);
    }

    @AfterEach
    void close() {
        Via.getConfig().getValues().remove("simulate-pt");
        channel.finish();
    }

    @Test
    void tickEndUsesMovementProvider() {
        final MovementTracker tracker = connection.get(MovementTracker.class);
        final ViaProviders providers = Via.getManager().getProviders();
        final MovementTransmitterProvider original = providers.get(MovementTransmitterProvider.class);
        final List<Boolean> movements = new ArrayList<>();
        providers.use(MovementTransmitterProvider.class, new MovementTransmitterProvider() {
            @Override
            public void sendIdlePacket(final UserConnection user, final boolean ground) {
                movements.add(ground);
            }
        });

        try {
            tickEnd(); // No player entity yet
            connection.getEntityTracker(protocol).setClientEntityId(1);
            tracker.markMovementReceived();
            tickEnd();
            assertTrue(movements.isEmpty());

            tickEnd();
            tracker.setGround(true);
            tickEnd();
            assertEquals(List.of(false, true), movements);
            assertNull(channel.readInbound());
        } finally {
            providers.use(MovementTransmitterProvider.class, original);
        }
    }

    @Test
    void defaultProviderHonorsTickSimulation() {
        connection.getEntityTracker(protocol).setClientEntityId(1);
        connection.get(MovementTracker.class).setGround(true);
        Via.getConfig().set("simulate-pt", false);
        tickEnd();
        assertNull(channel.readInbound());

        Via.getConfig().set("simulate-pt", true);
        tickEnd();
        final ByteBuf packet = (ByteBuf) channel.readInbound();
        assertNotNull(packet);
        try {
            assertEquals(ServerboundPackets1_8.MOVE_PLAYER_STATUS_ONLY.getId(), Types.VAR_INT.readPrimitive(packet));
            assertTrue(packet.readBoolean());
            assertEquals(0, packet.readableBytes());
        } finally {
            packet.release();
        }
    }

    private void tickEnd() {
        final PacketWrapper tick = PacketWrapper.create(ServerboundPackets1_21_2.CLIENT_TICK_END, connection);
        assertThrows(CancelException.class, () -> protocol.transform(Direction.SERVERBOUND, State.PLAY, tick));
    }
}
