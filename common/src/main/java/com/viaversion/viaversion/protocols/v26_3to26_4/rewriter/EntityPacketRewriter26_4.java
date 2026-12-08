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
package com.viaversion.viaversion.protocols.v26_3to26_4.rewriter;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.entity.TrackedEntity;
import com.viaversion.viaversion.api.minecraft.entities.EntityType;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.types.EntityDataTypes26_3;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.storage.HeadRotation;
import com.viaversion.viaversion.protocols.v26_3to26_4.storage.ProtocolStorables26_4;
import com.viaversion.viaversion.rewriter.EntityRewriter;

public final class EntityPacketRewriter26_4 extends EntityRewriter<ClientboundPacket26_3, Protocol26_3To26_4> {

    private static final int STEPPED_POSITION_PATH = 1;
    private static final int CANCEL_USE_ITEM_ACTION = 7;
    private static final int ENTITY_PATHS_DEBUG_SUBSCRIPTION = 5;

    public EntityPacketRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);
    }

    @Override
    public void registerPackets() {
        protocol.appendClientbound(ClientboundPackets26_3.LOGIN, wrapper -> {
            wrapper.rewindReader(2); // Seed and game mode
            handleSpawnInfo(wrapper);
        });
        protocol.appendClientbound(ClientboundPackets26_3.RESPAWN, wrapper -> {
            wrapper.rewindReader(2); // Seed and game mode
            handleSpawnInfo(wrapper);
        });

        protocol.appendClientbound(ClientboundPackets26_3.ADD_ENTITY, wrapper -> {
            final int entityId = wrapper.get(Types.VAR_INT, 0);
            final byte yHeadRot = wrapper.get(Types.BYTE, 2);
            trackHeadRotation(wrapper.user(), entityId, yHeadRot);
        });

        protocol.registerClientbound(ClientboundPackets26_3.ROTATE_HEAD, wrapper -> {
            final int entityId = wrapper.passthrough(Types.VAR_INT);
            final byte yHeadRot = wrapper.passthrough(Types.BYTE);
            trackHeadRotation(wrapper.user(), entityId, yHeadRot);
        });

        protocol.registerClientbound(ClientboundPackets26_3.ENTITY_POSITION_SYNC, wrapper -> {
            final int entityId = wrapper.passthrough(Types.VAR_INT);
            final int pathType = wrapper.passthrough(Types.VAR_INT);
            if (pathType == STEPPED_POSITION_PATH) {
                final int steps = wrapper.passthrough(Types.VAR_INT);
                for (int i = 0; i < steps; i++) {
                    wrapper.passthrough(Types.DOUBLE); // X
                    wrapper.passthrough(Types.DOUBLE); // Y
                    wrapper.passthrough(Types.DOUBLE); // Z
                    wrapper.passthrough(Types.VAR_INT); // Tick offset
                }
                wrapper.write(Types.BOOLEAN, false); // Start immediately
            } else {
                wrapper.passthrough(Types.DOUBLE); // X
                wrapper.passthrough(Types.DOUBLE); // Y
                wrapper.passthrough(Types.DOUBLE); // Z
            }

            final float yRot = wrapper.passthrough(Types.FLOAT);
            wrapper.passthrough(Types.FLOAT); // X rot

            final TrackedEntity entity = tracker(wrapper.user()).entity(entityId);
            final HeadRotation headRotation = entity != null ? entity.get(HeadRotation.class) : null;
            wrapper.write(Types.FLOAT, headRotation != null ? headRotation.yHeadRot() : yRot);
        });

        protocol.registerClientbound(ClientboundPackets26_3.MOVE_ENTITY_POS, this::handleMovementSteps);
        protocol.registerClientbound(ClientboundPackets26_3.MOVE_ENTITY_POS_ROT, this::handleMovementSteps);

        protocol.registerClientbound(ClientboundPackets26_3.DEBUG_ENTITY_VALUE, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Entity ID
            final int subscription = wrapper.passthrough(Types.VAR_INT);
            if (subscription == ENTITY_PATHS_DEBUG_SUBSCRIPTION && wrapper.passthrough(Types.BOOLEAN)) {
                wrapper.passthroughAll(); // Path and max node distance
                wrapper.write(Types.VAR_INT, 0); // Stuck countdown
            }
        });

        protocol.registerServerbound(ServerboundPackets26_3.PLAYER_ACTION, wrapper -> {
            final int action = wrapper.read(Types.VAR_INT);
            if (action == CANCEL_USE_ITEM_ACTION) {
                // Older servers keep using the item until it is released or switched,
                // releasing it here would trigger the item's release behavior (e.g. shoot a bow)
                wrapper.cancel();
                return;
            }

            wrapper.write(Types.VAR_INT, action > CANCEL_USE_ITEM_ACTION ? action - 1 : action);
        });
    }

    private void handleSpawnInfo(final PacketWrapper wrapper) {
        final long biomeZoomSeed = wrapper.read(Types.LONG);
        final ProtocolStorables26_4 storables = wrapper.user().storables(protocol);
        storables.setBiomeZoomSeed(biomeZoomSeed);

        wrapper.passthrough(Types.VAR_INT); // Game mode
        wrapper.passthrough(Types.OPTIONAL_VAR_INT); // Previous game mode
        wrapper.read(Types.BOOLEAN); // Debug
    }

    private void handleMovementSteps(final PacketWrapper wrapper) {
        wrapper.passthrough(Types.VAR_INT); // Entity ID
        final int properties = wrapper.passthrough(Types.VAR_INT);
        final int steps = properties >>> 1;
        if (steps > 0) {
            wrapper.write(Types.BOOLEAN, false); // Start immediately
        }
    }

    private void trackHeadRotation(final UserConnection connection, final int entityId, final byte yHeadRot) {
        final TrackedEntity entity = tracker(connection).entity(entityId);
        if (entity == null) {
            return;
        }

        final float degrees = yHeadRot * 360.0F / 256.0F;
        final HeadRotation headRotation = entity.get(HeadRotation.class);
        if (headRotation != null) {
            headRotation.setYHeadRot(degrees);
        } else {
            entity.put(new HeadRotation(degrees));
        }
    }

    @Override
    protected void registerRewrites() {
        final EntityDataTypes26_3 entityDataTypes = protocol.mappedTypes().entityDataTypes();
        dataTypeMapper().register();
        registerEntityDataTypeHandler(
            entityDataTypes.itemType,
            entityDataTypes.blockStateType,
            entityDataTypes.optionalBlockStateType,
            entityDataTypes.particleType,
            entityDataTypes.particlesType,
            entityDataTypes.componentType,
            entityDataTypes.optionalComponentType
        );

        // Frostbite conversion
        filter().type(EntityTypes26_4.ZOMBIE).addIndex(19);
    }

    @Override
    public EntityType typeFromId(final int type) {
        return EntityTypes26_4.getTypeFromId(type);
    }
}
