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

import com.google.common.base.Preconditions;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntArrayTag;
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.FullMappings;
import com.viaversion.viaversion.api.data.MappingData;
import com.viaversion.viaversion.api.data.Mappings;
import com.viaversion.viaversion.api.data.item.ItemHasher;
import com.viaversion.viaversion.api.minecraft.EitherHolder;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.data.StructuredData;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.HashedItem;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.data.FilterableComponent;
import com.viaversion.viaversion.api.minecraft.item.data.SuspiciousStewEffect;
import com.viaversion.viaversion.api.minecraft.item.data.WrittenBook;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.ClientboundPacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.ServerboundPacketType;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypesHolder;
import com.viaversion.viaversion.data.item.ItemHasherBase;
import com.viaversion.viaversion.data.item.OriginalHashedItem;
import com.viaversion.viaversion.util.Rewritable;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import java.util.List;
import java.util.Map;
import org.checkerframework.checker.nullness.qual.Nullable;

public class StructuredItemRewriter<C extends ClientboundPacketType, S extends ServerboundPacketType,
    T extends Protocol<C, ?, ?, S>> extends ItemRewriter<C, S, T> {

    public static final String MARKER_KEY = "VV|custom_data";
    protected static final String ORIGINAL_HASHES_KEY = "VV|original_hashes";

    public StructuredItemRewriter(final T protocol) {
        super(protocol);
    }

    /**
     * Rewrites an item to the client, including item hash tracking if necessary.
     *
     * @param connection user connection
     * @param item       item
     * @return the rewritten item, can be the same or a new object
     * @see #handleItemDataComponentsToClient(UserConnection, Item, StructuredDataContainer)
     * @see #handleItemToServer(UserConnection, Item)
     */
    @Override
    public Item handleItemToClient(final UserConnection connection, final Item item) {
        if (Item.isEmpty(item)) {
            return item;
        }

        removeServerBackupData(item);
        final ItemHasherBase itemHasher = itemHasher(connection); // get the original hashed item and store it later if there are any changes that could affect the data hashes
        final HashedItem originalHashedItem = hashItemIfNeeded(connection, item, itemHasher); // non-null if tracking is actually necessary here

        final StructuredDataContainer dataContainer = item.dataContainer();
        updateItemDataComponentTypeIds(dataContainer, true);

        // Save the inconvertible data before we start modifying the item
        final CompoundTag backupTag = new CompoundTag();
        backupInconvertibleData(connection, item, dataContainer, backupTag);
        if (!backupTag.isEmpty()) {
            saveTag(createCustomTag(item), backupTag, "backup");
        }

        final MappingData mappingData = protocol.getMappingData();
        if (mappingData != null && mappingData.getItemMappings() != null) {
            item.setIdentifier(mappingData.getNewItemId(item.identifier()));
        }

        handleRewritablesToClient(connection, dataContainer, itemHasher);
        handleItemDataComponentsToClient(connection, item, dataContainer);

        if (originalHashedItem != null) {
            storeOriginalHashedItemIfNeeded(connection, item, itemHasher, originalHashedItem); // has to be called AFTER all modifications - override handleItemDataComponentsToClient instead of this method if needed
        }
        return item;
    }

    /**
     * Hashes the given item if the hasher is not null, the item doesn't already have the original hashes.
     * If the original hashes are already present, it will only retreive them during the last clientbound / first clientbound protocol,
     * where it is restored during serverbound item packets before being passed along to the end.
     *
     * @param connection connection
     * @param item       pre-modiciation item
     * @param hasher     hasher
     * @return hashed item if the hasher is not null and the item has to be hashed for tracking in this specific protocol
     */
    protected @Nullable HashedItem hashItemIfNeeded(final UserConnection connection, final Item item, @Nullable final ItemHasherBase hasher) {
        // Hash the original item from open inventory data to be able to get it back out of serverbound hashed items
        if (hasher == null || !hasher.isProcessingClientboundInventoryPacket()) {
            return null;
        }

        final CompoundTag customData = item.dataContainer().get(StructuredDataKey.CUSTOM_DATA);
        final CompoundTag originalHashes = customData != null ? customData.getCompoundTag(ORIGINAL_HASHES_KEY) : null;
        if (originalHashes != null) {
            if (isFirstServerbound(connection)) {
                // Get the item that was originally saved when there was the first hash change to cache in this protocol,
                // so that it can be cached in the hasher
                final OriginalHashedItem backedUpItem = backedUpOriginalHashes(connection, originalHashes, item);
                if (backedUpItem != null) {
                    return backedUpItem;
                }
            } else if (backupProtocol(connection, originalHashes.getString("backup_tag")) != null) {
                // If the original has already been saved and this isn't the final clientbound protocol, no need to do anything else
                return null;
            }
            // Otherwise not written in this pipeline, e.g. by another instance behind a proxy
        }
        return hasher.toHashedItem(item, false);
    }

    /**
     * Stores the hashes of the original item in the custom_data of the transformed item.
     * <p>
     * During the first clientbound item handling, {@code original_hashes} is saved.
     * Only in the final protocol before reaching the client is the resulting custom_data hash cached,
     * to then be retrieved in the first serverbound protocol and passed through the rest.
     *
     * @param connection         connection
     * @param item               modified item to store the hash of
     * @param hasher             hasher
     * @param originalHashedItem pre-modification hashed item
     */
    protected void storeOriginalHashedItemIfNeeded(final UserConnection connection, final Item item, final ItemHasherBase hasher, final HashedItem originalHashedItem) {
        if (originalHashedItem == null || (originalHashedItem.dataHashesById().isEmpty() && originalHashedItem.removedDataIds().isEmpty())) {
            return;
        }

        if (originalHashedItem instanceof OriginalHashedItem restoredHashedItem) {
            // This is the final clientbound/first serverbound protocol; cache the previously stored original hashed item
            hasher.trackOriginalHashedItem(item.dataContainer().get(StructuredDataKey.CUSTOM_DATA), originalHashedItem, restoredHashedItem.backupTagName());
            return;
        }

        // Check if the hashed data is the same, this will also prevent unnecessary backups due to missing converters.
        // Map ids back so equality only checks for value changes, or type changes that aren't uniform
        final HashedItem hashedItem = hasher.toHashedItem(item, true);
        normalizeHashedItemToServer(hashedItem);
        if (hashedItem.dataHashesById().equals(originalHashedItem.dataHashesById()) && hashedItem.removedDataIds().equals(originalHashedItem.removedDataIds())) {
            return;
        }

        storeOriginalHashedItemInTag(connection, item, hasher, originalHashedItem);
    }

    protected void storeOriginalHashedItemInTag(final UserConnection connection, final Item item, final ItemHasherBase hasher, final HashedItem originalHashedItem) {
        // Always has to be AFTER any modification - Use the custom_data hash as a key to the original data (excluding amount, as that will simply be when copying).
        // This is much easier/cheaper than tracking via the full hashed item, as collisions are both acceptable and still unlikely.
        final CompoundTag originalHashes = new CompoundTag();
        originalHashes.putInt("id", originalHashedItem.identifier());
        originalHashes.putString("backup_tag", nbtTagName());
        for (final Int2IntMap.Entry entry : originalHashedItem.dataHashesById().int2IntEntrySet()) {
            originalHashes.putInt(Integer.toString(entry.getIntKey()), entry.getIntValue());
        }
        originalHashes.put("removed", new IntArrayTag(originalHashedItem.removedDataIds().toIntArray()));

        final CompoundTag customTag = createCustomTag(item);
        customTag.put(ORIGINAL_HASHES_KEY, originalHashes);

        if (isFirstServerbound(connection)) { // = the last clientbound protocol: actually cache it now to be retreived during serverbound packets
            hasher.trackOriginalHashedItem(customTag, originalHashedItem, nbtTagName());
        }
    }

    private void normalizeHashedItemToServer(final HashedItem item) {
        final MappingData mappingData = protocol.getMappingData();
        if (mappingData == null || Mappings.isIntIdIdentity(mappingData.getDataComponentSerializerMappings())) {
            return;
        }

        updateHashedItemDataComponentIds(item, mappingData.getDataComponentSerializerMappings().inverse());
    }

    protected void removeServerBackupData(final Item item) {
        final CompoundTag customData = item.dataContainer().get(StructuredDataKey.CUSTOM_DATA);
        if (customData != null) {
            // Backups of this protocol are removed before reaching the server, so the server should not send any
            final String tagName = nbtTagName();
            customData.keySet().removeIf(key -> key.startsWith(tagName) && key.startsWith("|", tagName.length()));
        }
    }

    protected boolean isFirstServerbound(final UserConnection connection) {
        // Only actually cache the original item once in the final clientbound/first serverbound protocol
        for (final Protocol<?, ?, ?, ?> protocol : connection.getProtocolInfo().getPipeline().pipes()) {
            if (!protocol.isBaseProtocol() && connection.getItemHasher(protocol) instanceof ItemHasherBase) {
                return protocol.getClass() == this.protocol.getClass();
            }
        }
        return false;
    }

    protected @Nullable OriginalHashedItem backedUpOriginalHashes(final UserConnection connection, final CompoundTag originalHashes, final Item item) {
        final IntTag idTag = originalHashes.getIntTag("id");
        final String backupTagName = originalHashes.getString("backup_tag");
        if (idTag == null || backupTagName == null) {
            return null;
        }

        // Only accept hashes written by a protocol of this pipeline
        final Protocol<?, ?, ?, ?> backupProtocol = backupProtocol(connection, backupTagName);
        final MappingData mappingData = backupProtocol != null ? backupProtocol.getMappingData() : null;
        final Mappings itemMappings = mappingData != null ? mappingData.getItemMappings() : null;
        final FullMappings dataComponentMappings = mappingData != null ? mappingData.getDataComponentSerializerMappings() : null;
        if (itemMappings == null || dataComponentMappings == null || idTag.asInt() < 0 || idTag.asInt() >= itemMappings.size()) {
            return null;
        }

        final int dataComponentTypes = dataComponentMappings.size();
        final OriginalHashedItem hashedItem = new OriginalHashedItem(idTag.asInt(), item.amount(), backupTagName);
        try {
            for (final Map.Entry<String, Tag> entry : originalHashes.entrySet()) {
                if (entry.getValue() instanceof IntTag hashTag) {
                    final String key = entry.getKey();
                    if (!key.equals("id")) {
                        final int id = Integer.parseInt(key);
                        if (id < 0 || id >= dataComponentTypes) {
                            return null;
                        }
                        hashedItem.dataHashesById().put(id, hashTag.asInt());
                    }
                }
            }
        } catch (final NumberFormatException e) {
            return null;
        }

        final IntArrayTag removedTag = originalHashes.getIntArrayTag("removed");
        if (removedTag != null) {
            for (final int id : removedTag.getValue()) {
                if (id < 0 || id >= dataComponentTypes) {
                    return null;
                }
                hashedItem.removedDataIds().add(id);
            }
        }
        return hashedItem;
    }

    private @Nullable Protocol<?, ?, ?, ?> backupProtocol(final UserConnection connection, @Nullable final String backupTagName) {
        if (backupTagName == null) {
            return null;
        }

        for (final Protocol<?, ?, ?, ?> protocol : connection.getProtocolInfo().getPipeline().pipes()) {
            if (!protocol.isBaseProtocol() && connection.getItemHasher(protocol) instanceof ItemHasherBase
                && protocol.getItemRewriter() != null && protocol.getItemRewriter().nbtTagName().equals(backupTagName)) {
                return protocol;
            }
        }
        return null;
    }

    @Override
    public Item handleItemToServer(UserConnection connection, Item item) {
        if (Item.isEmpty(item)) {
            return item;
        }

        final MappingData mappingData = protocol.getMappingData();
        if (mappingData != null && mappingData.getItemMappings() != null) {
            item.setIdentifier(mappingData.getOldItemId(item.identifier()));
        }

        // Handle rewritables first, then restore backup data, then the rest
        updateItemDataComponentTypeIds(item.dataContainer(), false);
        handleRewritablesToServer(connection, item.dataContainer());
        restoreBackupData(item);
        handleItemDataComponentsToServer(connection, item, item.dataContainer());
        return item;
    }

    protected void updateItemDataComponentTypeIds(final StructuredDataContainer container, final boolean mappedNames) {
        final MappingData mappingData = protocol.getMappingData();
        if (mappingData == null) {
            return;
        }

        FullMappings dataComponentMappings = mappingData.getDataComponentSerializerMappings();
        if (dataComponentMappings == null) {
            return;
        }

        if (!mappedNames) {
            dataComponentMappings = dataComponentMappings.inverse();
        }

        container.setIdLookup(protocol, mappedNames); // Necessary to be set before trying to add values to the container
        container.updateIds(protocol, dataComponentMappings::getNewId);
    }

    /**
     * This method is called last after changing the item identifier and data component type ids in clientbound item packets.
     * Always remember to call the super method.
     *
     * @param connection user connection
     * @param item       item to update
     * @param container  item data container
     */
    protected void handleItemDataComponentsToClient(final UserConnection connection, final Item item, final StructuredDataContainer container) {
        if (protocol.getComponentRewriter() != null) {
            updateTextComponent(connection, item, StructuredDataKey.ITEM_NAME, "item_name");
            updateTextComponent(connection, item, StructuredDataKey.CUSTOM_NAME, "custom_name");

            final Tag[] lore = container.get(StructuredDataKey.LORE);
            if (lore != null) {
                for (final Tag tag : lore) {
                    protocol.getComponentRewriter().processTag(connection, tag);
                }
            }

            final WrittenBook book = container.get(StructuredDataKey.WRITTEN_BOOK_CONTENT);
            if (book != null) {
                for (final FilterableComponent page : book.pages()) {
                    protocol.getComponentRewriter().processTag(connection, page.raw());
                    if (page.isFiltered()) {
                        protocol.getComponentRewriter().processTag(connection, page.filtered());
                    }
                }
            }
        }
        replaceAnnoyingKeys(container, protocol.types(), protocol.mappedTypes());
    }

    protected void handleItemDataComponentsToServer(final UserConnection connection, final Item item, final StructuredDataContainer container) {
        replaceAnnoyingKeys(container, protocol.mappedTypes(), protocol.types());
    }

    protected void handleRewritablesToClient(final UserConnection connection, final StructuredDataContainer container, @Nullable final ItemHasher itemHasher) {
        if (itemHasher == null || !itemHasher.isProcessingClientboundInventoryPacket()) {
            handleRewritables(connection, true, container, this::handleItemToClient);
            return;
        }

        // Don't track items inside items
        itemHasher.setProcessingClientboundInventoryPacket(false);
        try {
            handleRewritables(connection, true, container, this::handleItemToClient);
        } finally {
            itemHasher.setProcessingClientboundInventoryPacket(true);
        }
    }

    protected void handleRewritablesToServer(final UserConnection connection, final StructuredDataContainer container) {
        handleRewritables(connection, false, container, this::handleItemToServer);
    }

    // Casting around Rewritable and especially Holder gets ugly, but the only good alternative is to do everything manually
    @SuppressWarnings("unchecked")
    private void handleRewritables(UserConnection connection, boolean clientbound, StructuredDataContainer container, ItemHandler itemHandler) {
        for (final StructuredData<?> data : container.data().values()) {
            if (data.isEmpty()) {
                continue;
            }

            final Object value = data.value();
            if (value instanceof Item itemValue) {
                final StructuredData<Item> itemData = (StructuredData<Item>) data;
                itemData.setValue(itemHandler.rewrite(connection, itemValue));
            } else if (value instanceof Item[] items) {
                for (int i = 0; i < items.length; i++) {
                    items[i] = itemHandler.rewrite(connection, items[i]);
                }
            } else if (value instanceof Rewritable rewritable) {
                setDataUnchecked(data, rewritable.rewrite(connection, protocol, clientbound));
            } else if (value instanceof SuspiciousStewEffect[] effects) {
                setDataUnchecked(data, SuspiciousStewEffect.rewrite(effects, protocol, clientbound));
            } else if (value instanceof Holder<?> holder) {
                final StructuredData<Holder<?>> holderData = (StructuredData<Holder<?>>) data;
                if (holder.isDirect() && holder.value() instanceof Rewritable) {
                    holderData.setValue(updateHolderUnchecked(holder, connection, clientbound));
                }
            } else if (value instanceof EitherHolder<?> eitherHolder) {
                final StructuredData<EitherHolder<?>> holderData = (StructuredData<EitherHolder<?>>) data;
                if (eitherHolder.hasHolder() && eitherHolder.holder().isDirect() && eitherHolder.holder().value() instanceof Rewritable) {
                    holderData.setValue(EitherHolder.of(updateHolderUnchecked(eitherHolder.holder(), connection, clientbound)));
                }
            }
        }
    }

    private <V> void setDataUnchecked(final StructuredData<V> data, final Object value) {
        //noinspection unchecked
        data.setValue((V) value);
    }

    private <V> Holder<V> updateHolderUnchecked(final Holder<V> holder, final UserConnection connection, final boolean clientbound) {
        //noinspection unchecked
        return holder.updateValue(val -> val instanceof Rewritable rewritable ? (V) rewritable.rewrite(connection, protocol, clientbound) : val);
    }

    protected void updateTextComponent(final UserConnection connection, final Item item, final StructuredDataKey<Tag> key, final String backupKey) {
        final Tag name = item.dataContainer().get(key);
        // Skip primitive tags - processTag only handles compound and list tags
        if (!(name instanceof CompoundTag) && !(name instanceof ListTag)) {
            return;
        }

        final Tag originalName = name.copy();
        protocol.getComponentRewriter().processTag(connection, name);
        if (!name.equals(originalName)) {
            saveTag(createCustomTag(item), originalName, backupKey);
        }
    }

    protected void restoreBackupData(final Item item) {
        final StructuredDataContainer container = item.dataContainer();
        final CompoundTag customData = container.get(StructuredDataKey.CUSTOM_DATA);
        if (customData != null) {
            restoreBackupData(item, container, customData);
            removeCustomTag(container, customData);
        }
    }

    /**
     * Stores inconvertible data in a backup tag. Called before data component modification to the item.
     *
     * @param connection user connection
     * @param item       item to save data for
     * @param container  item data container
     */
    protected void backupInconvertibleData(final UserConnection connection, final Item item, final StructuredDataContainer container, final CompoundTag backupTag) {
    }

    /**
     * Restored inconvertible backup data from the item. Called after rewritables and before the remaining data component modification.
     *
     * @param item       item
     * @param container  item data container
     * @param customData custom data tag
     */
    protected void restoreBackupData(final Item item, final StructuredDataContainer container, final CompoundTag customData) {
        customData.remove(ORIGINAL_HASHES_KEY);

        // Remove custom name
        if (removeBackupTag(customData, "added_custom_name") != null) {
            container.remove(StructuredDataKey.CUSTOM_NAME);
            // Remove the others as well
        } else {
            final Tag customName = removeBackupTag(customData, "custom_name");
            if (customName != null) {
                container.set(StructuredDataKey.CUSTOM_NAME, customName);
            }
        }

        final Tag itemName = removeBackupTag(customData, "item_name");
        if (itemName != null) {
            container.set(StructuredDataKey.ITEM_NAME, itemName);
        }
    }

    protected CompoundTag createCustomTag(final Item item) {
        final StructuredDataContainer data = item.dataContainer();
        CompoundTag customData = data.get(StructuredDataKey.CUSTOM_DATA);
        if (customData == null) {
            customData = new CompoundTag();
            customData.putBoolean(MARKER_KEY, true);
            data.set(StructuredDataKey.CUSTOM_DATA, customData);
        }
        return customData;
    }

    protected void saveTag(final CompoundTag customData, final Tag tag, final String name) {
        final String backupName = nbtTagName(name);
        if (!customData.contains(backupName)) {
            customData.put(backupName, tag);
        }
    }

    protected @Nullable Tag removeBackupTag(final CompoundTag customData, final String tagName) {
        return customData.remove(nbtTagName(tagName));
    }

    protected void removeCustomTag(final StructuredDataContainer data, final CompoundTag customData) {
        // Only remove if we initially added it and only the marker is left
        if (customData.size() == 1 && customData.contains(MARKER_KEY)) {
            data.remove(StructuredDataKey.CUSTOM_DATA);
        }
    }

    protected void passthroughLengthPrefixedItem(final PacketWrapper wrapper) {
        final Item item = handleItemToServer(wrapper.user(), wrapper.read(protocol.mappedTypes().lengthPrefixedItem()));
        wrapper.write(protocol.types().lengthPrefixedItem(), item);
    }

    private void replaceAnnoyingKeys(final StructuredDataContainer container, final VersionedTypesHolder types, final VersionedTypesHolder mappedTypes) {
        final List<StructuredDataKey<?>> keys = types.structuredDataKeys().keys();
        final List<StructuredDataKey<?>> mappedKeys = mappedTypes.structuredDataKeys().keys();
        final int minSize = Math.min(keys.size(), mappedKeys.size());
        for (int i = 0; i < minSize; i++) {
            // Just assume they are index matched
            final StructuredDataKey<?> key = keys.get(i);
            final StructuredDataKey<?> mappedKey = mappedKeys.get(i);
            replaceKeyUnchecked(container, key, mappedKey);
            }
    }

    private static <T> void replaceKeyUnchecked(final StructuredDataContainer container, final StructuredDataKey<T> key, final StructuredDataKey<?> mappedKey) {
        Preconditions.checkArgument(key.type().getOutputClass() == mappedKey.type().getOutputClass(), "Type mismatch: %s vs %s", key, mappedKey);
        //noinspection unchecked
        container.replaceKey(key, (StructuredDataKey<T>) mappedKey);
    }

    @FunctionalInterface
    private interface ItemHandler {

        Item rewrite(UserConnection connection, Item item);
    }

    // -----------------------

    public void registerSetCreativeModeSlot1_21_5(S packetType) {
        protocol.registerServerbound(packetType, wrapper -> {
            if (!protocol.getEntityRewriter().tracker(wrapper.user()).canInstaBuild()) {
                // Mimic server/client behavior
                wrapper.cancel();
                return;
            }

            wrapper.passthrough(Types.SHORT); // Slot
            passthroughLengthPrefixedItem(wrapper);
        });
    }

    public void registerShowDialog(C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            final Holder<CompoundTag> holder = wrapper.passthrough(Types.TRUSTED_COMPOUND_TAG_HOLDER);
            if (holder.isDirect()) {
                protocol.getRegistryDataRewriter().updateDialog(wrapper.user(), holder.value());
            }
        });
    }

    public void registerShowDialogDirect(C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            final CompoundTag dialogTag = wrapper.passthrough(Types.TRUSTED_COMPOUND_TAG);
            protocol.getRegistryDataRewriter().updateDialog(wrapper.user(), dialogTag);
        });
    }
}
