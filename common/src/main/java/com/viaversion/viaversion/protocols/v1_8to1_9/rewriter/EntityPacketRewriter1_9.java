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
package com.viaversion.viaversion.protocols.v1_8to1_9.rewriter;

import com.google.common.collect.ImmutableList;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.minecraft.EulerAngle;
import com.viaversion.viaversion.api.minecraft.Vector;
import com.viaversion.viaversion.api.minecraft.Vector3d;
import com.viaversion.viaversion.api.minecraft.entities.EntityType;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes1_9;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityDataType;
import com.viaversion.viaversion.api.minecraft.entitydata.types.EntityDataTypes1_8;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandlers;
import com.viaversion.viaversion.api.protocol.remapper.ValueTransformer;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v1_8to1_9.Protocol1_8To1_9;
import com.viaversion.viaversion.protocols.v1_8to1_9.data.EntityDataIndex1_9;
import com.viaversion.viaversion.protocols.v1_8to1_9.packet.ClientboundPackets1_8;
import com.viaversion.viaversion.protocols.v1_8to1_9.packet.ClientboundPackets1_9;
import com.viaversion.viaversion.protocols.v1_8to1_9.packet.ServerboundPackets1_9;
import com.viaversion.viaversion.protocols.v1_8to1_9.storage.EntityTracker1_9;
import com.viaversion.viaversion.rewriter.EntityRewriter;
import com.viaversion.viaversion.rewriter.entitydata.EntityDataHandlerEvent;
import com.viaversion.viaversion.util.ComponentUtil;
import com.viaversion.viaversion.util.Pair;
import com.viaversion.viaversion.util.SerializerVersion;
import com.viaversion.viaversion.util.Triple;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class EntityPacketRewriter1_9 extends EntityRewriter<ClientboundPackets1_8, Protocol1_8To1_9> {
    public static final ValueTransformer<Byte, Short> toNewShort = new ValueTransformer<>(Types.SHORT) {
        @Override
        public Short transform(PacketWrapper wrapper, Byte inputValue) {
            return (short) (inputValue * 128);
        }
    };

    public EntityPacketRewriter1_9(Protocol1_8To1_9 protocol) {
        super(protocol);
    }

    @Override
    protected void registerPackets() {
        // Attach Entity Packet
        protocol.registerClientbound(ClientboundPackets1_8.SET_ENTITY_LINK, new PacketHandlers() {

            @Override
            public void register() {
                map(Types.INT); // 0 - Entity ID
                map(Types.INT); // 1 - Vehicle

                handler(wrapper -> {
                    final short leashState = wrapper.read(Types.UNSIGNED_BYTE);
                    EntityTracker1_9 tracker = wrapper.user().getEntityTracker(protocol);
                    if (leashState == 0) {
                        int passenger = wrapper.get(Types.INT, 0);
                        int vehicle = wrapper.get(Types.INT, 1);

                        wrapper.cancel(); // Don't send current packet

                        PacketWrapper passengerPacket = wrapper.create(ClientboundPackets1_9.SET_PASSENGERS);
                        if (vehicle == -1) {
                            if (!tracker.getVehicleMap().containsKey(passenger)) {
                                return; // Cancel
                            }

                            passengerPacket.write(Types.VAR_INT, tracker.getVehicleMap().remove(passenger));
                            passengerPacket.write(Types.VAR_INT_ARRAY_PRIMITIVE, new int[]{});
                        } else {
                            passengerPacket.write(Types.VAR_INT, vehicle);
                            passengerPacket.write(Types.VAR_INT_ARRAY_PRIMITIVE, new int[]{passenger});
                            tracker.getVehicleMap().put(passenger, vehicle);
                        }
                        passengerPacket.send(Protocol1_8To1_9.class); // Send the packet
                    }
                });
            }
        });
        protocol.registerClientbound(ClientboundPackets1_8.TELEPORT_ENTITY, new PacketHandlers() {

            @Override
            public void register() {
                map(Types.VAR_INT); // 0 - Entity ID
                map(Types.INT, SpawnPacketRewriter1_9.toNewDouble); // 1 - X - Needs to be divided by 32
                map(Types.INT, SpawnPacketRewriter1_9.toNewDouble); // 2 - Y - Needs to be divided by 32
                map(Types.INT, SpawnPacketRewriter1_9.toNewDouble); // 3 - Z - Needs to be divided by 32

                map(Types.BYTE); // 4 - Yaw
                map(Types.BYTE); // 5 - Pitch

                map(Types.BOOLEAN); // 6 - On Ground

                handler(wrapper -> rotateBoat(wrapper, protocol));
                handler(wrapper -> {
                    final int entityId = wrapper.get(Types.VAR_INT, 0);
                    final double x = wrapper.get(Types.DOUBLE, 0);
                    final double y = wrapper.get(Types.DOUBLE, 1);
                    final double z = wrapper.get(Types.DOUBLE, 2);

                    final EntityTracker1_9 tracker = wrapper.user().getEntityTracker(protocol);
                    tracker.setBossPosition(entityId, new Vector3d(x, y, z));
                });
                handler(wrapper -> {
                    int entityID = wrapper.get(Types.VAR_INT, 0);
                    if (Via.getConfig().isHologramPatch()) {
                        EntityTracker1_9 tracker = wrapper.user().getEntityTracker(protocol);
                        if (tracker.getKnownHolograms().contains(entityID)) {
                            Double newValue = wrapper.get(Types.DOUBLE, 1);
                            newValue += (Via.getConfig().getHologramYOffset());
                            wrapper.set(Types.DOUBLE, 1, newValue);
                        }
                    }
                });

                handler(wrapper -> {
                    // 1.9-1.14.4 clients interpolate living entities over 0 steps (1.8: 3) if the teleport target is
                    // within 1/32 of a block (1/64 vertically) of their current position, so the rotation is never applied.
                    // Follow up with a rotation-only move packet, which always interpolates towards the teleported position.
                    if (wrapper.user().getProtocolInfo().protocolVersion().newerThanOrEqualTo(ProtocolVersion.v1_15)) {
                        return;
                    }

                    int entityId = wrapper.get(Types.VAR_INT, 0);
                    EntityType type = wrapper.user().getEntityTracker(protocol).entityType(entityId);
                    if (type == null || !type.isOrHasParent(EntityTypes1_9.EntityType.LIVING_ENTITY_BASE)) {
                        return;
                    }

                    // Read before sending, as sending passes this wrapper through the remaining protocols
                    byte yaw = wrapper.get(Types.BYTE, 0);
                    byte pitch = wrapper.get(Types.BYTE, 1);
                    boolean onGround = wrapper.get(Types.BOOLEAN, 0);

                    // The teleport has to arrive first, its 0 steps would otherwise reset the rotation's interpolation
                    wrapper.send(Protocol1_8To1_9.class);
                    wrapper.cancel();

                    PacketWrapper rotation = wrapper.create(ClientboundPackets1_9.MOVE_ENTITY_ROT);
                    rotation.write(Types.VAR_INT, entityId);
                    rotation.write(Types.BYTE, yaw);
                    rotation.write(Types.BYTE, pitch);
                    rotation.write(Types.BOOLEAN, onGround);
                    rotation.send(Protocol1_8To1_9.class);
                });


            }
        });
        protocol.registerClientbound(ClientboundPackets1_8.MOVE_ENTITY_POS_ROT, new PacketHandlers() {

            @Override
            public void register() {
                map(Types.VAR_INT); // 0 - Entity ID
                map(Types.BYTE, toNewShort); // 1 - X
                map(Types.BYTE, toNewShort); // 2 - Y
                map(Types.BYTE, toNewShort); // 3 - Z

                map(Types.BYTE); // 4 - Yaw
                map(Types.BYTE); // 5 - Pitch

                map(Types.BOOLEAN); // 6 - On Ground
                handler(wrapper -> moveBoss(wrapper, protocol));
                handler(wrapper -> rotateBoat(wrapper, protocol));
            }
        });
        protocol.registerClientbound(ClientboundPackets1_8.MOVE_ENTITY_ROT, new PacketHandlers() {

            @Override
            public void register() {
                map(Types.VAR_INT); // 0 - Entity ID
                map(Types.BYTE); // 1 - Yaw
                map(Types.BYTE); // 2 - Pitch
                map(Types.BOOLEAN); // 3 - On Ground
                handler(wrapper -> rotateBoat(wrapper, protocol));
            }
        });
        protocol.registerClientbound(ClientboundPackets1_8.MOVE_ENTITY_POS, new PacketHandlers() {

            @Override
            public void register() {
                map(Types.VAR_INT); // 0 - Entity ID
                map(Types.BYTE, toNewShort); // 1 - X
                map(Types.BYTE, toNewShort); // 2 - Y
                map(Types.BYTE, toNewShort); // 3 - Z

                map(Types.BOOLEAN); // 4 - On Ground
                handler(wrapper -> moveBoss(wrapper, protocol));
            }
        });
        protocol.registerClientbound(ClientboundPackets1_8.SET_EQUIPPED_ITEM, new PacketHandlers() {

            @Override
            public void register() {
                map(Types.VAR_INT); // 0 - Entity ID
                // 1 - Slot ID
                map(Types.SHORT, new ValueTransformer<>(Types.VAR_INT) {
                    @Override
                    public Integer transform(PacketWrapper wrapper, Short slot) {
                        int entityId = wrapper.get(Types.VAR_INT, 0);
                        int receiverId = wrapper.user().getEntityTracker(protocol).clientEntityId();

                        // Cancel invalid slots as they would cause a packet read error in 1.9
                        // 1.8 handled invalid slots gracefully, but 1.9 does not
                        if (slot < 0 || slot > 4 || (entityId == receiverId && slot > 3)) {
                            wrapper.cancel();
                            return 0;
                        }

                        // Normally, 0 = hand and 1-4 = armor
                        // ... but if the sent id is equal to the receiver's id, 0-3 will instead mark the armor slots
                        // (In 1.9+, every client treats the received the same: 0=hand, 1=offhand, 2-5=armor)
                        if (entityId == receiverId) {
                            return slot.intValue() + 2;
                        }
                        return slot > 0 ? slot.intValue() + 1 : slot.intValue();
                    }
                });
                map(Types.ITEM1_8); // 2 - Item
                // Item Rewriter
                handler(wrapper -> {
                    Item stack = wrapper.get(Types.ITEM1_8, 0);
                    protocol.getItemRewriter().handleItemToClient(wrapper.user(), stack);
                });
                // Blocking
                handler(wrapper -> {
                    EntityTracker1_9 entityTracker = wrapper.user().getEntityTracker(protocol);
                    int entityID = wrapper.get(Types.VAR_INT, 0);
                    Item stack = wrapper.get(Types.ITEM1_8, 0);

                    if (stack != null && Protocol1_8To1_9.isSword(stack.identifier())) {
                        entityTracker.getValidBlocking().add(entityID);
                        return;
                    }

                    entityTracker.getValidBlocking().remove(entityID);
                });
            }
        });
        protocol.registerClientbound(ClientboundPackets1_8.SET_ENTITY_DATA, new PacketHandlers() {

            @Override
            public void register() {
                map(Types.VAR_INT); // 0 - Entity ID
                map(Types.ENTITY_DATA_LIST1_8, Types.ENTITY_DATA_LIST1_9); // 1 - Entity data List
                handler(wrapper -> {
                    List<EntityData> entityDataList = wrapper.get(Types.ENTITY_DATA_LIST1_9, 0);
                    int entityId = wrapper.get(Types.VAR_INT, 0);
                    EntityTracker1_9 tracker = wrapper.user().getEntityTracker(protocol);
                    if (tracker.hasEntity(entityId)) {
                        handleEntityData(entityId, entityDataList, wrapper.user());
                    } else {
                        wrapper.cancel();
                    }
                });

                // Handler for entity data
                handler(wrapper -> {
                    List<EntityData> entityDataList = wrapper.get(Types.ENTITY_DATA_LIST1_9, 0);
                    int entityID = wrapper.get(Types.VAR_INT, 0);
                    EntityTracker1_9 tracker = wrapper.user().getEntityTracker(protocol);
                    tracker.handleEntityData(entityID, entityDataList);
                });

                // Cancel packet if list empty
                handler(wrapper -> {
                    List<EntityData> entityDataList = wrapper.get(Types.ENTITY_DATA_LIST1_9, 0);
                    if (entityDataList.isEmpty()) {
                        wrapper.cancel();
                    }
                });
            }
        });

        protocol.registerClientbound(ClientboundPackets1_8.UPDATE_MOB_EFFECT, new PacketHandlers() {
            @Override
            public void register() {
                map(Types.VAR_INT); // 0 - Entity ID
                map(Types.BYTE); // 1 - Effect ID
                map(Types.BYTE); // 2 - Amplifier
                map(Types.VAR_INT); // 3 - Duration
                //Handle effect indicator
                handler(wrapper -> {
                    boolean showParticles = wrapper.read(Types.BOOLEAN); //In 1.8 = true->Show particles : false->Hide particles
                    boolean newEffect = Via.getConfig().isNewEffectIndicator();
                    //0: hide, 1: shown without indictator, 2: shown with indicator, 3: hide with beacon indicator, but we don't use it.
                    wrapper.write(Types.BYTE, (byte) (showParticles ? newEffect ? 2 : 1 : 0));
                });
            }
        });

        protocol.cancelClientbound(ClientboundPackets1_8.UPDATE_ENTITY_NBT);

        protocol.registerClientbound(ClientboundPackets1_8.PLAYER_COMBAT, new PacketHandlers() {
            @Override
            public void register() {
                map(Types.VAR_INT); //Event id
                handler(wrapper -> {
                    if (wrapper.get(Types.VAR_INT, 0) == 2) { // entity dead
                        wrapper.passthrough(Types.VAR_INT); //Player id
                        wrapper.passthrough(Types.INT); //Entity id
                        Protocol1_8To1_9.STRING_TO_JSON.write(wrapper, wrapper.read(Types.STRING));
                    }
                });
            }
        });

        protocol.registerClientbound(ClientboundPackets1_8.UPDATE_ATTRIBUTES, new PacketHandlers() {
            @Override
            public void register() {
                map(Types.VAR_INT);
                handler(wrapper -> {
                    EntityTracker1_9 tracker = wrapper.user().getEntityTracker(protocol);
                    if (wrapper.get(Types.VAR_INT, 0) != tracker.getProvidedEntityId()) {
                        return;
                    }
                    int propertiesToRead = wrapper.read(Types.INT);
                    Map<String, Pair<Double, List<Triple<UUID, Double, Byte>>>> properties = new HashMap<>(propertiesToRead);
                    for (int i = 0; i < propertiesToRead; i++) {
                        String key = wrapper.read(Types.STRING);
                        Double value = wrapper.read(Types.DOUBLE);
                        int modifiersToRead = wrapper.read(Types.VAR_INT);
                        List<Triple<UUID, Double, Byte>> modifiers = new ArrayList<>(modifiersToRead);
                        for (int j = 0; j < modifiersToRead; j++) {
                            modifiers.add(
                                new Triple<>(
                                    wrapper.read(Types.UUID),
                                    wrapper.read(Types.DOUBLE), // Amount
                                    wrapper.read(Types.BYTE) // Operation
                                )
                            );
                        }
                        properties.put(key, new Pair<>(value, modifiers));
                    }

                    properties.put("generic.attackSpeed", new Pair<>(20.0, ImmutableList.of( // Neutralize modifiers
                        new Triple<>(UUID.fromString("FA233E1C-4180-4865-B01B-BCCE9785ACA3"), 0.0, (byte) 0), // Tool and weapon modifier
                        new Triple<>(UUID.fromString("AF8B6E3F-3328-4C0A-AA36-5BA2BB9DBEF3"), 0.0, (byte) 2), // Dig speed
                        new Triple<>(UUID.fromString("55FCED67-E92A-486E-9800-B47F202C4386"), 0.0, (byte) 2) // Dig slow down
                    )));

                    wrapper.write(Types.INT, properties.size());
                    for (Map.Entry<String, Pair<Double, List<Triple<UUID, Double, Byte>>>> entry : properties.entrySet()) {
                        wrapper.write(Types.STRING, entry.getKey()); // Key
                        wrapper.write(Types.DOUBLE, entry.getValue().key()); // Value
                        wrapper.write(Types.VAR_INT, entry.getValue().value().size());
                        for (Triple<UUID, Double, Byte> modifier : entry.getValue().value()) {
                            wrapper.write(Types.UUID, modifier.first());
                            wrapper.write(Types.DOUBLE, modifier.second()); // Amount
                            wrapper.write(Types.BYTE, modifier.third()); // Operation
                        }
                    }
                });
            }
        });

        protocol.registerClientbound(ClientboundPackets1_8.ANIMATE, new PacketHandlers() {
            @Override
            public void register() {
                map(Types.VAR_INT); // 0 - Entity ID
                map(Types.UNSIGNED_BYTE); // 1 - Animation
                handler(wrapper -> {
                    if (wrapper.get(Types.UNSIGNED_BYTE, 0) == 3) {
                        wrapper.cancel();
                    }
                });
            }
        });


        /* Incoming Packets */
        protocol.registerServerbound(ServerboundPackets1_9.PLAYER_COMMAND, new PacketHandlers() {

            @Override
            public void register() {
                map(Types.VAR_INT); // 0 - Player ID
                map(Types.VAR_INT); // 1 - Action
                map(Types.VAR_INT); // 2 - Jump
                handler(wrapper -> {
                    int action = wrapper.get(Types.VAR_INT, 1);
                    if (action == 6 || action == 8)
                        wrapper.cancel();
                    if (action == 7) {
                        wrapper.set(Types.VAR_INT, 1, 6);
                    }
                });
            }
        });

        protocol.registerServerbound(ServerboundPackets1_9.INTERACT, new PacketHandlers() {

            @Override
            public void register() {
                map(Types.VAR_INT); // 0 - Entity ID (Target)
                map(Types.VAR_INT); // 1 - Action Type

                // Cancel second hand to prevent double interact
                handler(wrapper -> {
                    int type = wrapper.get(Types.VAR_INT, 1);
                    if (type == 2) {
                        wrapper.passthrough(Types.FLOAT); // 2 - X
                        wrapper.passthrough(Types.FLOAT); // 3 - Y
                        wrapper.passthrough(Types.FLOAT); // 4 - Z
                    }
                    if (type == 0 || type == 2) {
                        int hand = wrapper.read(Types.VAR_INT); // 2/5 - Hand

                        if (hand == 1)
                            wrapper.cancel();
                    }
                });
            }
        });
    }

    private static void moveBoss(PacketWrapper wrapper, Protocol1_8To1_9 protocol) {
        // Deltas were already converted to 1.9 units (1/4096 of a block)
        final int entityId = wrapper.get(Types.VAR_INT, 0);
        final double deltaX = wrapper.get(Types.SHORT, 0) / 4096D;
        final double deltaY = wrapper.get(Types.SHORT, 1) / 4096D;
        final double deltaZ = wrapper.get(Types.SHORT, 2) / 4096D;

        final EntityTracker1_9 tracker = wrapper.user().getEntityTracker(protocol);
        tracker.moveBoss(entityId, deltaX, deltaY, deltaZ);
    }

    private static void rotateBoat(PacketWrapper wrapper, Protocol1_8To1_9 protocol) {
        // Boats now face along their yaw like other entities instead of 90 degrees to the left
        final int entityId = wrapper.get(Types.VAR_INT, 0);
        if (wrapper.user().getEntityTracker(protocol).entityType(entityId) == EntityTypes1_9.EntityType.BOAT) {
            final byte yaw = wrapper.get(Types.BYTE, 0);
            wrapper.set(Types.BYTE, 0, (byte) (yaw + 64));
        }
    }

    @Override
    protected void registerRewrites() {
        filter().handler(this::handleEntityData);
    }

    private void handleEntityData(EntityDataHandlerEvent event, EntityData data) {
        EntityType type = event.entityType();
        EntityDataIndex1_9 dataIndex = EntityDataIndex1_9.searchIndex(type, data.id());
        if (dataIndex == null) {
            // Almost certainly bad data, remove it
            event.cancel();
            return;
        }

        if (dataIndex.getNewType() == null) {
            event.cancel();
            return;
        }

        data.setId(dataIndex.getNewIndex());
        data.setDataTypeUnsafe(dataIndex.getNewType());

        Object value = data.getValue();
        switch (dataIndex.getNewType()) {
            case BYTE -> {
                // convert from int, byte
                if (dataIndex.getOldType() == EntityDataTypes1_8.BYTE) {
                    data.setValue(value);
                }
                if (dataIndex.getOldType() == EntityDataTypes1_8.INT) {
                    data.setValue(((Integer) value).byteValue());
                }
                if (dataIndex == EntityDataIndex1_9.ENTITY_STATUS && Via.getConfig().validate1_8EntityStatusBits()) {
                    // 1.8 clients ignore bits 6 and 7, but 1.9+ clients render them as glowing/elytra flying
                    data.setValue((byte) ((Byte) value & ~0xC0));
                }
                // After writing the last one
                if (dataIndex == EntityDataIndex1_9.ENTITY_STATUS && type == EntityTypes1_9.EntityType.PLAYER) {
                    byte val = 0;
                    if ((((Byte) value) & 0x10) == 0x10) { // Player eating/aiming/drinking
                        val = 1;
                    }
                    int newIndex = EntityDataIndex1_9.PLAYER_HAND.getNewIndex();
                    EntityDataType dataType = EntityDataIndex1_9.PLAYER_HAND.getNewType();
                    event.createExtraData(new EntityData(newIndex, dataType, val));
                }
            }
            case OPTIONAL_UUID -> {
                String owner = (String) value;
                UUID toWrite = null;
                if (!owner.isEmpty()) {
                    try {
                        toWrite = UUID.fromString(owner);
                    } catch (Exception ignored) {
                    }
                }
                data.setValue(toWrite);
            }
            case VAR_INT -> {
                // convert from int, short, byte
                if (dataIndex.getOldType() == EntityDataTypes1_8.BYTE) {
                    data.setValue(((Byte) value).intValue());
                }
                if (dataIndex.getOldType() == EntityDataTypes1_8.SHORT) {
                    data.setValue(((Short) value).intValue());
                }
                if (dataIndex.getOldType() == EntityDataTypes1_8.INT) {
                    data.setValue(value);
                }
            }
            case FLOAT, STRING -> data.setValue(value);
            case BOOLEAN -> {
                if (dataIndex == EntityDataIndex1_9.ABSTRACT_AGEABLE_AGE)
                    data.setValue((Byte) value < 0);
                else
                    data.setValue((Byte) value != 0);
            }
            case ITEM -> {
                data.setValue(value);
                protocol.getItemRewriter().handleItemToClient(event.user(), (Item) data.getValue());
            }
            case BLOCK_POSITION -> {
                Vector vector = (Vector) value;
                data.setValue(vector);
            }
            case ROTATIONS -> {
                EulerAngle angle = (EulerAngle) value;
                data.setValue(angle);
            }
            case COMPONENT -> {
                // Was previously also a component, so just convert it
                String text = (String) value;
                data.setValue(ComponentUtil.convertJsonOrEmpty(text, SerializerVersion.V1_8, SerializerVersion.V1_9));
            }
            case OPTIONAL_BLOCK_STATE -> data.setValue(((Number) value).intValue()); // Convert from int, short, byte
            default -> throw new RuntimeException("Unhandled EntityDataType: " + dataIndex.getNewType());
        }
    }

    @Override
    public EntityType typeFromId(int type) {
        return EntityTypes1_9.EntityType.findById(type);
    }

    @Override
    public EntityType objectTypeFromId(int type, int data) {
        return EntityTypes1_9.ObjectType.getEntityType(type, data);
    }
}
