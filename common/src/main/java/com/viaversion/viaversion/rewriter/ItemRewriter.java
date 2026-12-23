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
package com.viaversion.viaversion.rewriter;

import com.google.gson.JsonElement;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.FullMappings;
import com.viaversion.viaversion.api.data.MappingData;
import com.viaversion.viaversion.api.data.Mappings;
import com.viaversion.viaversion.api.data.item.ItemHasher;
import com.viaversion.viaversion.api.minecraft.item.HashedItem;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.ClientboundPacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.ServerboundPacketType;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandlers;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.rewriter.ComponentRewriter;
import com.viaversion.viaversion.api.rewriter.RewriterBase;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.item.ItemType1_20_5;
import com.viaversion.viaversion.api.type.types.version.VersionedTypesHolder;
import com.viaversion.viaversion.data.item.ItemHasherBase;
import com.viaversion.viaversion.data.item.OriginalHashedItem;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.util.Limit;
import com.viaversion.viaversion.util.Rewritable;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.function.Supplier;
import java.util.logging.Level;
import org.checkerframework.checker.nullness.qual.Nullable;

public class ItemRewriter<C extends ClientboundPacketType, S extends ServerboundPacketType,
    T extends Protocol<C, ?, ?, S>> extends RewriterBase<T> implements com.viaversion.viaversion.api.rewriter.ItemRewriter<T> {
    private final Type<Item> itemType;
    private final Type<Item> mappedItemType;
    private final Type<Item[]> itemArrayType;
    private final Type<Item[]> mappedItemArrayType;
    private final Type<Item> itemCostType;
    private final Type<Item> itemTemplateType;
    private final Type<Item> mappedItemTemplateType;
    private final Type<Item> mappedItemCostType;
    private final Type<Item> optionalItemCostType;
    private final Type<Item> mappedOptionalItemCostType;
    private final String nbtTagName;

    public ItemRewriter(T protocol) {
        super(protocol);
        this.nbtTagName = "VV|" + protocol.getClass().getSimpleName();
        final VersionedTypesHolder types = protocol.types();
        final VersionedTypesHolder mappedTypes = protocol.mappedTypes();
        this.itemType = types.item();
        this.itemArrayType = types.itemArray();
        this.mappedItemType = mappedTypes.item();
        this.mappedItemArrayType = mappedTypes.itemArray();
        this.itemTemplateType = types.itemTemplate();
        this.mappedItemTemplateType = mappedTypes.itemTemplate();
        this.itemCostType = types.itemCost();
        this.mappedItemCostType = mappedTypes.itemCost();
        this.optionalItemCostType = types.optionalItemCost();
        this.mappedOptionalItemCostType = mappedTypes.optionalItemCost();
    }

    public ItemRewriter(T protocol, Type<Item> itemType, Type<Item[]> itemArrayType, Type<Item> mappedItemType, Type<Item[]> mappedItemArrayType) {
        super(protocol);
        this.nbtTagName = "VV|" + protocol.getClass().getSimpleName();
        this.itemType = itemType;
        this.itemArrayType = itemArrayType;
        this.mappedItemType = mappedItemType;
        this.mappedItemArrayType = mappedItemArrayType;
        // Separate item template types were added in 26.1
        this.itemTemplateType = itemType;
        this.mappedItemTemplateType = mappedItemType;
        this.itemCostType = null;
        this.mappedItemCostType = null;
        this.optionalItemCostType = null;
        this.mappedOptionalItemCostType = null;
    }

    public ItemRewriter(T protocol, Type<Item> itemType, Type<Item[]> itemArrayType) {
        this(protocol, itemType, itemArrayType, itemType, itemArrayType);
    }

    @Override
    public @Nullable Item handleItemToClient(final UserConnection connection, @Nullable Item item) {
        if (item == null) return null;
        if (protocol.getMappingData() != null && !Mappings.isIntIdIdentity(protocol.getMappingData().getItemMappings())) {
            item.setIdentifier(protocol.getMappingData().getNewItemId(item.identifier()));
        }
        return item;
    }

    @Override
    public @Nullable Item handleItemToServer(final UserConnection connection, @Nullable Item item) {
        if (item == null) return null;
        if (protocol.getMappingData() != null && !Mappings.isIntIdIdentity(protocol.getMappingData().getItemMappings())) {
            item.setIdentifier(protocol.getMappingData().getOldItemId(item.identifier()));
        }
        return item;
    }

    @Override
    public HashedItem handleHashedItem(final UserConnection connection, final HashedItem item) {
        if (item instanceof OriginalHashedItem restoredItem) {
            // Pass through until we're at the original backup protocol.
            // This means it won't be correct every step of the way, but it will be once it reaches the target protocol
            return restoredItem.backupTagName().equals(nbtTagName()) ? restoredItem.asRegularItem() : item;
        }

        final MappingData mappingData = protocol.getMappingData();
        if (mappingData == null) {
            return item;
        }

        final FullMappings dataComponentMappings = mappingData.getDataComponentSerializerMappings();
        if (dataComponentMappings != null) {
            if (!dataComponentMappings.isIdentity()) {
                updateHashedItemDataComponentIds(item, dataComponentMappings.inverse());
            }

            final int customDataId = dataComponentMappings.id("custom_data");
            if (item.dataHashesById().containsKey(customDataId)) {
                // Use the original hashed item if we can find it in the cache
                final int customDataHash = item.dataHashesById().get(customDataId);
                final ItemHasherBase itemHasher = itemHasher(connection);
                final OriginalHashedItem originalHashedItem = itemHasher.originalHashedItem(customDataHash, item);
                if (originalHashedItem != null) {
                    return originalHashedItem.backupTagName().equals(nbtTagName()) ? originalHashedItem.asRegularItem() : originalHashedItem;
                }
            }
        }

        if (mappingData.getItemMappings() != null) {
            item.setIdentifier(mappingData.getOldItemId(item.identifier()));
        }
        return item;
    }

    public void registerSetContent(C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.UNSIGNED_BYTE); // Container id
            Item[] items = wrapper.passthroughAndMap(itemArrayType, mappedItemArrayType);
            for (int i = 0; i < items.length; i++) {
                items[i] = handleItemToClient(wrapper.user(), items[i]);
            }
        });
    }

    public void registerSetContent1_17_1(C packetType) {
        registerSetContent1_17_1(packetType, Types.UNSIGNED_BYTE);
    }

    public void registerSetContent1_21_2(C packetType) {
        registerSetContent1_17_1(packetType, Types.VAR_INT);
    }

    private void registerSetContent1_17_1(C packetType, Type<? extends Number> containerIdType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(containerIdType); // Container id
            wrapper.passthrough(Types.VAR_INT); // State id
            Item[] items = wrapper.passthroughAndMap(itemArrayType, mappedItemArrayType);
            for (int i = 0; i < items.length; i++) {
                items[i] = handleItemToClientAndTrackHash(wrapper.user(), items[i]);
            }

            passthroughClientboundItemAndTrackHash(wrapper);
        });
    }

    public void registerOpenScreen(C packetType) {
        if ((protocol.getMappingData() == null || Mappings.isIntIdIdentity(protocol.getMappingData().getMenuMappings()))
            && protocol.getComponentRewriter() == null) {
            return;
        }
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Container id

            int windowType = wrapper.read(Types.VAR_INT);
            if (protocol.getMappingData() != null && protocol.getMappingData().getMenuMappings() != null) {
                windowType = protocol.getMappingData().getMenuMappings().getNewId(windowType);
                if (windowType == -1) {
                    wrapper.cancel();
                    return;
                }
            }
            wrapper.write(Types.VAR_INT, windowType);

            if (protocol.getComponentRewriter() != null) {
                protocol.getComponentRewriter().passthroughAndProcess(wrapper);
            }
        });
    }

    public void registerSetSlot(C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.BYTE); // Container id
            wrapper.passthrough(Types.SHORT); // Slot id
            passthroughClientboundItem(wrapper);
        });
    }

    public void registerSetSlot1_17_1(C packetType) {
        registerSetSlot1_17_1(packetType, Types.BYTE);
    }

    public void registerSetSlot1_21_2(C packetType) {
        registerSetSlot1_17_1(packetType, Types.VAR_INT);
    }

    private void registerSetSlot1_17_1(C packetType, Type<? extends Number> containerIdType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(containerIdType); // Container id
            wrapper.passthrough(Types.VAR_INT); // State id
            wrapper.passthrough(Types.SHORT); // Slot id
            passthroughClientboundItemAndTrackHash(wrapper);
        });
    }

    // Sub 1.16
    public void registerSetEquippedItem(C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Entity ID
            wrapper.passthrough(Types.VAR_INT); // Slot ID
            passthroughClientboundItem(wrapper);
        });
    }

    // 1.16+
    public void registerSetEquipment(C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Entity ID

            byte slot;
            do {
                slot = wrapper.passthrough(Types.BYTE);
                // & 0x7F into an extra variable if slot is needed
                passthroughClientboundItem(wrapper);
            } while (slot < 0);
        });
    }

    public void registerSetCreativeModeSlot(S packetType) {
        protocol.registerServerbound(packetType, wrapper -> {
            wrapper.passthrough(Types.SHORT); // Slot
            wrapper.write(itemType, handleItemToServer(wrapper.user(), wrapper.read(mappedItemType)));
        });
    }

    public void registerSetCreativeModeSlot1_20_5(S packetType) {
        protocol.registerServerbound(packetType, wrapper -> {
            if (protocol.getEntityRewriter() != null && !protocol.getEntityRewriter().tracker(wrapper.user()).canInstaBuild()) {
                wrapper.cancel();
                return;
            }
            wrapper.passthrough(Types.SHORT); // Slot
            wrapper.write(itemType, handleItemToServer(wrapper.user(), wrapper.read(mappedItemType)));
        });
    }

    public void registerContainerClick(S packetType) {
        protocol.registerServerbound(packetType, wrapper -> {
            wrapper.passthrough(Types.BYTE); // Container ID
            wrapper.passthrough(Types.SHORT); // Slot
            wrapper.passthrough(Types.BYTE); // Button
            wrapper.passthrough(Types.SHORT); // Action number
            wrapper.passthrough(Types.VAR_INT); // Mode
            wrapper.write(itemType, handleItemToServer(wrapper.user(), wrapper.read(mappedItemType)));
        });
    }

    public void registerContainerClick1_17_1(S packetType) {
        registerContainerClick1_17_1(packetType, Types.BYTE);
    }

    public void registerContainerClick1_21_2(S packetType) {
        registerContainerClick1_17_1(packetType, Types.VAR_INT);
    }

    public void registerContainerClick1_17_1(S packetType, Type<? extends Number> containerIdType) {
        protocol.registerServerbound(packetType, wrapper -> {
            wrapper.passthrough(containerIdType); // Container id
            if (ignore1_20_5ClickItems(wrapper, itemType, itemType instanceof ItemType1_20_5 ? StructuredItem::empty : () -> null)) {
                return;
            }

            wrapper.passthrough(Types.VAR_INT); // State id
            wrapper.passthrough(Types.SHORT); // Slot
            wrapper.passthrough(Types.BYTE); // Button
            wrapper.passthrough(Types.VAR_INT); // Mode

            // Affected items
            final int length = Limit.max(wrapper.passthrough(Types.VAR_INT), 128);
            for (int i = 0; i < length; i++) {
                wrapper.passthrough(Types.SHORT); // Slot
                wrapper.write(itemType, handleItemToServer(wrapper.user(), wrapper.read(mappedItemType)));
            }

            // Carried item
            wrapper.write(itemType, handleItemToServer(wrapper.user(), wrapper.read(mappedItemType)));
        });
    }

    /**
     * Drops the item data of container clicks sent by 1.20.5-1.21.4 clients without reading it,
     * so the click still goes through, but the server resyncs the whole container afterwards.
     * <p>
     * Has to be called right after the container id has been handled.
     * If this returns true, the packet is already in a fully read state.
     *
     * @param wrapper          container click packet wrapper
     * @param carriedItemType  type of the carried item in the written packet
     * @param emptyCarriedItem supplier of an empty carried item for the given type
     * @param <T>              carried item type
     * @return true if the item data has been dropped
     */
    public static <T> boolean ignore1_20_5ClickItems(final PacketWrapper wrapper, final Type<T> carriedItemType, final Supplier<@Nullable T> emptyCarriedItem) {
        if (!shouldIgnore1_20_5ClickItems(wrapper.user())) {
            return false;
        }

        // Replace the state ID with an invalid one. The server only ever uses positive numbers in the short range
        wrapper.read(Types.VAR_INT);
        wrapper.write(Types.VAR_INT, -1);

        wrapper.passthrough(Types.SHORT); // Slot
        wrapper.passthrough(Types.BYTE); // Button
        wrapper.passthrough(Types.VAR_INT); // Mode

        // Clear all the items
        wrapper.clearInputBuffer();
        wrapper.write(Types.VAR_INT, 0); // Changed slots
        wrapper.write(carriedItemType, emptyCarriedItem.get()); // Carried item
        return true;
    }

    public static boolean shouldIgnore1_20_5ClickItems(final UserConnection connection) {
        return Via.getConfig().ignore1_20_5To1_21_4ClickItems()
            && connection.getProtocolInfo().protocolVersion().betweenInclusive(ProtocolVersion.v1_20_5, ProtocolVersion.v1_21_4);
    }

    public void registerContainerClick1_21_5(S packetType) {
        protocol.registerServerbound(packetType, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Container id
            wrapper.passthrough(Types.VAR_INT); // State id
            wrapper.passthrough(Types.SHORT); // Slot
            wrapper.passthrough(Types.BYTE); // Button
            wrapper.passthrough(Types.VAR_INT); // Mode
            final int affectedItems = Limit.max(wrapper.passthrough(Types.VAR_INT), 128);
            for (int i = 0; i < affectedItems; i++) {
                wrapper.passthrough(Types.SHORT); // Slot
                passthroughHashedItem(wrapper);
            }
            passthroughHashedItem(wrapper); // Carried item
        });
    }

    public void registerSetPlayerInventory(C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Slot
            passthroughClientboundItemAndTrackHash(wrapper);
        });
    }

    public void registerCooldown(C packetType) {
        if (protocol.getMappingData() == null || Mappings.isIntIdIdentity(protocol.getMappingData().getItemMappings())) {
            return;
        }
        protocol.registerClientbound(packetType, wrapper -> {
            int itemId = wrapper.read(Types.VAR_INT);
            wrapper.write(Types.VAR_INT, protocol.getMappingData().getNewItemId(itemId));
        });
    }

    public void registerCooldown1_21_2(C packetType) {
        if (protocol.getMappingData() == null || Mappings.isFullIdentity(protocol.getMappingData().getFullItemMappings())) {
            return;
        }
        protocol.registerClientbound(packetType, wrapper -> {
            String itemIdentifier = wrapper.read(Types.STRING);
            if (itemIdentifier != null) {
                itemIdentifier = Rewritable.mappedIdentifier(protocol.getMappingData().getFullItemMappings(), itemIdentifier);
            }
            wrapper.write(Types.STRING, itemIdentifier);
        });
    }

    public void registerCustomPayloadTradeList(C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            if (wrapper.passthrough(Types.STRING).equals("MC|TrList")) {
                PacketHandlers.softFailing(wrapper, this::handleTradeList);
            }
        });
    }

    public void registerCustomPayloadTradeList(C packetType, String channel) {
        protocol.registerClientbound(packetType, wrapper -> {
            if (Key.namespaced(wrapper.passthrough(Types.STRING)).equals(channel)) {
                PacketHandlers.softFailing(wrapper, this::handleTradeList);
            }
        });
    }

    public void handleTradeList(final PacketWrapper wrapper) {
        wrapper.passthrough(Types.INT); // Window ID

        final int size = wrapper.passthrough(Types.UNSIGNED_BYTE);
        for (int i = 0; i < size; i++) {
            passthroughClientboundItem(wrapper); // Input Item
            passthroughClientboundItem(wrapper); // Output Item

            if (wrapper.passthrough(Types.BOOLEAN)) {
                passthroughClientboundItem(wrapper); // Second Item
            }

            wrapper.passthrough(Types.BOOLEAN); // Trade disabled
            wrapper.passthrough(Types.INT); // Number of tools uses
            wrapper.passthrough(Types.INT); // Maximum number of trade uses
        }
    }


    public void registerMerchantOffers1_14_4(C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.VAR_INT);
            int size = wrapper.passthrough(Types.UNSIGNED_BYTE);
            for (int i = 0; i < size; i++) {
                passthroughClientboundItem(wrapper); // Input
                passthroughClientboundItem(wrapper); // Output

                if (wrapper.passthrough(Types.BOOLEAN)) { // Has second item
                    passthroughClientboundItem(wrapper); // Second item
                }

                wrapper.passthrough(Types.BOOLEAN); // Trade disabled
                wrapper.passthrough(Types.INT); // Number of tools uses
                wrapper.passthrough(Types.INT); // Maximum number of trade uses

                wrapper.passthrough(Types.INT); // XP
                wrapper.passthrough(Types.INT); // Special price
                wrapper.passthrough(Types.FLOAT); // Price multiplier
                wrapper.passthrough(Types.INT); // Demand
            }
            //...
        });
    }

    public void registerMerchantOffers1_19(C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Container id
            int size = wrapper.passthrough(Types.VAR_INT);
            for (int i = 0; i < size; i++) {
                passthroughClientboundItem(wrapper); // Input
                passthroughClientboundItem(wrapper); // Output
                passthroughClientboundItem(wrapper); // Second item

                wrapper.passthrough(Types.BOOLEAN); // Trade disabled
                wrapper.passthrough(Types.INT); // Number of tools uses
                wrapper.passthrough(Types.INT); // Maximum number of trade uses

                wrapper.passthrough(Types.INT); // XP
                wrapper.passthrough(Types.INT); // Special price
                wrapper.passthrough(Types.FLOAT); // Price multiplier
                wrapper.passthrough(Types.INT); // Demand
            }
        });
    }

    // Hopefully the item cost weirdness is temporary
    public void registerMerchantOffers1_20_5(final C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Container id
            int size = wrapper.passthrough(Types.VAR_INT);
            for (int i = 0; i < size; i++) {
                final Item input = wrapper.read(itemCostType);
                wrapper.write(mappedItemCostType, handleItemToClientAndTrackHash(wrapper.user(), input));

                passthroughClientboundItem(wrapper); // Result

                Item secondInput = wrapper.read(optionalItemCostType);
                if (secondInput != null) {
                    handleItemToClientAndTrackHash(wrapper.user(), secondInput);
                }
                wrapper.write(mappedOptionalItemCostType, secondInput);

                wrapper.passthrough(Types.BOOLEAN); // Out of stock
                wrapper.passthrough(Types.INT); // Number of trade uses
                wrapper.passthrough(Types.INT); // Maximum number of trade uses

                wrapper.passthrough(Types.INT); // XP
                wrapper.passthrough(Types.INT); // Special price
                wrapper.passthrough(Types.FLOAT); // Price multiplier
                wrapper.passthrough(Types.INT); // Demand
            }
        });
    }

    public void registerAdvancements(C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.BOOLEAN); // Reset/clear
            int size = wrapper.passthrough(Types.VAR_INT); // Mapping size
            for (int i = 0; i < size; i++) {
                wrapper.passthrough(Types.STRING); // Identifier
                wrapper.passthrough(Types.OPTIONAL_STRING); // Parent

                // Display data
                if (wrapper.passthrough(Types.BOOLEAN)) {
                    final JsonElement title = wrapper.passthrough(Types.COMPONENT); // Title
                    final JsonElement description = wrapper.passthrough(Types.COMPONENT); // Description
                    final ComponentRewriter componentRewriter = protocol.getComponentRewriter();
                    if (componentRewriter != null) {
                        componentRewriter.processText(wrapper.user(), title);
                        componentRewriter.processText(wrapper.user(), description);
                    }

                    passthroughClientboundItem(wrapper); // Icon
                    wrapper.passthrough(Types.VAR_INT); // Frame type
                    int flags = wrapper.passthrough(Types.INT); // Flags
                    if ((flags & 1) != 0) {
                        wrapper.passthrough(Types.STRING); // Background texture
                    }
                    wrapper.passthrough(Types.FLOAT); // X
                    wrapper.passthrough(Types.FLOAT); // Y
                }

                wrapper.passthrough(Types.STRING_ARRAY); // Criteria

                int arrayLength = wrapper.passthrough(Types.VAR_INT);
                for (int array = 0; array < arrayLength; array++) {
                    wrapper.passthrough(Types.STRING_ARRAY); // String array
                }
            }
        });
    }

    public void registerAdvancements1_20_3(C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.BOOLEAN); // Reset/clear
            int size = wrapper.passthrough(Types.VAR_INT); // Mapping size
            for (int i = 0; i < size; i++) {
                wrapper.passthrough(Types.STRING); // Identifier
                wrapper.passthrough(Types.OPTIONAL_STRING); // Parent

                // Display data
                if (wrapper.passthrough(Types.BOOLEAN)) {
                    passthroughAdvancementDisplayData(wrapper);
                    wrapper.passthrough(Types.FLOAT); // X
                    wrapper.passthrough(Types.FLOAT); // Y
                }

                int requirements = wrapper.passthrough(Types.VAR_INT);
                for (int array = 0; array < requirements; array++) {
                    wrapper.passthrough(Types.STRING_ARRAY);
                }

                wrapper.passthrough(Types.BOOLEAN); // Send telemetry
            }
        });
    }

    public void registerAdvancements26_3(final C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.BOOLEAN); // Reset/clear
            final int size = wrapper.passthrough(Types.VAR_INT);
            for (int i = 0; i < size; i++) {
                wrapper.passthrough(Types.STRING); // Identifier
                wrapper.passthrough(Types.OPTIONAL_STRING); // Parent

                // Display data
                if (wrapper.passthrough(Types.BOOLEAN)) {
                    passthroughAdvancementDisplayData(wrapper);
                }

                final int requirements = wrapper.passthrough(Types.VAR_INT);
                for (int array = 0; array < requirements; array++) {
                    wrapper.passthrough(Types.STRING_ARRAY);
                }

                wrapper.passthrough(Types.BOOLEAN); // Send telemetry

                wrapper.passthrough(Types.FLOAT); // X
                wrapper.passthrough(Types.FLOAT); // Y
            }
        });
    }

    private void passthroughAdvancementDisplayData(final PacketWrapper wrapper) {
        final Tag title = wrapper.passthrough(Types.TRUSTED_TAG);
        final Tag description = wrapper.passthrough(Types.TRUSTED_TAG);
        final ComponentRewriter componentRewriter = protocol.getComponentRewriter();
        if (componentRewriter != null) {
            componentRewriter.processTag(wrapper.user(), title);
            componentRewriter.processTag(wrapper.user(), description);
        }

        passthroughClientboundItemTemplate(wrapper); // Icon
        wrapper.passthrough(Types.VAR_INT); // Frame type
        final int flags = wrapper.passthrough(Types.INT); // Flags
        if ((flags & 1) != 0) {
            wrapper.passthrough(Types.STRING); // Background texture
        }
    }

    public void registerSetCursorItem(C packetType) {
        protocol.registerClientbound(packetType, this::passthroughClientboundItemAndTrackHash);
    }

    // Pre 1.21 for enchantments
    public void registerContainerSetData(C packetType) {
        if (protocol.getMappingData() == null || Mappings.isIntIdIdentity(protocol.getMappingData().getEnchantmentMappings())) {
            return;
        }
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.UNSIGNED_BYTE); // Container id

            short property = wrapper.passthrough(Types.SHORT);
            if (property >= 4 && property <= 6) { // Enchantment id
                short enchantmentId = (short) protocol.getMappingData().getEnchantmentMappings().getNewId(wrapper.read(Types.SHORT));
                wrapper.write(Types.SHORT, enchantmentId);
            }
        });
    }

    protected @Nullable Item handleItemToClientAndTrackHash(final UserConnection connection, @Nullable Item item) {
        final ItemHasher itemHasher = itemHasher(connection);
        if (itemHasher == null) {
            return handleItemToClient(connection, item);
        }

        itemHasher.setProcessingClientboundInventoryPacket(true);
        try {
            return this.handleItemToClient(connection, item);
        } finally {
            itemHasher.setProcessingClientboundInventoryPacket(false);
        }
    }

    protected void passthroughClientboundItemAndTrackHash(final PacketWrapper wrapper) {
        final ItemHasher itemHasher = itemHasher(wrapper.user());
        if (itemHasher == null) {
            passthroughClientboundItem(wrapper);
            return;
        }

        itemHasher.setProcessingClientboundInventoryPacket(true);
        try {
            this.passthroughClientboundItem(wrapper);
        } finally {
            itemHasher.setProcessingClientboundInventoryPacket(false);
        }
    }

    protected void passthroughClientboundItem(final PacketWrapper wrapper) {
        final Item item = handleItemToClient(wrapper.user(), wrapper.read(itemType));
        wrapper.write(mappedItemType, item);
    }

    protected void passthroughClientboundItemTemplate(final PacketWrapper wrapper) {
        // Uses the regular item type pre 26.1
        final Item item = handleItemToClient(wrapper.user(), wrapper.read(itemTemplateType()));
        wrapper.write(mappedItemTemplateType(), item);
    }

    protected void passthroughHashedItem(final PacketWrapper wrapper) {
        final HashedItem item = handleHashedItem(wrapper.user(), wrapper.read(Types.HASHED_ITEM));
        wrapper.write(Types.HASHED_ITEM, item);
    }

    protected <T extends ItemHasher> @Nullable T itemHasher(final UserConnection connection) {
        return connection.getItemHasher(protocol);
    }

    protected void updateHashedItemDataComponentIds(final HashedItem item, final FullMappings mappings) {
        // Do the whole extra dance to avoid unnecessary allocation, though it's required to avoid collisions of mapped and unmapped ids
        final Int2IntMap addedData = item.dataHashesById();
        if (!addedData.isEmpty() && hasChangedIds(addedData.keySet(), mappings)) {
            final int[] ids = new int[addedData.size()];
            final int[] hashes = new int[ids.length];
            int i = 0;
            for (final Int2IntMap.Entry entry : addedData.int2IntEntrySet()) {
                ids[i] = entry.getIntKey();
                hashes[i++] = entry.getIntValue();
            }

            addedData.clear();
            for (i = 0; i < ids.length; i++) {
                final int mappedId = mappings.getNewId(ids[i]);
                if (mappedId != -1) {
                    addedData.put(mappedId, hashes[i]);
                }
            }
        }

        final IntSet removedData = item.removedDataIds();
        if (!removedData.isEmpty() && hasChangedIds(removedData, mappings)) {
            final int[] ids = removedData.toIntArray();
            removedData.clear();
            for (final int id : ids) {
                final int mappedId = mappings.getNewId(id);
                if (mappedId != -1) {
                    removedData.add(mappedId);
                }
            }
        }
    }

    private boolean hasChangedIds(final IntSet ids, final FullMappings mappings) {
        final IntIterator iterator = ids.iterator();
        while (iterator.hasNext()) {
            final int id = iterator.nextInt();
            if (mappings.getNewId(id) != id) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Type<Item> itemType() {
        return itemType;
    }

    @Override
    public Type<Item[]> itemArrayType() {
        return itemArrayType;
    }

    @Override
    public Type<Item> mappedItemType() {
        return mappedItemType;
    }

    @Override
    public Type<Item[]> mappedItemArrayType() {
        return mappedItemArrayType;
    }

    @Override
    public Type<Item> itemTemplateType() {
        return itemTemplateType;
    }

    @Override
    public Type<Item> mappedItemTemplateType() {
        return mappedItemTemplateType;
    }

    @Override
    public String nbtTagName() {
        return nbtTagName;
    }
}
