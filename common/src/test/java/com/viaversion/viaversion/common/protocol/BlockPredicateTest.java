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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.DataItem;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.data.AdventureModePredicate;
import com.viaversion.viaversion.api.minecraft.item.data.BlockPredicate;
import com.viaversion.viaversion.api.protocol.packet.Direction;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.common.PlatformTestBase;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.protocols.v1_20_2to1_20_3.packet.ClientboundConfigurationPackets1_20_3;
import com.viaversion.viaversion.protocols.v1_20_2to1_20_3.packet.ClientboundPackets1_20_3;
import com.viaversion.viaversion.protocols.v1_20_3to1_20_5.Protocol1_20_3To1_20_5;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BlockPredicateTest extends PlatformTestBase {
    private final Protocol1_20_3To1_20_5 protocol = Via.getManager().getProtocolManager().getProtocol(Protocol1_20_3To1_20_5.class);
    private final UserConnection connection = new UserConnectionImpl(null);

    @BeforeEach
    void init() {
        connection.getProtocolInfo().setServerProtocolVersion(ProtocolVersion.v1_19_4);
        connection.getProtocolInfo().setProtocolVersion(ProtocolVersion.v1_20_5);
        protocol.init(connection);
    }

    @Test
    void testPlayOnlyBlockTag() throws Exception {
        sendTags(ClientboundConfigurationPackets1_20_3.UPDATE_TAGS, "minecraft:item", 1);
        sendTags(ClientboundPackets1_20_3.UPDATE_TAGS, "minecraft:block", 1, 2);

        final Item item = rewriteItem();
        final BlockPredicate placed = item.dataContainer().get(StructuredDataKey.CAN_PLACE_ON1_20_5).predicates()[0];
        final BlockPredicate broken = item.dataContainer().get(StructuredDataKey.CAN_BREAK1_20_5).predicates()[0];
        Assertions.assertTrue(placed.holderSet().hasIds());
        Assertions.assertArrayEquals(new int[]{1, 2}, placed.holderSet().ids());
        Assertions.assertArrayEquals(new int[]{1, 2}, broken.holderSet().ids());
        final Item restored = protocol.getItemRewriter().handleItemToServer(connection, item);
        Assertions.assertEquals("#test:place", restored.tag().getListTag("CanPlaceOn", StringTag.class).get(0).getValue());
        Assertions.assertEquals("#test:place", restored.tag().getListTag("CanDestroy", StringTag.class).get(0).getValue());

        sendTags(ClientboundPackets1_20_3.UPDATE_TAGS, "minecraft:block", 3);
        final AdventureModePredicate updated = rewriteItem().dataContainer().get(StructuredDataKey.CAN_PLACE_ON1_20_5);
        Assertions.assertArrayEquals(new int[]{3}, updated.predicates()[0].holderSet().ids());
    }

    @Test
    void testConfiguredBlockTag() throws Exception {
        sendTags(ClientboundConfigurationPackets1_20_3.UPDATE_TAGS, "minecraft:block", 1);
        sendTags(ClientboundPackets1_20_3.UPDATE_TAGS, "minecraft:block", 2);
        final AdventureModePredicate placed = rewriteItem().dataContainer().get(StructuredDataKey.CAN_PLACE_ON1_20_5);
        Assertions.assertEquals("test:place", placed.predicates()[0].holderSet().tagKey());
    }

    @Test
    void testRemovedBlockTag() throws Exception {
        sendTags(ClientboundConfigurationPackets1_20_3.UPDATE_TAGS, "minecraft:block", 1);
        sendTags(ClientboundPackets1_20_3.UPDATE_TAGS, "minecraft:item", 2);
        final AdventureModePredicate placed = rewriteItem().dataContainer().get(StructuredDataKey.CAN_PLACE_ON1_20_5);
        Assertions.assertEquals(0, placed.predicates().length);
    }

    private void sendTags(final PacketType type, final String registry, final int... ids) throws Exception {
        final PacketWrapper wrapper = PacketWrapper.create(type, connection);
        wrapper.write(Types.VAR_INT, 1);
        wrapper.write(Types.STRING, registry);
        wrapper.write(Types.VAR_INT, 1);
        wrapper.write(Types.STRING, "test:place");
        wrapper.write(Types.VAR_INT_ARRAY_PRIMITIVE, ids);
        wrapper.resetReader();
        protocol.transform(Direction.CLIENTBOUND, type.state(), wrapper);
    }

    private Item rewriteItem() {
        final CompoundTag tag = new CompoundTag();
        final ListTag<StringTag> predicates = new ListTag<>(StringTag.class);
        predicates.add(new StringTag("#test:place"));
        tag.put("CanPlaceOn", predicates);
        tag.put("CanDestroy", predicates.copy());
        return protocol.getItemRewriter().handleItemToClient(connection, new DataItem(1, (byte) 1, tag));
    }
}
