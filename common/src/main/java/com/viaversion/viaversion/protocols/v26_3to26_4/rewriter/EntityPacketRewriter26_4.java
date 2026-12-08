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

import com.viaversion.viaversion.api.minecraft.GameMode;
import com.viaversion.viaversion.api.minecraft.entities.EntityType;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.types.EntityDataTypes26_3;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.rewriter.EntityRewriter;

public final class EntityPacketRewriter26_4 extends EntityRewriter<ClientboundPacket26_3, Protocol26_3To26_4> {

    private static final int CANCEL_USE_ITEM_ACTION = 7;

    public EntityPacketRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);
    }

    @Override
    public void registerPackets() {
        protocol.replaceClientbound(ClientboundPackets26_3.LOGIN, wrapper -> {
            final int entityId = wrapper.passthrough(Types.INT);
            wrapper.passthrough(Types.BOOLEAN); // Hardcore
            wrapper.passthrough(Types.STRING_ARRAY); // World List
            wrapper.passthrough(Types.VAR_INT); // Max players
            wrapper.passthrough(Types.VAR_INT); // View distance
            wrapper.passthrough(Types.VAR_INT); // Simulation distance
            wrapper.passthrough(Types.BOOLEAN); // Reduced debug info
            wrapper.passthrough(Types.BOOLEAN); // Show death screen
            wrapper.passthrough(Types.BOOLEAN); // Limited crafting

            handleCommonPlayerSpawnInfo(wrapper);
            trackPlayer(wrapper.user(), entityId);
        });

        protocol.replaceClientbound(ClientboundPackets26_3.RESPAWN, this::handleCommonPlayerSpawnInfo);

        protocol.registerClientbound(ClientboundPackets26_3.ENTITY_POSITION_SYNC, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Entity ID
            final int pathType = wrapper.passthrough(Types.VAR_INT);
            if (pathType == 0) { // Linear
                wrapper.passthrough(Types.DOUBLE); // X
                wrapper.passthrough(Types.DOUBLE); // Y
                wrapper.passthrough(Types.DOUBLE); // Z
            } else if (pathType == 1) { // Stepped
                final int stepCount = wrapper.passthrough(Types.VAR_INT);
                for (int i = 0; i < stepCount; i++) {
                    wrapper.passthrough(Types.DOUBLE); // X
                    wrapper.passthrough(Types.DOUBLE); // Y
                    wrapper.passthrough(Types.DOUBLE); // Z
                    wrapper.passthrough(Types.VAR_INT); // Tick offset
                }
                wrapper.write(Types.BOOLEAN, false); // Start immediately
            }

            final float yRot = wrapper.passthrough(Types.FLOAT);
            wrapper.passthrough(Types.FLOAT); // X rot
            wrapper.write(Types.FLOAT, yRot); // Y head rot
            wrapper.passthrough(Types.BOOLEAN); // On ground
        });

        protocol.registerClientbound(ClientboundPackets26_3.MOVE_ENTITY_POS, this::handleMoveEntity);
        protocol.registerClientbound(ClientboundPackets26_3.MOVE_ENTITY_POS_ROT, this::handleMoveEntity);

        protocol.registerServerbound(ServerboundPackets26_3.PLAYER_ACTION, wrapper -> {
            final int action = wrapper.read(Types.VAR_INT);
            if (action == CANCEL_USE_ITEM_ACTION) {
                wrapper.cancel();
                return;
            }
            wrapper.write(Types.VAR_INT, action > CANCEL_USE_ITEM_ACTION ? action - 1 : action);
        });
    }

    private void handleCommonPlayerSpawnInfo(final PacketWrapper wrapper) {
        final int dimensionId = wrapper.passthrough(Types.VAR_INT);
        final String world = wrapper.passthrough(Types.STRING);
        trackWorldDataByKey1_20_5(wrapper.user(), dimensionId, world);

        wrapper.read(Types.LONG); // Remove hashed seed
        final int gamemode = wrapper.passthrough(Types.VAR_INT);
        tracker(wrapper.user()).setInstaBuild(gamemode == GameMode.CREATIVE.id());
        wrapper.passthrough(Types.OPTIONAL_VAR_INT); // Previous gamemode
        wrapper.read(Types.BOOLEAN); // Remove isDebug
    }

    private void handleMoveEntity(final PacketWrapper wrapper) {
        wrapper.passthrough(Types.VAR_INT); // Entity ID
        final int properties = wrapper.passthrough(Types.VAR_INT);
        if ((properties >>> 1) > 0) {
            wrapper.write(Types.BOOLEAN, false); // Start immediately (before steps)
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

        // Zombie added DATA_FROSTBITE_CONVERSION_ID at index 19, shifting ZombieVillager 19..21 -> 20..22
        filter().type(EntityTypes26_4.ZOMBIE_VILLAGER).addIndex(19);
    }

    @Override
    public EntityType typeFromId(final int type) {
        return EntityTypes26_4.getTypeFromId(type);
    }
}
