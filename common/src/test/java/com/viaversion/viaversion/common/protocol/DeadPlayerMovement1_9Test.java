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
import com.viaversion.viaversion.api.protocol.packet.Direction;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.common.PlatformTestBase;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.exception.CancelException;
import com.viaversion.viaversion.protocol.ProtocolPipelineImpl;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.v1_8to1_9.Protocol1_8To1_9;
import com.viaversion.viaversion.protocols.v1_8to1_9.packet.ClientboundPackets1_8;
import com.viaversion.viaversion.protocols.v1_8to1_9.packet.ServerboundPackets1_9;
import com.viaversion.viaversion.protocols.v1_8to1_9.storage.MovementTracker;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.function.Consumer;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * A dead player's movement must reach a 1.8 server during the death animation, like a 1.8 client sends it, and must stop
 * afterwards, as the server would answer each further packet with a position correction.
 */
class DeadPlayerMovement1_9Test extends PlatformTestBase {

    private static final int DEATH_ANIMATION_TICKS = 20;

    @Test
    void testMovementStopsAfterDeathAnimation() {
        final UserConnectionImpl connection = connection();
        assertMovementPasses(connection, true);

        Assertions.assertTrue(passes(connection, Direction.CLIENTBOUND, ClientboundPackets1_8.SET_HEALTH, health(0)));
        Assertions.assertTrue(connection.get(MovementTracker.class).isDead());

        // Movement during the death animation goes through (four packets per call), also after a repeated health update
        for (int i = 0; i < DEATH_ANIMATION_TICKS / 4; i++) {
            assertMovementPasses(connection, true);
            passes(connection, Direction.CLIENTBOUND, ClientboundPackets1_8.SET_HEALTH, health(0));
        }
        assertMovementPasses(connection, false);
        Assertions.assertFalse(connection.get(MovementTracker.class).countMovement(), "idle packets stop too");

        // The respawn request still goes through
        Assertions.assertTrue(passes(connection, Direction.SERVERBOUND, ServerboundPackets1_9.CLIENT_COMMAND, buf -> Types.VAR_INT.writePrimitive(buf, 0)));

        Assertions.assertTrue(passes(connection, Direction.CLIENTBOUND, ClientboundPackets1_8.RESPAWN, buf -> {
            buf.writeInt(0); // Dimension
            buf.writeByte(1); // Difficulty
            buf.writeByte(0); // Game mode
            Types.STRING.write(buf, "default");
        }));
        Assertions.assertFalse(connection.get(MovementTracker.class).isDead());
        assertMovementPasses(connection, true);

        // A second death gets the full death animation again
        passes(connection, Direction.CLIENTBOUND, ClientboundPackets1_8.SET_HEALTH, health(0));
        for (int i = 0; i < DEATH_ANIMATION_TICKS / 4; i++) {
            assertMovementPasses(connection, true);
        }
        assertMovementPasses(connection, false);
    }

    @Test
    void testIdlePacketsCountTowardsDeathAnimation() {
        final UserConnectionImpl connection = connection();
        final MovementTracker tracker = connection.get(MovementTracker.class);
        passes(connection, Direction.CLIENTBOUND, ClientboundPackets1_8.SET_HEALTH, health(0));
        for (int i = 0; i < DEATH_ANIMATION_TICKS - 4; i++) {
            Assertions.assertTrue(tracker.countMovement());
        }
        assertMovementPasses(connection, true);
        assertMovementPasses(connection, false);
    }

    @Test
    void testHealthAboveZeroClearsDead() {
        final UserConnectionImpl connection = connection();
        passes(connection, Direction.CLIENTBOUND, ClientboundPackets1_8.SET_HEALTH, health(-2));
        exhaustDeathAnimation(connection);
        assertMovementPasses(connection, false);
        passes(connection, Direction.CLIENTBOUND, ClientboundPackets1_8.SET_HEALTH, health(20));
        Assertions.assertFalse(connection.get(MovementTracker.class).isDead());
        assertMovementPasses(connection, true);

        // State is per connection
        passes(connection, Direction.CLIENTBOUND, ClientboundPackets1_8.SET_HEALTH, health(0));
        exhaustDeathAnimation(connection);
        final UserConnectionImpl other = connection();
        assertMovementPasses(other, true);
        Assertions.assertFalse(other.get(MovementTracker.class).isDead());
    }

    @Test
    void testJoinGameClearsDead() {
        final UserConnectionImpl connection = connection();
        passes(connection, Direction.CLIENTBOUND, ClientboundPackets1_8.SET_HEALTH, health(0));
        exhaustDeathAnimation(connection);
        assertMovementPasses(connection, false);

        Assertions.assertTrue(passes(connection, Direction.CLIENTBOUND, ClientboundPackets1_8.LOGIN, buf -> {
            buf.writeInt(1); // Entity id
            buf.writeByte(0); // Game mode
            buf.writeByte(0); // Dimension
            buf.writeByte(1); // Difficulty
            buf.writeByte(20); // Max players
            Types.STRING.write(buf, "default");
            buf.writeBoolean(false); // Reduced debug info
        }));
        Assertions.assertFalse(connection.get(MovementTracker.class).isDead());
        assertMovementPasses(connection, true);
    }

    private static void exhaustDeathAnimation(final UserConnectionImpl connection) {
        for (int i = 0; i < DEATH_ANIMATION_TICKS; i++) {
            connection.get(MovementTracker.class).countMovement();
        }
    }

    private static void assertMovementPasses(final UserConnectionImpl connection, final boolean expected) {
        Assertions.assertEquals(expected, passes(connection, Direction.SERVERBOUND, ServerboundPackets1_9.MOVE_PLAYER_STATUS_ONLY, buf -> buf.writeBoolean(true)));
        Assertions.assertEquals(expected, passes(connection, Direction.SERVERBOUND, ServerboundPackets1_9.MOVE_PLAYER_ROT, buf -> {
            buf.writeFloat(0);
            buf.writeFloat(0);
            buf.writeBoolean(true);
        }));
        Assertions.assertEquals(expected, passes(connection, Direction.SERVERBOUND, ServerboundPackets1_9.MOVE_PLAYER_POS, buf -> {
            buf.writeDouble(1);
            buf.writeDouble(64);
            buf.writeDouble(1);
            buf.writeBoolean(true);
        }));
        Assertions.assertEquals(expected, passes(connection, Direction.SERVERBOUND, ServerboundPackets1_9.MOVE_PLAYER_POS_ROT, buf -> {
            buf.writeDouble(1);
            buf.writeDouble(64);
            buf.writeDouble(1);
            buf.writeFloat(0);
            buf.writeFloat(0);
            buf.writeBoolean(true);
        }));
    }

    private static Consumer<ByteBuf> health(final float health) {
        return buf -> {
            buf.writeFloat(health);
            Types.VAR_INT.writePrimitive(buf, 20); // Food
            buf.writeFloat(5); // Saturation
        };
    }

    private static UserConnectionImpl connection() {
        final UserConnectionImpl connection = new UserConnectionImpl(new EmbeddedChannel(new ChannelInboundHandlerAdapter())) {
            @Override
            public void sendRawPacket(final ByteBuf packet) {
            }

            @Override
            public void scheduleSendRawPacket(final ByteBuf packet) {
            }
        };
        connection.getProtocolInfo().setProtocolVersion(ProtocolVersion.v1_9);
        connection.getProtocolInfo().setServerProtocolVersion(ProtocolVersion.v1_8);
        connection.getProtocolInfo().setState(State.PLAY);
        new ProtocolPipelineImpl(connection).add(Via.getManager().getProtocolManager().getProtocol(Protocol1_8To1_9.class));
        connection.getEntityTracker(Protocol1_8To1_9.class).setClientEntityId(1);
        return connection;
    }

    private static boolean passes(final UserConnectionImpl connection, final Direction direction, final PacketType type, final Consumer<ByteBuf> writer) {
        final ByteBuf in = Unpooled.buffer();
        writer.accept(in);
        final PacketWrapperImpl wrapper = new PacketWrapperImpl(type.getId(), in, connection);
        try {
            Via.getManager().getProtocolManager().getProtocol(Protocol1_8To1_9.class).transform(direction, State.PLAY, wrapper);
        } catch (final CancelException e) {
            return false;
        } catch (final Exception e) {
            throw new AssertionError(e);
        }
        return !wrapper.isCancelled();
    }
}
