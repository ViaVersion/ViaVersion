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
package com.viaversion.viaversion.protocols.v1_21to1_21_2.rewriter;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.viaversion.nbt.tag.ByteTag;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.IntArrayTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.FullMappings;
import com.viaversion.viaversion.api.data.MappingData;
import com.viaversion.viaversion.api.data.Mappings;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.ChunkPosition;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.HolderSet;
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.minecraft.SoundEvent;
import com.viaversion.viaversion.api.minecraft.blockentity.BlockEntity;
import com.viaversion.viaversion.api.minecraft.chunks.Chunk;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.minecraft.item.data.consumable.ApplyStatusEffects;
import com.viaversion.viaversion.api.minecraft.item.data.consumable.Consumable1_21_2;
import com.viaversion.viaversion.api.minecraft.item.data.DamageResistant1_21_2;
import com.viaversion.viaversion.api.minecraft.item.data.Enchantments;
import com.viaversion.viaversion.api.minecraft.item.data.FoodProperties1_20_5;
import com.viaversion.viaversion.api.minecraft.item.data.FoodProperties1_21_2;
import com.viaversion.viaversion.api.minecraft.item.data.Instrument1_20_5;
import com.viaversion.viaversion.api.minecraft.item.data.Instrument1_21_2;
import com.viaversion.viaversion.api.minecraft.item.data.LockCode;
import com.viaversion.viaversion.api.minecraft.item.data.PotionEffect;
import com.viaversion.viaversion.api.minecraft.item.data.consumable.ConsumeEffect;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocols.v1_20_5to1_21.packet.ClientboundPacket1_21;
import com.viaversion.viaversion.protocols.v1_20_5to1_21.packet.ClientboundPackets1_21;
import com.viaversion.viaversion.protocols.v1_21to1_21_2.Protocol1_21To1_21_2;
import com.viaversion.viaversion.protocols.v1_21to1_21_2.packet.ClientboundPackets1_21_2;
import com.viaversion.viaversion.protocols.v1_21to1_21_2.packet.ServerboundPacket1_21_2;
import com.viaversion.viaversion.protocols.v1_21to1_21_2.packet.ServerboundPackets1_21_2;
import com.viaversion.viaversion.protocols.v1_21to1_21_2.storage.ChunkLoadTracker;
import com.viaversion.viaversion.protocols.v1_21to1_21_2.storage.LastExplosionPowerStorage;
import com.viaversion.viaversion.protocols.v1_21to1_21_2.storage.ProtocolStorables1_21_2;
import com.viaversion.viaversion.rewriter.StructuredItemRewriter;
import com.viaversion.viaversion.util.ComponentUtil;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.util.Limit;
import com.viaversion.viaversion.util.TagUtil;
import com.viaversion.viaversion.util.Unit;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public final class BlockItemPacketRewriter1_21_2 extends StructuredItemRewriter<ClientboundPacket1_21, ServerboundPacket1_21_2, Protocol1_21To1_21_2> {

    private static final int RECIPE_NOTIFICATION_FLAG = 1 << 0;
    private static final int RECIPE_HIGHLIGHT_FLAG = 1 << 1;
    private static final int RECIPE_INIT = 0;
    private static final int RECIPE_ADD = 1;
    private static final int RECIPE_REMOVE = 2;

    public BlockItemPacketRewriter1_21_2(final Protocol1_21To1_21_2 protocol) {
        super(protocol);
    }

    @Override
    public void registerPackets() {
        protocol.replaceClientbound(ClientboundPackets1_21.COOLDOWN, wrapper -> {
            final MappingData mappingData = protocol.getMappingData();
            final int itemId = wrapper.read(Types.VAR_INT);
            final int mappedItemId = mappingData.getNewItemId(itemId);
            wrapper.write(Types.STRING, mappingData.getFullItemMappings().mappedIdentifier(mappedItemId));
        });

        protocol.replaceClientbound(ClientboundPackets1_21.CONTAINER_SET_CONTENT, wrapper -> {
            unsignedByteToVarInt(wrapper);
            wrapper.passthrough(Types.VAR_INT); // State id
            final Item[] items = wrapper.read(itemArrayType());
            wrapper.write(mappedItemArrayType(), items);
            for (int i = 0; i < items.length; i++) {
                items[i] = handleItemToClient(wrapper.user(), items[i]);
            }
            passthroughClientboundItem(wrapper);
        });
        protocol.replaceClientbound(ClientboundPackets1_21.CONTAINER_SET_SLOT, wrapper -> {
            byteToVarInt(wrapper);
            final int containerId = wrapper.get(Types.VAR_INT, 0);
            if (containerId == -1) { // cursor item
                wrapper.setPacketType(ClientboundPackets1_21_2.SET_CURSOR_ITEM);
                wrapper.resetReader();
                wrapper.read(Types.VAR_INT); // container id
                wrapper.read(Types.VAR_INT); // State id
                wrapper.read(Types.SHORT); // Slot id
            } else if (containerId == -2) { // cursor item
                wrapper.setPacketType(ClientboundPackets1_21_2.SET_PLAYER_INVENTORY);
                wrapper.resetReader();
                wrapper.read(Types.VAR_INT); // container id
                wrapper.read(Types.VAR_INT); // State id
                wrapper.write(Types.VAR_INT, (int) wrapper.read(Types.SHORT)); // Slot id
            } else {
                wrapper.passthrough(Types.VAR_INT); // State id
                wrapper.passthrough(Types.SHORT); // Slot id
            }
            passthroughClientboundItem(wrapper);
        });
        protocol.registerClientbound(ClientboundPackets1_21.CONTAINER_CLOSE, this::unsignedByteToVarInt);
        protocol.registerClientbound(ClientboundPackets1_21.CONTAINER_SET_DATA, this::unsignedByteToVarInt);
        protocol.registerClientbound(ClientboundPackets1_21.HORSE_SCREEN_OPEN, this::unsignedByteToVarInt);
        protocol.registerClientbound(ClientboundPackets1_21.SET_CARRIED_ITEM, ClientboundPackets1_21_2.SET_HELD_SLOT);
        protocol.registerServerbound(ServerboundPackets1_21_2.CONTAINER_CLOSE, this::varIntToByte);
        protocol.replaceServerbound(ServerboundPackets1_21_2.CONTAINER_CLICK, wrapper -> {
            varIntToByte(wrapper);
            if (ignore1_20_5ClickItems(wrapper, itemType(), StructuredItem::empty)) {
                return;
            }

            wrapper.passthrough(Types.VAR_INT); // State id
            wrapper.passthrough(Types.SHORT); // Slot
            wrapper.passthrough(Types.BYTE); // Button
            wrapper.passthrough(Types.VAR_INT); // Mode
            final int length = Limit.max(wrapper.passthrough(Types.VAR_INT), 128);
            for (int i = 0; i < length; i++) {
                wrapper.passthrough(Types.SHORT); // Slot
                wrapper.write(itemType(), handleItemToServer(wrapper.user(), wrapper.read(mappedItemType())));
            }
            wrapper.write(itemType(), handleItemToServer(wrapper.user(), wrapper.read(mappedItemType())));
        });
        protocol.registerClientbound(ClientboundPackets1_21.PLACE_GHOST_RECIPE, wrapper -> {
            this.byteToVarInt(wrapper);

            final String recipeKey = wrapper.read(Types.STRING);
            final RecipeRewriter1_21_2.Recipe recipe = wrapper.user().get(RecipeRewriter1_21_2.class).recipe(recipeKey);
            if (recipe == null) {
                wrapper.cancel();
                return;
            }

            wrapper.write(Types.VAR_INT, recipe.recipeDisplayId());
            recipe.writeRecipeDisplay(wrapper);
        });
        protocol.registerServerbound(ServerboundPackets1_21_2.PLACE_RECIPE, wrapper -> {
            this.varIntToByte(wrapper);
            convertServerboundRecipeDisplayId(wrapper);
        });
        protocol.registerServerbound(ServerboundPackets1_21_2.RECIPE_BOOK_SEEN_RECIPE, this::convertServerboundRecipeDisplayId);

        protocol.registerServerbound(ServerboundPackets1_21_2.USE_ITEM_ON, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Hand
            wrapper.passthrough(Types.BLOCK_POSITION1_14); // Block position
            wrapper.passthrough(Types.VAR_INT); // Direction
            wrapper.passthrough(Types.FLOAT); // X
            wrapper.passthrough(Types.FLOAT); // Y
            wrapper.passthrough(Types.FLOAT); // Z
            wrapper.passthrough(Types.BOOLEAN); // Inside
            wrapper.read(Types.BOOLEAN); // World border hit
        });

        protocol.replaceClientbound(ClientboundPackets1_21.EXPLODE, wrapper -> {
            final int centerX = (int) Math.floor(wrapper.passthrough(Types.DOUBLE)); // Center X
            final int centerY = (int) Math.floor(wrapper.passthrough(Types.DOUBLE)); // Center Y
            final int centerZ = (int) Math.floor(wrapper.passthrough(Types.DOUBLE)); // Center Z

            final float power = wrapper.read(Types.FLOAT); // Power
            final List<BlockPosition> affectedBlocks = new ArrayList<>();
            final int blocks = wrapper.read(Types.VAR_INT);
            for (int i = 0; i < blocks; i++) {
                final int x = centerX + wrapper.read(Types.BYTE); // Relative X
                final int y = centerY + wrapper.read(Types.BYTE); // Relative Y
                final int z = centerZ + wrapper.read(Types.BYTE); // Relative Z
                affectedBlocks.add(new BlockPosition(x, y, z));
            }

            final ProtocolStorables1_21_2 storables = wrapper.user().storables(protocol);
            final LastExplosionPowerStorage lastExplosionPowerStorage = storables.lastExplosionPowerStorage();
            if (lastExplosionPowerStorage != null) {
                lastExplosionPowerStorage.setPower(power);
                lastExplosionPowerStorage.setAffectedBlocks(affectedBlocks.size());
            }

            final float knockbackX = wrapper.read(Types.FLOAT);
            final float knockbackY = wrapper.read(Types.FLOAT);
            final float knockbackZ = wrapper.read(Types.FLOAT);
            if (knockbackX != 0 || knockbackY != 0 || knockbackZ != 0) {
                wrapper.write(Types.BOOLEAN, true);
                wrapper.write(Types.DOUBLE, (double) knockbackX);
                wrapper.write(Types.DOUBLE, (double) knockbackY);
                wrapper.write(Types.DOUBLE, (double) knockbackZ);
            } else {
                wrapper.write(Types.BOOLEAN, false);
            }

            final int blockInteractionMode = wrapper.read(Types.VAR_INT);
            if (blockInteractionMode == 1 || blockInteractionMode == 2) {
                for (final BlockPosition affectedBlock : affectedBlocks) {
                    final PacketWrapper blockUpdate = PacketWrapper.create(ClientboundPackets1_21_2.BLOCK_UPDATE, wrapper.user());
                    blockUpdate.write(Types.BLOCK_POSITION1_14, affectedBlock); // position
                    blockUpdate.write(Types.VAR_INT, 0); // block state
                    blockUpdate.send(Protocol1_21To1_21_2.class);
                }
            }

            final Particle smallExplosionParticle = wrapper.read(VersionedTypes.V1_21.particle);
            final Particle largeExplosionParticle = wrapper.read(VersionedTypes.V1_21.particle);
            if (power >= 2.0F && blockInteractionMode != 0) {
                protocol.getParticleRewriter().rewriteParticle(wrapper.user(), largeExplosionParticle);
                wrapper.write(VersionedTypes.V1_21_2.particle, largeExplosionParticle);
            } else {
                protocol.getParticleRewriter().rewriteParticle(wrapper.user(), smallExplosionParticle);
                wrapper.write(VersionedTypes.V1_21_2.particle, smallExplosionParticle);
            }

            protocol.getSoundRewriter().handleSoundHolder(wrapper);
        });

        protocol.registerClientbound(ClientboundPackets1_21.UPDATE_RECIPES, wrapper -> {
            final FullMappings recipeSerializerMappings = protocol.getMappingData().getRecipeSerializerMappings();
            final RecipeRewriter1_21_2 rewriter = new RecipeRewriter1_21_2(protocol);
            wrapper.user().put(rewriter);

            final int size = wrapper.read(Types.VAR_INT);
            for (int i = 0; i < size; i++) {
                final String recipeIdentifier = wrapper.read(Types.STRING);
                final int serializerTypeId = wrapper.read(Types.VAR_INT);
                final Key serializerType = recipeSerializerMappings.keyFromId(serializerTypeId);
                rewriter.setCurrentRecipeIdentifier(recipeIdentifier);
                rewriter.handleRecipeType(wrapper, serializerType);
            }
            rewriter.finalizeRecipes();

            // These are used for client predictions, such smithing or furnace inputs.
            // Other recipes will be written in RECIPE/RECIPE_BOOK_ADD
            rewriter.writeUpdateRecipeInputs(wrapper);
        });

        protocol.registerClientbound(ClientboundPackets1_21.RECIPE, ClientboundPackets1_21_2.RECIPE_BOOK_ADD, wrapper -> {
            final int state = wrapper.passthrough(Types.VAR_INT);

            // Pairs of open + filtering for: Crafting, furnace, blast furnace, smoker
            final PacketWrapper settingsPacket = wrapper.create(ClientboundPackets1_21_2.RECIPE_BOOK_SETTINGS);
            for (int i = 0; i < 4 * 2; i++) {
                settingsPacket.write(Types.BOOLEAN, wrapper.read(Types.BOOLEAN));
            }
            settingsPacket.send(Protocol1_21To1_21_2.class);

            // Read recipe keys from the packet
            final String[] recipes = wrapper.read(Types.STRING_ARRAY);
            Set<String> toHighlight = Set.of();
            if (state == RECIPE_INIT) {
                final String[] highlightRecipes = wrapper.read(Types.STRING_ARRAY);
                toHighlight = Set.of(highlightRecipes);
            }

            final RecipeRewriter1_21_2 recipeRewriter = wrapper.user().get(RecipeRewriter1_21_2.class);
            if (recipeRewriter == null) {
                protocol.getLogger().severe("Recipes not yet sent for recipe add packet");
                wrapper.cancel();
                return;
            }

            wrapper.clearPacket();

            if (state == RECIPE_REMOVE) {
                wrapper.setPacketType(ClientboundPackets1_21_2.RECIPE_BOOK_REMOVE);

                final int[] ids = new int[recipes.length];
                for (int i = 0; i < recipes.length; i++) {
                    final String recipeKey = recipes[i];
                    final RecipeRewriter1_21_2.Recipe recipe = recipeRewriter.recipe(recipeKey);
                    if (recipe == null) {
                        protocol.getLogger().severe("Recipe not found for key " + recipeKey);
                        wrapper.cancel();
                        return;
                    }

                    ids[i] = recipe.index();
                }

                wrapper.write(Types.VAR_INT_ARRAY_PRIMITIVE, ids);
                return;
            }

            // Add or init recipes
            int size = recipes.length;
            wrapper.write(Types.VAR_INT, size);
            for (final String recipeKey : recipes) {
                final RecipeRewriter1_21_2.Recipe recipe = recipeRewriter.recipe(recipeKey);
                if (recipe == null) {
                    // Stonecutting and smithing recipes, or bad data
                    size--;
                    continue;
                }

                wrapper.write(Types.VAR_INT, recipe.index()); // Display ID, just an arbitrary index as determined by the server

                wrapper.write(Types.VAR_INT, recipe.recipeDisplayId());
                recipe.writeRecipeDisplay(wrapper);

                wrapper.write(Types.OPTIONAL_VAR_INT, recipe.group() != -1 ? recipe.group() : null);
                wrapper.write(Types.VAR_INT, recipe.category());

                final Item[][] ingredients = recipe.ingredients();
                if (ingredients != null) {
                    wrapper.write(Types.BOOLEAN, true);

                    // Why are some of these empty? Who knows, but they can't be
                    final List<HolderSet> filteredIngredients = Arrays.stream(ingredients).filter(ingredient -> ingredient.length > 0).map(recipeRewriter::toHolderSet).toList();
                    wrapper.write(Types.VAR_INT, filteredIngredients.size());
                    for (final HolderSet ingredient : filteredIngredients) {
                        wrapper.write(Types.HOLDER_SET, ingredient);
                    }
                } else {
                    wrapper.write(Types.BOOLEAN, false);
                }

                byte flags = 0;
                if (state == RECIPE_ADD) {
                    if (recipe.showNotification()) {
                        flags |= RECIPE_NOTIFICATION_FLAG;
                    }
                    flags |= RECIPE_HIGHLIGHT_FLAG;
                } else if (toHighlight.contains(recipeKey)) {
                    flags |= RECIPE_HIGHLIGHT_FLAG;
                }
                wrapper.write(Types.BYTE, flags);
            }

            // Update final size
            wrapper.set(Types.VAR_INT, 0, size);

            wrapper.write(Types.BOOLEAN, state == RECIPE_INIT); // Replace
        });

        protocol.replaceClientbound(ClientboundPackets1_21.LEVEL_CHUNK_WITH_LIGHT, wrapper -> {
            final Chunk chunk = protocol.getBlockRewriter().handleChunk1_18(wrapper);
            if (chunk == null) {
                return;
            }
            final Mappings blockEntityMappings = protocol.getMappingData().getBlockEntityMappings();
            if (blockEntityMappings != null) {
                final List<BlockEntity> blockEntities = chunk.blockEntities();
                for (int i = 0; i < blockEntities.size(); i++) {
                    final BlockEntity blockEntity = blockEntities.get(i);
                    final int id = blockEntity.typeId();
                    final int mappedId = blockEntityMappings.getNewIdOrDefault(id, id);
                    if (id != mappedId) {
                        blockEntities.set(i, blockEntity.withTypeId(mappedId));
                    }
                }
            }

            final ProtocolStorables1_21_2 storables = wrapper.user().storables(protocol);
            final ChunkLoadTracker chunkLoadTracker = storables.chunkLoadTracker();
            if (chunkLoadTracker == null) {
                return;
            }

            if (chunkLoadTracker.isChunkLoaded(chunk.getX(), chunk.getZ())) {
                // Unload the old chunk, so the new one can be loaded without graphical glitches
                // Bundling it prevents the client from falling through the world during the chunk swap
                final boolean isBundling = storables.bundleStateTracker().isBundling();
                if (!isBundling) {
                    final PacketWrapper bundleStart = wrapper.create(ClientboundPackets1_21_2.BUNDLE_DELIMITER);
                    bundleStart.send(Protocol1_21To1_21_2.class);
                }

                final PacketWrapper forgetLevelChunk = wrapper.create(ClientboundPackets1_21_2.FORGET_LEVEL_CHUNK);
                forgetLevelChunk.write(Types.CHUNK_POSITION, new ChunkPosition(chunk.getX(), chunk.getZ()));
                forgetLevelChunk.send(Protocol1_21To1_21_2.class);
                wrapper.send(Protocol1_21To1_21_2.class);
                wrapper.cancel();

                if (!isBundling) {
                    final PacketWrapper bundleEnd = wrapper.create(ClientboundPackets1_21_2.BUNDLE_DELIMITER);
                    bundleEnd.send(Protocol1_21To1_21_2.class);
                }
            } else {
                chunkLoadTracker.addChunk(chunk.getX(), chunk.getZ());
            }
        });
        protocol.registerClientbound(ClientboundPackets1_21.FORGET_LEVEL_CHUNK, wrapper -> {
            final ChunkPosition chunkPosition = wrapper.passthrough(Types.CHUNK_POSITION);

            final ProtocolStorables1_21_2 storables = wrapper.user().storables(protocol);
            final ChunkLoadTracker chunkLoadTracker = storables.chunkLoadTracker();
            if (chunkLoadTracker != null) {
                chunkLoadTracker.removeChunk(chunkPosition.chunkX(), chunkPosition.chunkZ());
            }
        });
    }

    private void convertServerboundRecipeDisplayId(final PacketWrapper wrapper) {
        final int recipeDisplayId = wrapper.read(Types.VAR_INT);
        final RecipeRewriter1_21_2.Recipe recipe = wrapper.user().get(RecipeRewriter1_21_2.class).recipe(recipeDisplayId);
        if (recipe == null) {
            wrapper.cancel();
            return;
        }

        wrapper.write(Types.STRING, recipe.identifier());
    }

    @Override
    public Item handleItemToClient(final UserConnection connection, final Item item) {
        if (item.isEmpty()) {
            return item;
        }

        super.handleItemToClient(connection, item);

        final StructuredDataContainer data = item.dataContainer();
        final Enchantments enchantments = data.get(StructuredDataKey.ENCHANTMENTS1_20_5);
        if (enchantments != null && enchantments.size() != 0) {
            // Level 0 is no longer allowed
            final IntList enchantmentIds = new IntArrayList();
            enchantments.enchantments().int2IntEntrySet().removeIf(entry -> {
                if (entry.getIntValue() == 0) {
                    enchantmentIds.add(entry.getIntKey());
                    return true;
                }
                return false;
            });

            if (!enchantmentIds.isEmpty()) {
                final IntArrayTag enchantmentIdsTag = new IntArrayTag(enchantmentIds.toIntArray());
                saveTag(createCustomTag(item), enchantmentIdsTag, "0_enchants");
            }
            if (enchantments.size() == 0 && !data.has(StructuredDataKey.ENCHANTMENT_GLINT_OVERRIDE)) {
                data.set(StructuredDataKey.ENCHANTMENT_GLINT_OVERRIDE, true);
                saveTag(createCustomTag(item), new ByteTag(true), "remove_glint");
            }
        }

        // Item name is now overridden by custom implemented display names (compass, player head, potion, shield, tipped arrow)
        final int identifier = item.identifier();
        if (identifier == 952 || identifier == 1147 || identifier == 1039 || identifier == 1203 || identifier == 1200 || identifier == 1204 || identifier == 1202) {
            final Tag itemName = data.get(StructuredDataKey.ITEM_NAME);
            if (itemName != null && !data.has(StructuredDataKey.CUSTOM_NAME)) {
                final CompoundTag name = new CompoundTag();
                name.putBoolean("italic", false);
                name.putString("text", "");
                name.put("extra", new ListTag<>(Collections.singletonList(itemName)));

                data.set(StructuredDataKey.CUSTOM_NAME, name);
                saveTag(createCustomTag(item), new ByteTag(true), "remove_custom_name");
            }
        }
        return item;
    }

    @Override
    public Item handleItemToServer(final UserConnection connection, final Item item) {
        if (item.isEmpty()) {
            return item;
        }

        super.handleItemToServer(connection, item);

        final StructuredDataContainer dataContainer = item.dataContainer();
        final CompoundTag customData = dataContainer.get(StructuredDataKey.CUSTOM_DATA);
        if (customData == null) {
            return item;
        }

        if (customData.remove(nbtTagName("remove_custom_name")) != null) {
            dataContainer.remove(StructuredDataKey.CUSTOM_NAME);
            removeCustomTag(dataContainer, customData);
        }

        final IntArrayTag emptyEnchantments = customData.getIntArrayTag(nbtTagName("0_enchants"));
        if (emptyEnchantments != null) {
            Limit.max(emptyEnchantments.length(), 256);
            Enchantments enchantments = dataContainer.get(StructuredDataKey.ENCHANTMENTS1_20_5);
            if (enchantments == null) {
                enchantments = new Enchantments(true);
                dataContainer.set(StructuredDataKey.ENCHANTMENTS1_20_5, enchantments);
            }
            for (final int enchantmentId : emptyEnchantments.getValue()) {
                enchantments.enchantments().put(enchantmentId, 0);
            }
            customData.remove(nbtTagName("0_enchants"));

            if (customData.remove(nbtTagName("remove_glint")) != null) {
                dataContainer.remove(StructuredDataKey.ENCHANTMENT_GLINT_OVERRIDE);
            }
            removeCustomTag(dataContainer, customData);
        }
        return item;
    }

    private void unsignedByteToVarInt(final PacketWrapper wrapper) {
        final short containerId = wrapper.read(Types.UNSIGNED_BYTE);
        wrapper.write(Types.VAR_INT, (int) containerId);
    }

    private void byteToVarInt(final PacketWrapper wrapper) {
        final byte containerId = wrapper.read(Types.BYTE);
        wrapper.write(Types.VAR_INT, (int) containerId);
    }

    private void varIntToByte(final PacketWrapper wrapper) {
        final int containerId = wrapper.read(Types.VAR_INT);
        wrapper.write(Types.BYTE, (byte) containerId);
    }

    private static boolean appendPlainText(final StringBuilder builder, final JsonElement element) {
        if (element instanceof final JsonArray array) {
            for (final JsonElement child : array) {
                if (!appendPlainText(builder, child)) {
                    return false;
                }
            }
            return true;
        }

        // Anything other than plain text would be resolved by the server
        final JsonObject object = element instanceof final JsonObject jsonObject ? jsonObject : null;
        final JsonElement text = object != null ? object.get("text") : element;
        if (!(text instanceof final JsonPrimitive primitive) || !primitive.isString()) {
            return false;
        }

        builder.append(primitive.getAsString());
        final JsonElement extra = object != null ? object.get("extra") : null;
        return extra == null || extra.isJsonArray() && appendPlainText(builder, extra);
    }

    @Override
    protected void handleItemDataComponentsToClient(final UserConnection connection, final Item item, final StructuredDataContainer container) {
        super.handleItemDataComponentsToClient(connection, item, container);

        // Handle food properties item manually here - the only protocol that has it
        // The other way around it's handled by the super handleItemToServer method
        final FoodProperties1_20_5 food = container.get(StructuredDataKey.FOOD1_21);
        if (food != null && food.usingConvertsTo() != null) {
            this.handleItemToClient(connection, food.usingConvertsTo());
        }

        updateItemData(item);
    }

    @Override
    protected void handleItemDataComponentsToServer(final UserConnection connection, final Item item, final StructuredDataContainer container) {
        super.handleItemDataComponentsToServer(connection, item, container);
        downgradeItemData(item);
    }

    public static void updateItemData(final Item item) {
        final StructuredDataContainer dataContainer = item.dataContainer();
        dataContainer.replace(StructuredDataKey.INSTRUMENT1_20_5, StructuredDataKey.INSTRUMENT1_21_2, instrument -> {
            if (instrument.hasId()) {
                return Holder.of(instrument.id());
            }
            final Instrument1_20_5 value = instrument.value();
            return Holder.of(new Instrument1_21_2(value.soundEvent(), value.useDuration() / 20F, value.range(), new StringTag("")));
        });
        dataContainer.replace(StructuredDataKey.FOOD1_21, StructuredDataKey.FOOD1_21_2, food -> {
            final Holder<SoundEvent> sound = Holder.of(new SoundEvent("minecraft:entity.generic.eat", null));
            final ConsumeEffect<?>[] consumeEffects = new ConsumeEffect[food.possibleEffects().length];
            for (int i = 0; i < consumeEffects.length; i++) {
                final FoodProperties1_20_5.FoodEffect effect = food.possibleEffects()[i];
                final ApplyStatusEffects applyStatusEffects = new ApplyStatusEffects(new PotionEffect[]{effect.effect()}, effect.probability());
                consumeEffects[i] = new ConsumeEffect<>(0 /* add status effect */, ApplyStatusEffects.TYPE, applyStatusEffects);
            }

            dataContainer.set(StructuredDataKey.CONSUMABLE1_21_2, new Consumable1_21_2(food.eatSeconds(), 1 /* eat */, sound, true, consumeEffects));
            if (food.usingConvertsTo() != null) {
                dataContainer.set(StructuredDataKey.V1_21_2.useRemainder, food.usingConvertsTo());
            }
            return new FoodProperties1_21_2(food.nutrition(), food.saturationModifier(), food.canAlwaysEat());
        }, () -> {
            dataContainer.setEmpty(StructuredDataKey.CONSUMABLE1_21_2);
            dataContainer.setEmpty(StructuredDataKey.V1_21_2.useRemainder);
        });
        dataContainer.replaceKey(StructuredDataKey.POTION_CONTENTS1_20_5, StructuredDataKey.POTION_CONTENTS1_21_2);
        dataContainer.replace(StructuredDataKey.FIRE_RESISTANT, StructuredDataKey.DAMAGE_RESISTANT1_21_2, fireResistant -> new DamageResistant1_21_2(Key.of("minecraft:is_fire")));
        dataContainer.replace(StructuredDataKey.LOCK1_20_5, StructuredDataKey.LOCK1_21_2, tag -> {
            final String lock = ((StringTag) tag).getValue();
            final CompoundTag predicateTag = new CompoundTag();
            final CompoundTag itemComponentsTag = new CompoundTag();
            predicateTag.put("components", itemComponentsTag);
            // As json here...
            itemComponentsTag.putString("custom_name", ComponentUtil.plainToJson(lock).toString());
            return new LockCode(predicateTag);
        });
        dataContainer.replace(StructuredDataKey.TRIM1_20_5, StructuredDataKey.TRIM1_21_2, trim -> {
            // TODO Rewrite from int to string id via sent registry
            if (trim.material().isDirect()) {
                trim.material().value().overrideArmorMaterials().clear();
            }
            return trim;
        });
    }

    public static void downgradeItemData(final Item item) {
        final StructuredDataContainer dataContainer = item.dataContainer();
        dataContainer.replace(StructuredDataKey.LOCK1_21_2, StructuredDataKey.LOCK1_20_5, lock -> {
            final CompoundTag predicateTag = lock.tag();
            final CompoundTag itemComponentsTag = predicateTag.getCompoundTag("components");
            if (itemComponentsTag == null) {
                return null;
            }

            // Back from json in the string tag to plain text
            final StringTag customName = TagUtil.getNamespacedStringTag(itemComponentsTag, "custom_name");
            if (customName == null || customName.getValue().equals("null")) {
                return null;
            }

            // Just read back literal text as written in updateItemData
            try {
                final StringBuilder builder = new StringBuilder();
                return appendPlainText(builder, JsonParser.parseString(customName.getValue())) ? new StringTag(builder.toString()) : null;
            } catch (final JsonParseException e) {
                return null;
            }
        });
        dataContainer.replace(StructuredDataKey.INSTRUMENT1_21_2, StructuredDataKey.INSTRUMENT1_20_5, instrument -> {
            if (instrument.hasId()) {
                return Holder.of(instrument.id());
            }
            final Instrument1_21_2 value = instrument.value();
            return Holder.of(new Instrument1_20_5(value.soundEvent(), (int) (value.useDuration() * 20), value.range()));
        });
        dataContainer.replace(StructuredDataKey.FOOD1_21_2, StructuredDataKey.FOOD1_21, food -> {
            final Consumable1_21_2 consumableData = dataContainer.get(StructuredDataKey.CONSUMABLE1_21_2);
            final Item useRemainderData = dataContainer.get(StructuredDataKey.V1_21_2.useRemainder);
            final float eatSeconds = consumableData != null ? consumableData.consumeSeconds() : 1.6F;
            final List<FoodProperties1_20_5.FoodEffect> foodEffects = new ArrayList<>();
            if (consumableData != null) {
                for (ConsumeEffect<?> consumeEffect : consumableData.consumeEffects()) {
                    if (consumeEffect.value() instanceof ApplyStatusEffects applyStatusEffects) {
                        for (PotionEffect effect : applyStatusEffects.effects()) {
                            foodEffects.add(new FoodProperties1_20_5.FoodEffect(effect, applyStatusEffects.probability()));
                        }
                    }
                }
            }
            return new FoodProperties1_20_5(food.nutrition(), food.saturationModifier(), food.canAlwaysEat(), eatSeconds, useRemainderData, foodEffects.toArray(new FoodProperties1_20_5.FoodEffect[0]));
        });
        dataContainer.replace(StructuredDataKey.TRIM1_21_2, StructuredDataKey.TRIM1_20_5, trim -> {
            // TODO
            if (trim.material().isDirect()) {
                trim.material().value().overrideArmorMaterials().clear();
            }
            return trim;
        });
        dataContainer.replaceKey(StructuredDataKey.POTION_CONTENTS1_21_2, StructuredDataKey.POTION_CONTENTS1_20_5);
        dataContainer.replace(StructuredDataKey.DAMAGE_RESISTANT1_21_2, StructuredDataKey.FIRE_RESISTANT, damageResistant -> {
            if (damageResistant.typesTagKey().equals("is_fire")) {
                return Unit.INSTANCE;
            }
            return null;
        });
    }
}
