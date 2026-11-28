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
package com.viaversion.viaversion.protocols.v1_19_4to1_20.rewriter;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.FloatTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.minecraft.Quaternion;
import com.viaversion.viaversion.api.minecraft.entities.EntityType;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes1_19_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.Types1_19_4;
import com.viaversion.viaversion.api.type.types.version.Types1_20;
import com.viaversion.viaversion.protocols.v1_19_3to1_19_4.packet.ClientboundPackets1_19_4;
import com.viaversion.viaversion.protocols.v1_19_4to1_20.Protocol1_19_4To1_20;
import com.viaversion.viaversion.rewriter.EntityRewriter;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.util.TagUtil;

public final class EntityPacketRewriter1_20 extends EntityRewriter<ClientboundPackets1_19_4, Protocol1_19_4To1_20> {

    private static final Quaternion Y_FLIPPED_ROTATION = new Quaternion(0, 1, 0, 0);

    public EntityPacketRewriter1_20(final Protocol1_19_4To1_20 protocol) {
        super(protocol);
    }

    @Override
    public void registerPackets() {
        registerSetEntityData(ClientboundPackets1_19_4.SET_ENTITY_DATA, Types1_19_4.ENTITY_DATA_LIST, Types1_20.ENTITY_DATA_LIST);

        registerLogin1_19(ClientboundPackets1_19_4.LOGIN);
        protocol.appendClientbound(ClientboundPackets1_19_4.LOGIN, wrapper -> {
            wrapper.passthrough(Types.LONG); // Seed
            wrapper.passthrough(Types.VAR_INT); // Max players
            wrapper.passthrough(Types.VAR_INT); // Chunk radius
            wrapper.passthrough(Types.VAR_INT); // Simulation distance
            wrapper.passthrough(Types.BOOLEAN); // Reduced debug info
            wrapper.passthrough(Types.BOOLEAN); // Show death screen
            wrapper.passthrough(Types.BOOLEAN); // Debug
            wrapper.passthrough(Types.BOOLEAN); // Flat
            wrapper.passthrough(Types.OPTIONAL_GLOBAL_POSITION); // Last death location
            wrapper.write(Types.VAR_INT, 0); // Portal cooldown

            final CompoundTag registry = wrapper.get(Types.NAMED_COMPOUND_TAG, 0);
            final ListTag<CompoundTag> damageTypes = TagUtil.getRegistryEntries(registry, "damage_type");
            int highestId = -1;
            boolean hasOutsideBorder = false;
            boolean hasGenericKill = false;
            for (final CompoundTag damageType : damageTypes) {
                final int id = damageType.getInt("id");
                highestId = Math.max(highestId, id);
                final String name = Key.namespaced(damageType.getString("name"));
                if (name.equals("minecraft:outside_border")) {
                    hasOutsideBorder = true;
                } else if (name.equals("minecraft:generic_kill")) {
                    hasGenericKill = true;
                }
            }

            // AaaaAAAaa
            if (!hasOutsideBorder) {
                final CompoundTag outsideBorderReason = new CompoundTag();
                final CompoundTag outsideBorderElement = new CompoundTag();
                outsideBorderElement.put("scaling", new StringTag("always"));
                outsideBorderElement.put("exhaustion", new FloatTag(0F));
                outsideBorderElement.put("message_id", new StringTag("badRespawnPoint"));
                outsideBorderReason.put("id", new IntTag(highestId + 1));
                outsideBorderReason.put("name", new StringTag("minecraft:outside_border"));
                outsideBorderReason.put("element", outsideBorderElement);
                damageTypes.add(outsideBorderReason);
            }

            if (!hasGenericKill) {
                final CompoundTag genericKillReason = new CompoundTag();
                final CompoundTag genericKillElement = new CompoundTag();
                genericKillElement.put("scaling", new StringTag("always"));
                genericKillElement.put("exhaustion", new FloatTag(0F));
                genericKillElement.put("message_id", new StringTag("badRespawnPoint"));
                genericKillReason.put("id", new IntTag(highestId + 2));
                genericKillReason.put("name", new StringTag("minecraft:generic_kill"));
                genericKillReason.put("element", genericKillElement);
                damageTypes.add(genericKillReason);
            }
        });

        registerRespawn1_19(ClientboundPackets1_19_4.RESPAWN);
        protocol.appendClientbound(ClientboundPackets1_19_4.RESPAWN, wrapper -> {
            wrapper.passthrough(Types.LONG); // Seed
            wrapper.passthrough(Types.UNSIGNED_BYTE); // Gamemode
            wrapper.passthrough(Types.BYTE); // Previous gamemode
            wrapper.passthrough(Types.BOOLEAN); // Debug
            wrapper.passthrough(Types.BOOLEAN); // Flat
            wrapper.passthrough(Types.BYTE); // Data to keep
            wrapper.passthrough(Types.OPTIONAL_GLOBAL_POSITION); // Last death location
            wrapper.write(Types.VAR_INT, 0); // Portal cooldown
        });
    }

    @Override
    protected void registerRewrites() {
        filter().mapDataType(Types1_20.ENTITY_DATA_TYPES::byId);
        registerEntityDataTypeHandler(Types1_20.ENTITY_DATA_TYPES.itemType, Types1_20.ENTITY_DATA_TYPES.blockStateType, Types1_20.ENTITY_DATA_TYPES.optionalBlockStateType, Types1_20.ENTITY_DATA_TYPES.particleType, null);
        registerBlockStateHandler(EntityTypes1_19_4.ABSTRACT_MINECART, 11);

        // Rotate item display by 180 degrees around the Y axis
        filter().type(EntityTypes1_19_4.ITEM_DISPLAY).handler((event, data) -> {
            if (event.trackedEntity().hasSentEntityData() || event.hasExtraData()) {
                return;
            }

            if (event.dataAtIndex(12) == null) {
                event.createExtraData(new EntityData(12, Types1_20.ENTITY_DATA_TYPES.quaternionType, Y_FLIPPED_ROTATION));
            }
        });
        filter().type(EntityTypes1_19_4.ITEM_DISPLAY).index(12).handler((event, data) -> {
            final Quaternion quaternion = data.value();
            data.setValue(rotateY180(quaternion));
        });
    }

    @Override
    public EntityType typeFromId(final int type) {
        return EntityTypes1_19_4.getTypeFromId(type);
    }

    private Quaternion rotateY180(final Quaternion quaternion) {
        return new Quaternion(-quaternion.z(), quaternion.w(), quaternion.x(), -quaternion.y());
    }
}
