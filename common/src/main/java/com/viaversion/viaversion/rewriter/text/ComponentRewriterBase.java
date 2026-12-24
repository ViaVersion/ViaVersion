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
package com.viaversion.viaversion.rewriter.text;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSyntaxException;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.FullMappings;
import com.viaversion.viaversion.api.data.Mappings;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.data.ChatType;
import com.viaversion.viaversion.api.minecraft.item.data.EnumTypes;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.ClientboundPacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.rewriter.ComponentRewriter;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.misc.RegistryValueType;
import com.viaversion.viaversion.protocols.base.ClientboundLoginPackets;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.util.TagUtil;
import java.util.BitSet;
import org.checkerframework.checker.nullness.qual.Nullable;

/**
 * Handles json and tag components, containing methods to override certain parts of the handling.
 * Also contains methods to register a few of the packets using components.
 *
 * @see JsonNBTComponentRewriter
 * @see NBTComponentRewriter
 */
public abstract class ComponentRewriterBase<C extends ClientboundPacketType> implements ComponentRewriter {
    protected final Protocol<C, ?, ?, ?> protocol;
    protected final ReadType type;

    protected ComponentRewriterBase(final Protocol<C, ?, ?, ?> protocol, final ReadType type) {
        this.protocol = protocol;
        this.type = type;
    }

    /**
     * Processes components at the beginning of the packet.
     * Used for packets that have components as their very first value, so no special pre-reading is necessary.
     *
     * @param packetType clientbound packet type
     */
    public void registerComponentPacket(final C packetType) {
        protocol.registerClientbound(packetType, this::passthroughAndProcess);
    }

    public void registerBossEvent(final C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.UUID);
            final int action = wrapper.passthrough(Types.VAR_INT);
            if (action == 0 || action == 3) {
                passthroughAndProcess(wrapper);
            }
        });
    }

    public void registerLoginDisconnect() {
        // Always json
        protocol.registerClientbound(State.LOGIN, ClientboundLoginPackets.LOGIN_DISCONNECT, wrapper -> processText(wrapper.user(), wrapper.passthrough(Types.COMPONENT)));
    }

    // Usually called via item rewriters
    public void registerOpenScreen1_14(final C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Id
            wrapper.passthrough(Types.VAR_INT); // Window Type
        });
    }

    public void registerTabList(final C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            passthroughAndProcess(wrapper);
            passthroughAndProcess(wrapper);
        });
    }

    public void registerSetObjective(final C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.STRING); // Objective Name
            final byte action = wrapper.passthrough(Types.BYTE);
            if (action == 0 || action == 2) {
                passthroughAndProcess(wrapper); // Display Name
            }
        });
    }

    public void registerSetScore1_20_3(final C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.STRING); // Owner
            wrapper.passthrough(Types.STRING); // Objective name
            wrapper.passthrough(Types.VAR_INT); // Score
            passthroughAndProcessOptional(wrapper);
            if (wrapper.passthrough(Types.BOOLEAN)) {
                final int numberFormatType = wrapper.passthrough(Types.VAR_INT);
                if (numberFormatType == 1) { // styled
                    passthroughAndProcess(wrapper); // Only contains the style
                } else if (numberFormatType == 2) { // fixed
                    passthroughAndProcess(wrapper);
                }
            }
        });
    }

    public void registerSetPlayerTeam1_13(final C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.STRING); // Team Name
            final byte action = wrapper.passthrough(Types.BYTE); // Mode
            if (action == 0 || action == 2) {
                passthroughAndProcess(wrapper); // Display name
                wrapper.passthrough(Types.BYTE); // Flags
                wrapper.passthrough(Types.STRING); // Nametag visibility
                wrapper.passthrough(Types.STRING); // Collision rule
                wrapper.passthrough(Types.VAR_INT); // Color
                passthroughAndProcess(wrapper); // Prefix
                passthroughAndProcess(wrapper); // Suffix
            }
        });
    }

    public void registerSetPlayerTeam1_21_5(final C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.STRING); // Team Name
            final byte action = wrapper.passthrough(Types.BYTE); // Mode
            if (action == 0 || action == 2) {
                passthroughAndProcess(wrapper); // Display name
                wrapper.passthrough(Types.BYTE); // Flags
                wrapper.passthrough(Types.VAR_INT); // Nametag visibility
                wrapper.passthrough(Types.VAR_INT); // Collision rule
                wrapper.passthrough(Types.VAR_INT); // Color
                passthroughAndProcess(wrapper); // Prefix
                passthroughAndProcess(wrapper); // Suffix
            }
        });
    }

    public void registerSetPlayerTeam26_2(final C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.STRING); // Team Name
            final byte action = wrapper.passthrough(Types.BYTE); // Mode
            if (action == 0 || action == 2) {
                passthroughAndProcess(wrapper); // Display name
                passthroughAndProcess(wrapper); // Prefix
                passthroughAndProcess(wrapper); // Suffix
                wrapper.passthrough(Types.VAR_INT); // Nametag visibility
                wrapper.passthrough(Types.VAR_INT); // Collision rule
                wrapper.passthrough(Types.BOOL_OPTIONAL_VAR_INT); // Color
                wrapper.passthrough(Types.BYTE); // Flags
            }
        });
    }

    public void registerPlayerInfoUpdate1_21_4(final C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            final BitSet actions = wrapper.passthrough(Types.PROFILE_ACTIONS_ENUM1_21_4);
            if (!actions.get(5)) { // Update display name
                return;
            }

            final int entries = wrapper.passthrough(Types.VAR_INT);
            for (int i = 0; i < entries; i++) {
                wrapper.passthrough(Types.UUID);
                if (actions.get(0)) {
                    wrapper.passthrough(Types.STRING); // Player Name
                    wrapper.passthrough(Types.PROFILE_PROPERTY_ARRAY);
                }
                if (actions.get(1) && wrapper.passthrough(Types.BOOLEAN)) {
                    wrapper.passthrough(Types.UUID); // Session UUID
                    wrapper.passthrough(Types.PROFILE_KEY);
                }
                if (actions.get(2)) {
                    wrapper.passthrough(Types.VAR_INT); // Gamemode
                }
                if (actions.get(3)) {
                    wrapper.passthrough(Types.BOOLEAN); // Listed
                }
                if (actions.get(4)) {
                    wrapper.passthrough(Types.VAR_INT); // Latency
                }

                processTag(wrapper.user(), wrapper.passthrough(Types.TRUSTED_OPTIONAL_TAG));

                if (actions.get(6)) {
                    wrapper.passthrough(Types.VAR_INT); // List order
                }
                if (actions.get(7)) {
                    wrapper.passthrough(Types.BOOLEAN); // Show hat
                }
            }
        });
    }

    public void registerPlayerCombatKill1_20(final C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Player ID
            passthroughAndProcess(wrapper);
        });
    }

    public void registerDisguisedChat(final C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            passthroughAndProcess(wrapper); // Message
            wrapper.passthrough(ChatType.TYPE); // Chat Type
            passthroughAndProcess(wrapper); // Name
            passthroughAndProcessOptional(wrapper); // Target Name
        });
    }

    public void passthroughAndProcess(final PacketWrapper wrapper) {
        switch (type) {
            case JSON -> processText(wrapper.user(), wrapper.passthrough(Types.COMPONENT));
            case NBT -> processTag(wrapper.user(), wrapper.passthrough(Types.TRUSTED_TAG));
        }
    }

    public void passthroughAndProcessOptional(final PacketWrapper wrapper) {
        switch (type) {
            case JSON -> processText(wrapper.user(), wrapper.passthrough(Types.OPTIONAL_COMPONENT));
            case NBT -> processTag(wrapper.user(), wrapper.passthrough(Types.TRUSTED_OPTIONAL_TAG));
        }
    }

    // -----------------------------------------------------------------------
    // Json methods

    @Override
    public JsonElement processText(final UserConnection connection, final String value) {
        try {
            final JsonElement root = JsonParser.parseString(value);
            processText(connection, root);
            return root;
        } catch (final JsonSyntaxException e) {
            if (Via.getManager().isDebug()) {
                protocol.getLogger().severe("Error when trying to parse json: " + value);
                throw e;
            }
            // Yay to malformed json being accepted
            return new JsonPrimitive(value);
        }
    }

    public void processText(final UserConnection connection, final JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return;
        }

        if (element.isJsonArray()) {
            processJsonArray(connection, element.getAsJsonArray());
        } else if (element.isJsonObject()) {
            processJsonObject(connection, element.getAsJsonObject());
        }
    }

    protected void processJsonArray(final UserConnection connection, final JsonArray array) {
        for (final JsonElement jsonElement : array) {
            processText(connection, jsonElement);
        }
    }

    protected void processJsonObject(final UserConnection connection, final JsonObject object) {
        final JsonElement translate = object.get("translate");
        if (translate != null && translate.isJsonPrimitive()) {
            handleTranslate(object, translate.getAsString());

            final JsonElement with = object.get("with");
            if (with != null && with.isJsonArray()) {
                processJsonArray(connection, with.getAsJsonArray());
            }
        }

        final JsonElement extra = object.get("extra");
        if (extra != null && extra.isJsonArray()) {
            processJsonArray(connection, extra.getAsJsonArray());
        }

        final JsonElement hoverEvent = object.get(hoverEventKey());
        if (hoverEvent != null && hoverEvent.isJsonObject()) {
            handleHoverEvent(connection, hoverEvent.getAsJsonObject());
        }
    }

    protected abstract void handleHoverEvent(final UserConnection connection, final JsonObject hoverEvent);

    protected void handleTranslate(final JsonObject object, final String translate) {
        final String mappedKey = mappedTranslationKey(translate);
        if (mappedKey != null) {
            object.addProperty("translate", mappedKey);
        }
    }

    /**
     * Returns the mapped translation key, or null if it should not be changed.
     * Used by the default {@code handleTranslate} implementations for both json and tag components.
     *
     * @param translationKey translation key
     * @return mapped translation key, or null if unchanged
     */
    protected @Nullable String mappedTranslationKey(final String translationKey) {
        return null;
    }

    // -----------------------------------------------------------------------
    // Tag methods

    @Override
    public void processTag(final UserConnection connection, @Nullable final Tag tag) {
        if (tag == null) {
            return;
        }

        if (tag instanceof ListTag) {
            processListTag(connection, (ListTag<?>) tag);
        } else if (tag instanceof CompoundTag) {
            processCompoundTag(connection, (CompoundTag) tag);
        }
    }

    private void processListTag(final UserConnection connection, final ListTag<?> tag) {
        for (final Tag entry : tag) {
            processTag(connection, entry);
        }
    }

    protected void processCompoundTag(final UserConnection connection, final CompoundTag tag) {
        final StringTag translate = tag.getStringTag("translate");
        if (translate != null) {
            handleTranslate(connection, tag, translate);

            final ListTag<?> with = tag.getListTag("with");
            if (with != null) {
                processListTag(connection, with);
            }
        }

        final ListTag<?> extra = tag.getListTag("extra");
        if (extra != null) {
            processListTag(connection, extra);
        }

        final CompoundTag hoverEvent = tag.getCompoundTag(hoverEventKey());
        if (hoverEvent != null) {
            handleHoverEvent(connection, hoverEvent);
        }
    }

    protected void handleTranslate(final UserConnection connection, final CompoundTag parentTag, final StringTag translateTag) {
        final String mappedKey = mappedTranslationKey(translateTag.getValue());
        if (mappedKey != null) {
            translateTag.setValue(mappedKey);
        }
    }

    protected abstract void handleHoverEvent(final UserConnection connection, final CompoundTag hoverEventTag);

    @Override
    public final void handleShowItem(final UserConnection connection, final CompoundTag itemTag) {
        final CompoundTag componentsTag = itemTag.getCompoundTag("components");
        handleShowItem(connection, itemTag, componentsTag);
        if (componentsTag != null) {
            removeUnmappedDataComponents(componentsTag);
        }
    }

    protected void handleShowItem(final UserConnection connection, final CompoundTag itemTag, @Nullable final CompoundTag componentsTag) {
        final StringTag idTag = itemTag.getStringTag("id");
        final String mappedId = protocol.getMappingData().getFullItemMappings().mappedIdentifier(idTag.getValue());
        if (mappedId != null) {
            idTag.setValue(mappedId);
        }

        if (componentsTag == null) {
            return;
        }

        handleNestedComponent(connection, TagUtil.getNamespacedTag(componentsTag, "item_name"));
        handleNestedComponent(connection, TagUtil.getNamespacedTag(componentsTag, "custom_name"));
        handleLore(connection, componentsTag);
        handleWrittenBookContents(connection, componentsTag);

        handleSignText(connection, componentsTag, "sign_text_front");
        handleSignText(connection, componentsTag, "sign_text_back");

        handleAttributeModifiers(connection, componentsTag);
        handleBlockPredicates(componentsTag, "can_break");
        handleBlockPredicates(componentsTag, "can_place_on");
        handleEffects(componentsTag);
        handleContainerContents(connection, componentsTag);
        handleItemArrayContents(connection, componentsTag, "bundle_contents");
        handleItemArrayContents(connection, componentsTag, "charged_projectiles");
        handleNestedItem(connection, componentsTag, "use_remainder");
        handleNestedItem(connection, componentsTag, "sulfur_cube_content");
        handleNestedIdentifiers(componentsTag);

        // Things that we either don't store the mappings of or that are unnecessary to convert in a hover event
        removeDataComponents(componentsTag, "lock", "debug_stick_state");
        removeDataComponents(componentsTag, "equippable", "consumable", "blocks_attacks", "break_sound", "note_block_sound", "tool", "block_transformer");
        removeDataComponents(componentsTag, "repairable", "death_protection", "kinetic_weapon", "piercing_weapon");
    }

    private void handleNestedItem(final UserConnection connection, final CompoundTag componentsTag, final String componentKey) {
        final CompoundTag useRemainder = TagUtil.getNamespacedCompoundTag(componentsTag, componentKey);
        if (useRemainder != null) {
            handleShowItem(connection, useRemainder);
        }
    }

    protected void handleNestedIdentifiers(final CompoundTag componentsTag) {
        // Sounds
        final FullMappings soundMappings = protocol.getMappingData().getFullSoundMappings();
        if (!Mappings.isFullIdentity(soundMappings)) {
            if (TagUtil.getNamespacedTag(componentsTag, "jukebox_playable") instanceof CompoundTag tag) {
                handleSoundEventTag(tag.get("sound_event"), soundMappings);
            }
            if (TagUtil.getNamespacedTag(componentsTag, "instrument") instanceof CompoundTag tag) {
                handleSoundEventTag(tag.get("sound_event"), soundMappings);
            }
        }

        // Entity / block entity types
        handleTypedEntityData(componentsTag, "entity_data", protocol.getMappingData().getEntityMappings());
        handleTypedEntityData(componentsTag, "block_entity_data", protocol.getMappingData().getBlockEntityMappings());

        handleTooltipDisplay(componentsTag);
    }

    private void handleTooltipDisplay(final CompoundTag componentsTag) {
        final FullMappings mappings = protocol.getMappingData().getDataComponentSerializerMappings();
        if (Mappings.isFullIdentity(mappings)) {
            return;
        }

        final CompoundTag tooltipDisplay = TagUtil.getNamespacedCompoundTag(componentsTag, "tooltip_display");
        if (tooltipDisplay == null) {
            return;
        }

        final ListTag<StringTag> hiddenComponents = tooltipDisplay.getListTag("hidden_components", StringTag.class);
        if (hiddenComponents == null) {
            return;
        }

        // Remap or remove data component types that have been renamed or removed
        mapIdentifiers(hiddenComponents, mappings);
    }

    private void mapIdentifiers(final ListTag<StringTag> identifiers, final FullMappings mappings) {
        identifiers.getValue().removeIf(identifierTag -> {
            final String mappedId = mappings.mappedIdentifier(identifierTag.getValue());
            if (mappedId != null) {
                identifierTag.setValue(mappedId);
                return false;
            }
            return true;
        });
    }

    private void handleBlockPredicates(final CompoundTag componentsTag, final String key) {
        final FullMappings mappings = protocol.getMappingData().getFullBlockMappings();
        if (Mappings.isFullIdentity(mappings)) {
            return;
        }

        ListTag<CompoundTag> predicates = TagUtil.getNamespacedCompoundTagList(componentsTag, key);
        if (predicates == null) {
            final CompoundTag predicate = TagUtil.getNamespacedCompoundTag(componentsTag, key);
            if (predicate == null) {
                return;
            }

            // Either a single predicate, or the list wrapped in a compound before 1.21.5
            predicates = predicate.getListTag("predicates", CompoundTag.class);
            if (predicates == null) {
                handleHolderSet(predicate, "blocks", mappings);
                return;
            }
        }

        for (final CompoundTag predicate : predicates) {
            handleHolderSet(predicate, "blocks", mappings);
        }
    }

    private void handleHolderSet(final CompoundTag tag, final String key, final FullMappings mappings) {
        final StringTag singleTag = tag.getStringTag(key);
        if (singleTag != null) {
            if (singleTag.getValue().startsWith("#")) {
                return;
            }

            final String mappedId = mappings.mappedIdentifier(singleTag.getValue());
            if (mappedId != null) {
                singleTag.setValue(mappedId);
            } else {
                tag.put(key, new ListTag<>(StringTag.class));
            }
            return;
        }

        final ListTag<StringTag> identifiers = tag.getListTag(key, StringTag.class);
        if (identifiers != null) {
            mapIdentifiers(identifiers, mappings);
        }
    }

    private void handleEffects(final CompoundTag componentsTag) {
        final Mappings effectMappings = protocol.getMappingData().getMobEffectMappings();
        final Mappings potionMappings = protocol.getMappingData().getPotionMappings();
        final Tag potionContents = TagUtil.getNamespacedTag(componentsTag, "potion_contents");
        if (potionContents instanceof final CompoundTag potionContentsTag) {
            if (isUnmapped(potionContentsTag.getStringTag("potion"), EnumTypes.POTION, potionMappings)) {
                potionContentsTag.remove("potion");
            }
            removeUnmappedEffects(potionContentsTag.getListTag("custom_effects", CompoundTag.class), effectMappings);
        } else if (potionContents instanceof final StringTag potionTag && isUnmapped(potionTag, EnumTypes.POTION, potionMappings)) {
            removeDataComponents(componentsTag, "potion_contents");
        }

        removeUnmappedEffects(TagUtil.getNamespacedCompoundTagList(componentsTag, "suspicious_stew_effects"), effectMappings);
    }

    private void removeUnmappedEffects(@Nullable final ListTag<CompoundTag> effects, @Nullable final Mappings mappings) {
        if (effects != null) {
            effects.getValue().removeIf(effectTag -> isUnmapped(effectTag.getStringTag("id"), EnumTypes.MOB_EFFECT, mappings));
        }
    }

    private boolean isUnmapped(@Nullable final StringTag keyTag, final RegistryValueType type, @Nullable final Mappings mappings) {
        if (keyTag == null || Mappings.isFullIdentity(mappings)) {
            return false;
        }

        final int id = type.idFromKey(keyTag.getValue());
        return id != -1 && mappings.getNewId(id) == -1;
    }

    private void handleSignText(final UserConnection connection, final CompoundTag componentsTag, final String key) {
        final CompoundTag signText = TagUtil.getNamespacedCompoundTag(componentsTag, key);
        if (signText != null) {
            processTag(connection, signText.get("messages"));
            processTag(connection, signText.get("filtered_messages"));
        }
    }

    private void handleSoundEventTag(@Nullable final Tag soundEventTag, final FullMappings soundMappings) {
        if (soundEventTag instanceof StringTag stringTag) {
            final String mapped = soundMappings.mappedIdentifier(stringTag.getValue());
            if (mapped != null) {
                stringTag.setValue(mapped);
            }
        } else if (soundEventTag instanceof CompoundTag compoundTag) {
            final StringTag soundId = compoundTag.getStringTag("sound_id");
            if (soundId != null) {
                final String mapped = soundMappings.mappedIdentifier(soundId.getValue());
                if (mapped != null) {
                    soundId.setValue(mapped);
                }
            }
        }
    }

    private void handleTypedEntityData(final CompoundTag componentsTag, final String key, final @Nullable FullMappings mappings) {
        if (Mappings.isFullIdentity(mappings)) {
            return;
        }

        final CompoundTag data = TagUtil.getNamespacedCompoundTag(componentsTag, key);
        if (data != null) {
            final StringTag idTag = data.getStringTag("id");
            if (idTag != null) {
                final String mapped = mappings.mappedIdentifier(idTag.getValue());
                if (mapped != null) {
                    idTag.setValue(mapped);
                } else {
                    removeDataComponents(componentsTag, key);
                }
            }
        }
    }

    protected void handleAttributeModifiers(final UserConnection connection, final CompoundTag tag) {
        final ListTag<CompoundTag> attributeModifiers = TagUtil.getNamespacedCompoundTagList(tag, "attribute_modifiers");
        if (attributeModifiers == null) {
            return;
        }

        for (final CompoundTag attributeTag : attributeModifiers) {
            final CompoundTag displayTag = attributeTag.getCompoundTag("display");
            if (displayTag != null) {
                handleNestedComponent(connection, displayTag.get("value"));
            }
        }

        final FullMappings mappings = protocol.getMappingData().getAttributeMappings();
        if (Mappings.isFullIdentity(mappings)) {
            return;
        }

        attributeModifiers.getValue().removeIf(attributeTag -> {
            final StringTag typeTag = attributeTag.getStringTag("type");
            if (typeTag == null) {
                return false;
            }

            final String mappedId = mappings.mappedIdentifier(typeTag.getValue());
            if (mappedId != null) {
                typeTag.setValue(mappedId);
                return false;
            }
            return true;
        });
    }

    protected void handleContainerContents(final UserConnection connection, final CompoundTag tag) {
        final ListTag<CompoundTag> container = TagUtil.getNamespacedCompoundTagList(tag, "container");
        if (container == null) {
            return;
        }

        for (final CompoundTag entryTag : container) {
            handleShowItem(connection, entryTag.getCompoundTag("item"));
        }
    }

    protected void handleLore(final UserConnection connection, final CompoundTag tag) {
        final ListTag<? extends Tag> loreTag = TagUtil.getNamespacedTagList(tag, "lore");
        if (loreTag == null) {
            return;
        }

        for (final Tag lore : loreTag) {
            handleNestedComponent(connection, lore);
        }
    }

    protected void handleWrittenBookContents(final UserConnection connection, final CompoundTag tag) {
        final CompoundTag book = TagUtil.getNamespacedCompoundTag(tag, "written_book_content");
        if (book == null) {
            return;
        }

        final ListTag<CompoundTag> pagesTag = book.getListTag("pages", CompoundTag.class);
        if (pagesTag == null) {
            return;
        }

        for (final CompoundTag compoundTag : pagesTag) {
            handleNestedComponent(connection, compoundTag.get("raw"));
            handleNestedComponent(connection, compoundTag.get("filtered"));
        }
    }

    protected void handleItemArrayContents(final UserConnection connection, final CompoundTag tag, final String key) {
        final ListTag<CompoundTag> container = TagUtil.getNamespacedCompoundTagList(tag, key);
        if (container == null) {
            return;
        }

        for (final CompoundTag itemTag : container) {
            handleShowItem(connection, itemTag);
        }
    }

    private void removeUnmappedDataComponents(final CompoundTag componentsTag) {
        final FullMappings mappings = protocol.getMappingData().getDataComponentSerializerMappings();
        if (Mappings.isFullIdentity(mappings)) {
            return;
        }

        componentsTag.keySet().removeIf(key -> {
            final String identifier = !key.isEmpty() && key.charAt(0) == '!' ? key.substring(1) : key;
            // Keep components that were already added in the mapped format
            return mappings.id(identifier) != -1 && mappings.mappedIdentifier(identifier) == null;
        });
    }

    protected void removeDataComponents(final CompoundTag tag, final StructuredDataKey<?>... keys) {
        for (final StructuredDataKey<?> key : keys) {
            removeDataComponent(tag, key.identifier());
        }
    }

    protected void removeDataComponents(final CompoundTag tag, final String... keys) {
        for (final String key : keys) {
            removeDataComponent(tag, key);
        }
    }

    @SuppressWarnings("UnusedReturnValue")
    private boolean removeDataComponent(final CompoundTag tag, final String key) {
        // Check overrides too... continue once one is found
        return TagUtil.removeNamespaced(tag, key)
            || tag.remove("!" + Key.namespaced(key)) != null
            || tag.remove("!" + Key.stripMinecraftNamespace(key)) != null;
    }

    /**
     * Rewrites a nested text component. Stored as a regular tag in 1.21.5+, but is nested via snbt in string components before that.
     *
     * @param connection user connection
     * @param tag        nested tag to handle
     */
    protected abstract void handleNestedComponent(UserConnection connection, @Nullable Tag tag);

    public enum ReadType {

        JSON,
        NBT
    }

    protected abstract String hoverEventKey();
}
