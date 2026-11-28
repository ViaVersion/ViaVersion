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
package com.viaversion.viaversion.protocols.v1_13to1_13_1.rewriter;

import com.viaversion.viaversion.api.minecraft.entities.EntityType;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes1_13;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandlers;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.Types1_13;
import com.viaversion.viaversion.protocols.v1_12_2to1_13.packet.ClientboundPackets1_13;
import com.viaversion.viaversion.protocols.v1_13to1_13_1.Protocol1_13To1_13_1;
import com.viaversion.viaversion.rewriter.EntityRewriter;

public class EntityPacketRewriter1_13_1 extends EntityRewriter<ClientboundPackets1_13, Protocol1_13To1_13_1> {

    public EntityPacketRewriter1_13_1(Protocol1_13To1_13_1 protocol) {
        super(protocol);
    }

    @Override
    protected void registerPackets() {
        protocol.registerClientbound(ClientboundPackets1_13.LOGIN, new PacketHandlers() {
            @Override
            public void register() {
                map(Types.INT); // 0 - Entity ID
                map(Types.UNSIGNED_BYTE); // 1 - Gamemode
                map(Types.INT); // 2 - Dimension
                handler(clientWorldTrackerHandler(1, false));
            }
        });

        protocol.registerClientbound(ClientboundPackets1_13.RESPAWN, new PacketHandlers() {
            @Override
            public void register() {
                map(Types.INT); // 0 - Dimension ID
                handler(clientWorldTrackerHandler(0, true));
            }
        });

        registerLegacyAddEntity(ClientboundPackets1_13.ADD_ENTITY);
        protocol.appendClientbound(ClientboundPackets1_13.ADD_ENTITY, wrapper -> {
            int entityId = wrapper.get(Types.VAR_INT, 0);
            byte type = wrapper.get(Types.BYTE, 0);
            int data = wrapper.get(Types.INT, 0);
            EntityTypes1_13.EntityType entType = EntityTypes1_13.ObjectType.getEntityType(type, data);

            if (entType != null) {
                if (entType.is(EntityTypes1_13.EntityType.FALLING_BLOCK)) {
                    wrapper.set(Types.INT, 0, protocol.getMappingData().getNewBlockStateId(data));
                }
                // Register Type ID
                wrapper.user().getEntityTracker(protocol).addEntity(entityId, entType);
            }
        });

        registerLegacyAddMob(ClientboundPackets1_13.ADD_MOB, Types1_13.ENTITY_DATA_LIST, Types1_13.ENTITY_DATA_LIST);
        protocol.appendClientbound(ClientboundPackets1_13.ADD_MOB, trackerAndRewriterHandler(Types1_13.ENTITY_DATA_LIST));

        registerLegacyAddPlayer(ClientboundPackets1_13.ADD_PLAYER, Types1_13.ENTITY_DATA_LIST, Types1_13.ENTITY_DATA_LIST);
        protocol.appendClientbound(ClientboundPackets1_13.ADD_PLAYER, trackerAndRewriterHandler(Types1_13.ENTITY_DATA_LIST, EntityTypes1_13.EntityType.PLAYER));

        registerSetEntityData(ClientboundPackets1_13.SET_ENTITY_DATA, Types1_13.ENTITY_DATA_LIST);
    }

    @Override
    protected void registerRewrites() {
        registerEntityDataTypeHandler(Types1_13.ENTITY_DATA_TYPES.itemType, Types1_13.ENTITY_DATA_TYPES.optionalBlockStateType, Types1_13.ENTITY_DATA_TYPES.particleType);
        registerBlockStateHandler(EntityTypes1_13.EntityType.ABSTRACT_MINECART, 9);

        filter().type(EntityTypes1_13.EntityType.ABSTRACT_ARROW).addIndex(7); // Shooter UUID
    }

    @Override
    public EntityType typeFromId(int type) {
        return EntityTypes1_13.EntityType.findById(type);
    }

    @Override
    public EntityType objectTypeFromId(int type, int data) {
        return EntityTypes1_13.ObjectType.getEntityType(type, data);
    }
}
