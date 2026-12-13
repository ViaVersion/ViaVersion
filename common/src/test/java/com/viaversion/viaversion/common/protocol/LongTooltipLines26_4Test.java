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
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.HashedItem;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.minecraft.item.data.TooltipDisplay;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.common.PlatformTestBase;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.data.item.ItemHasherBase;
import com.viaversion.viaversion.protocol.ProtocolPipelineImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.BlockItemPacketRewriter26_4;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSortedSet;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 26.4 clients split long tooltip lines of items unless told otherwise, which breaks the layout of custom names and lore.
 * Inventory items are handled by the item rewriter, items in text hovers and dialogs by the component rewriter.
 */
public class LongTooltipLines26_4Test extends PlatformTestBase {

    private Protocol<?, ?, ?, ?> protocol;
    private UserConnectionImpl connection;

    @BeforeEach
    void setUp() {
        protocol = Via.getManager().getProtocolManager().getProtocol(Protocol26_3To26_4.class);
        connection = new UserConnectionImpl(new EmbeddedChannel(new ChannelInboundHandlerAdapter()));
        connection.getProtocolInfo().setProtocolVersion(ProtocolVersion.v26_4);
        connection.getProtocolInfo().setServerProtocolVersion(ProtocolVersion.v26_3);
        new ProtocolPipelineImpl(connection).add(protocol);
    }

    @Test
    void testCustomTextKeepsItsLines() {
        Assertions.assertFalse(displayToClient(withLore(serverItem())).splitLines());

        final StructuredItem named = serverItem();
        named.dataContainer().set(StructuredDataKey.CUSTOM_NAME, new StringTag("A name"));
        Assertions.assertFalse(displayToClient(named).splitLines());

        final StructuredItem itemName = serverItem();
        itemName.dataContainer().set(StructuredDataKey.ITEM_NAME, new StringTag("A name"));
        Assertions.assertFalse(displayToClient(itemName).splitLines());
    }

    @Test
    void testHiddenTooltipIsKept() {
        final StructuredItem hidden = withLore(serverItem());
        hidden.dataContainer().set(StructuredDataKey.TOOLTIP_DISPLAY1_21_5, new TooltipDisplay(true, new IntLinkedOpenHashSet()));
        final TooltipDisplay display = displayToClient(hidden);
        Assertions.assertTrue(display.hideTooltip());
        Assertions.assertFalse(display.splitLines());
    }

    @Test
    void testHiddenComponentsAreKept() {
        final StructuredItem item = withLore(serverItem());
        final IntSortedSet hidden = new IntLinkedOpenHashSet(new int[]{1, 5});
        item.dataContainer().set(StructuredDataKey.TOOLTIP_DISPLAY1_21_5, new TooltipDisplay(false, hidden));
        final Item clientItem = toClient(item);
        final TooltipDisplay display = clientItem.dataContainer().get(StructuredDataKey.TOOLTIP_DISPLAY26_4);
        Assertions.assertFalse(display.splitLines());
        Assertions.assertFalse(display.hideTooltip());
        Assertions.assertEquals(2, display.hiddenComponents().size());

        final Item serverItem = protocol.getItemRewriter().handleItemToServer(connection, clientItem);
        Assertions.assertEquals(hidden, serverItem.dataContainer().get(StructuredDataKey.TOOLTIP_DISPLAY1_21_5).hiddenComponents());
    }

    @Test
    void testRemovedToServer() {
        final Item clientItem = toClient(withLore(serverItem()));
        final Item serverItem = protocol.getItemRewriter().handleItemToServer(connection, clientItem);
        Assertions.assertFalse(serverItem.dataContainer().has(StructuredDataKey.TOOLTIP_DISPLAY1_21_5));
        Assertions.assertFalse(serverItem.dataContainer().has(StructuredDataKey.TOOLTIP_DISPLAY26_4));
        Assertions.assertFalse(serverItem.dataContainer().has(StructuredDataKey.CUSTOM_DATA));
        Assertions.assertTrue(serverItem.dataContainer().hasValue(StructuredDataKey.LORE));
    }

    @Test
    void testHashesMatchTheServer() {
        // A container click from a 26.4 client hashes the item as the client has it
        final ItemHasherBase itemHasher = connection.getItemHasher(Protocol26_3To26_4.class);
        final StructuredItem serverItem = withLore(serverItem());
        final HashedItem serverHashes = itemHasher.toHashedItem(serverItem.copy(), false);

        itemHasher.setProcessingClientboundInventoryPacket(true);
        final Item clientItem;
        try {
            clientItem = protocol.getItemRewriter().handleItemToClient(connection, serverItem);
        } finally {
            itemHasher.setProcessingClientboundInventoryPacket(false);
        }
        Assertions.assertFalse(clientItem.dataContainer().get(StructuredDataKey.TOOLTIP_DISPLAY26_4).splitLines());

        final HashedItem clientHashes = itemHasher.toHashedItem(clientItem, true);
        final HashedItem restored = protocol.getItemRewriter().handleHashedItem(connection, clientHashes);
        Assertions.assertEquals(serverHashes.dataHashesById(), restored.dataHashesById());
        Assertions.assertEquals(serverHashes.removedDataIds(), restored.removedDataIds());
    }

    @Test
    void testShowItemComponents() {
        final CompoundTag plain = new CompoundTag();
        plain.putInt("minecraft:damage", 1);
        BlockItemPacketRewriter26_4.keepLongTooltipLines(plain);
        Assertions.assertFalse(plain.contains("minecraft:tooltip_display"));

        final CompoundTag named = new CompoundTag();
        named.putString("minecraft:custom_name", "A name");
        BlockItemPacketRewriter26_4.keepLongTooltipLines(named);
        Assertions.assertFalse(named.getCompoundTag("minecraft:tooltip_display").getBoolean("split_lines", true));

        final CompoundTag existing = new CompoundTag();
        existing.putString("custom_name", "A name");
        final CompoundTag display = new CompoundTag();
        display.putBoolean("hide_tooltip", true);
        existing.put("tooltip_display", display);
        BlockItemPacketRewriter26_4.keepLongTooltipLines(existing);
        Assertions.assertFalse(display.getBoolean("split_lines", true));
        Assertions.assertTrue(display.getBoolean("hide_tooltip"));
        Assertions.assertFalse(existing.contains("minecraft:tooltip_display"));
    }

    @Test
    void testHoverEventItemKeepsItsLines() {
        // An item shown in chat, as plugins send it: the hover goes through the component rewriter, not the item rewriter
        final CompoundTag components = new CompoundTag();
        final ListTag<StringTag> lore = new ListTag<>(StringTag.class);
        lore.add(new StringTag("A lore line long enough to be wrapped at 170 pixels"));
        components.put("minecraft:lore", lore);
        final CompoundTag hover = new CompoundTag();
        hover.putString("action", "show_item");
        hover.putString("id", "minecraft:stick");
        hover.put("components", components);
        final CompoundTag text = new CompoundTag();
        text.putString("text", "[item]");
        text.put("hover_event", hover);

        protocol.getComponentRewriter().processTag(connection, text);

        final CompoundTag display = text.getCompoundTag("hover_event").getCompoundTag("components").getCompoundTag("minecraft:tooltip_display");
        Assertions.assertNotNull(display);
        Assertions.assertFalse(display.getBoolean("split_lines", true));
    }

    private StructuredItem withLore(final StructuredItem item) {
        item.dataContainer().set(StructuredDataKey.LORE, new Tag[]{new StringTag("A lore line long enough to be wrapped at 170 pixels")});
        return item;
    }

    private StructuredItem serverItem() {
        final int id = Protocol26_3To26_4.MAPPINGS.getFullItemMappings().id("stick");
        Assertions.assertNotEquals(-1, id);
        final StructuredItem item = new StructuredItem(id, 1);
        item.dataContainer().setIdLookup(protocol, false);
        return item;
    }

    private Item toClient(final Item item) {
        return protocol.getItemRewriter().handleItemToClient(connection, item);
    }

    private TooltipDisplay displayToClient(final Item item) {
        return toClient(item).dataContainer().get(StructuredDataKey.TOOLTIP_DISPLAY26_4);
    }
}
