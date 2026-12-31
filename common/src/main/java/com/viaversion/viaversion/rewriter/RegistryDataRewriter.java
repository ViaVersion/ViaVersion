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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.FullMappings;
import com.viaversion.viaversion.api.data.MappingData;
import com.viaversion.viaversion.api.data.Mappings;
import com.viaversion.viaversion.api.data.entity.DimensionData;
import com.viaversion.viaversion.api.data.entity.EntityTracker;
import com.viaversion.viaversion.api.minecraft.RegistryEntry;
import com.viaversion.viaversion.api.minecraft.item.data.EnumTypes;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.ClientboundPacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.rewriter.ComponentRewriter;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.data.entity.DimensionDataImpl;
import com.viaversion.viaversion.rewriter.text.ComponentRewriterBase;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.util.KeyMappings;
import com.viaversion.viaversion.util.TagUtil;
import it.unimi.dsi.fastutil.objects.Object2ObjectArrayMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.checkerframework.checker.nullness.qual.Nullable;

public class RegistryDataRewriter implements com.viaversion.viaversion.api.rewriter.RegistryDataRewriter {
    private final Map<String, TagHandler<?>> registryEntryHandlers = new Object2ObjectArrayMap<>();
    private final Map<String, Consumer<CompoundTag>> enchantmentEffectHandlers = new Object2ObjectArrayMap<>(); // for nested enchantment data
    private final Set<String> enchantmentEffectsToRemove = new HashSet<>();
    private final Map<String, List<RegistryEntry>> toAdd = new Object2ObjectArrayMap<>();
    private final Set<String> toRemove = new HashSet<>();
    protected final Protocol<?, ?, ?, ?> protocol;

    public RegistryDataRewriter(final Protocol<?, ?, ?, ?> protocol) {
        this.protocol = protocol;
    }

    @Override
    public void handle(final PacketWrapper wrapper) {
        final String registryKey = Key.stripMinecraftNamespace(wrapper.passthrough(Types.STRING));
        RegistryEntry[] entries = wrapper.read(Types.REGISTRY_ENTRY_ARRAY);
        entries = handle(wrapper.user(), registryKey, entries);
        wrapper.write(Types.REGISTRY_ENTRY_ARRAY, entries);

        if (this.toRemove.contains(registryKey)) {
            wrapper.cancel();
        }
    }

    public RegistryEntry[] handle(final UserConnection connection, String key, RegistryEntry[] entries) {
        key = Key.stripMinecraftNamespace(key);

        final String[] keys = new String[entries.length];
        for (int i = 0; i < entries.length; i++) {
            keys[i] = Key.stripMinecraftNamespace(entries[i].key());
        }

        protocol.getEntityRewriter().tracker(connection).addRegistryKeys(key, new KeyMappings(keys));

        switch (key) {
            case "enchantment" -> updateEnchantments(connection, entries);
            case "trim_material" -> updateTrimMaterials(connection, entries);
            case "jukebox_song" -> updateJukeboxSongs(connection, entries);
            case "trim_pattern", "instrument" -> updateTextComponents(connection, entries, "description");
            case "painting_variant" -> updateTextComponents(connection, entries, "title", "author");
            case "worldgen/biome" -> updateBiomes(entries);
            case "worldgen/block_state_provider" -> updateBlockStateProviders(entries);
            case "dimension_type" -> updateDimensionTypes(entries);
            case "timeline" -> updateTimelines(entries);
            case "dialog" -> updateDialogs(connection, entries);
        }

        final TagHandler<?> registryEntryHandler = this.registryEntryHandlers.get(key);
        if (registryEntryHandler != null) {
            for (final RegistryEntry entry : entries) {
                if (entry.tag() == null) {
                    continue;
                }

                callTagHandler(registryEntryHandler, entry.key(), entry.tag());
            }
        }

        final List<RegistryEntry> toAdd = this.toAdd.get(key);
        if (toAdd != null) {
            final Set<String> existingKeys = new HashSet<>();

            final RegistryEntry[] updatedEntries = new RegistryEntry[entries.length + toAdd.size()];
            int index = 0;
            for (final RegistryEntry entry : entries) {
                updatedEntries[index++] = entry;
                existingKeys.add(Key.stripMinecraftNamespace(entry.key()));
            }
            for (final RegistryEntry entry : toAdd) {
                if (existingKeys.contains(Key.stripMinecraftNamespace(entry.key()))) {
                    continue;
                }

                updatedEntries[index++] = entry.copy();
            }

            if (index < updatedEntries.length) {
                entries = Arrays.copyOf(updatedEntries, index);
            } else {
                entries = updatedEntries;
            }
        }

        trackDimensionAndBiomes(connection, key, entries);
        return entries;
    }

    public void addEntries(final String registryKey, final RegistryEntry... entries) {
        toAdd.computeIfAbsent(Key.stripMinecraftNamespace(registryKey), $ -> new ArrayList<>()).addAll(List.of(entries));
    }

    public void remove(final String registryKey) {
        toRemove.add(Key.stripMinecraftNamespace(registryKey));
    }

    public void addHandler(final String registryKey, final TagHandler<CompoundTag> handler) {
        registryEntryHandlers.put(Key.stripMinecraftNamespace(registryKey), handler);
    }

    public <T extends Tag> void addTagHandler(final String registryKey, final TagHandler<T> handler) {
        registryEntryHandlers.put(Key.stripMinecraftNamespace(registryKey), handler);
    }

    private <T extends Tag> void callTagHandler(final TagHandler<T> handler, final String key, final Tag tag) {
        handler.accept(key, (T) tag);
    }

    @Override
    public void sendMissingRegistries(final UserConnection connection) {
        final EntityTracker entityTracker = protocol.getEntityRewriter().tracker(connection);
        for (final Map.Entry<String, List<RegistryEntry>> entry : this.toAdd.entrySet()) {
            if (entityTracker.registryKeys(entry.getKey()) != null) {
                continue;
            }

            final List<RegistryEntry> toAdd = entry.getValue();
            final RegistryEntry[] entries = new RegistryEntry[toAdd.size()];
            for (int i = 0; i < toAdd.size(); i++) {
                entries[i] = toAdd.get(i).copy();
            }

            final ClientboundPacketType packetType = protocol.getPacketTypesProvider().mappedClientboundType(State.CONFIGURATION, "REGISTRY_DATA");
            final PacketWrapper registryData = PacketWrapper.create(packetType, connection);
            registryData.write(Types.STRING, entry.getKey());
            registryData.write(Types.REGISTRY_ENTRY_ARRAY, entries);
            registryData.send(protocol.getClass());
        }
    }

    public void addEnchantmentEffectRewriter(final String key, final Consumer<CompoundTag> rewriter) {
        enchantmentEffectHandlers.put(Key.stripMinecraftNamespace(key), rewriter);
    }

    /**
     * Replaces enchantment effects with the given types by an empty all_of effect, as unknown types will result in an error on the client.
     *
     * @param types effect types to remove, e.g. entity effect or value effect types
     */
    public void removeEnchantmentEffects(final String... types) {
        for (final String type : types) {
            enchantmentEffectsToRemove.add(Key.stripMinecraftNamespace(type));
        }
    }

    public void trackDimensionAndBiomes(final UserConnection connection, final String registryKey, final RegistryEntry[] entries) {
        if (registryKey.equals("worldgen/biome")) {
            protocol.getEntityRewriter().tracker(connection).setBiomesSent(entries.length);
        } else if (registryKey.equals("dimension_type")) {
            final Map<String, DimensionData> dimensionDataMap = new HashMap<>(entries.length);
            for (int i = 0; i < entries.length; i++) {
                final RegistryEntry entry = entries[i];
                final String key = Key.stripMinecraftNamespace(entry.key());
                final DimensionData dimensionData = entry.tag() != null
                    ? new DimensionDataImpl(i, (CompoundTag) entry.tag())
                    : DimensionDataImpl.withDefaultsFor(key, i);
                dimensionDataMap.put(key, dimensionData);
            }
            protocol.getEntityRewriter().tracker(connection).setDimensions(dimensionDataMap);
        }
    }

    public void updateDialogs(final UserConnection connection, final RegistryEntry[] entries) {
        if (protocol.getMappingData() != null && protocol.getMappingData().getFullItemMappings() == null) {
            return;
        }
        for (final RegistryEntry entry : entries) {
            if (entry.tag() != null) {
                updateDialog(connection, (CompoundTag) entry.tag());
            }
        }
    }

    @Override
    public void updateDialog(final UserConnection connection, final CompoundTag tag) {
        final ComponentRewriter componentRewriter = protocol.getComponentRewriter();
        if (componentRewriter != null) {
            componentRewriter.processTag(connection, tag.get("title"));
            componentRewriter.processTag(connection, tag.get("external_title"));
        }

        final ListTag<CompoundTag> inputsTag = tag.getListTag("inputs", CompoundTag.class);
        if (inputsTag != null && componentRewriter != null) {
            for (final CompoundTag input : inputsTag) {
                updateTextComponent(connection, input, "label");

                final String type = input.getString("type");
                if (!Key.equals(type, "single_option")) {
                    continue;
                }

                final ListTag<CompoundTag> optionsTag = input.getListTag("options", CompoundTag.class);
                if (optionsTag != null) {
                    optionsTag.forEach(option -> updateTextComponent(connection, option, "display"));
                }
            }
        }

        final String type = tag.getString("type");
        switch (Key.stripMinecraftNamespace(type)) {
            case "confirmation" -> {
                updateDialogAction(connection, tag.getCompoundTag("yes"));
                updateDialogAction(connection, tag.getCompoundTag("no"));
            }
            case "dialog_list" -> {
                updateDialogAction(connection, tag.getCompoundTag("exit_action"));

                final ListTag<CompoundTag> dialogsTag = tag.getListTag("dialogs", CompoundTag.class);
                if (dialogsTag != null) {
                    dialogsTag.forEach(dialog -> updateDialog(connection, dialog));
                } else {
                    final CompoundTag dialogTag = tag.getCompoundTag("dialogs");
                    if (dialogTag != null) {
                        updateDialog(connection, dialogTag); // inlined
                    }
                }
            }
            case "multi_action" -> {
                updateDialogAction(connection, tag.getCompoundTag("exit_action"));

                final ListTag<CompoundTag> actionsTag = tag.getListTag("actions", CompoundTag.class);
                if (actionsTag != null) {
                    actionsTag.forEach(action -> updateDialogAction(connection, action));
                }
            }
            case "notice" -> updateDialogAction(connection, tag.getCompoundTag("action"));
            case "server_links" -> updateDialogAction(connection, tag.getCompoundTag("exit_action"));
        }

        final ListTag<CompoundTag> bodiesTag = tag.getListTag("body", CompoundTag.class);
        if (bodiesTag != null) {
            bodiesTag.forEach(body -> updateDialogBody(connection, body));
        } else {
            final CompoundTag bodyTag = tag.getCompoundTag("body");
            if (bodyTag != null) {
                updateDialogBody(connection, bodyTag); // inlined
            }
        }
    }

    public void updateDialogAction(final UserConnection connection, final CompoundTag tag) {
        updateTextComponent(connection, tag, "label");
        updateTextComponent(connection, tag, "tooltip");
    }

    protected void updateTextComponents(final UserConnection connection, final RegistryEntry[] entries, final String... keys) {
        for (final RegistryEntry entry : entries) {
            if (!(entry.tag() instanceof final CompoundTag tag)) {
                continue;
            }

            for (final String key : keys) {
                updateTextComponent(connection, tag, key);
            }
        }
    }

    protected void updateTextComponent(final UserConnection connection, @Nullable final CompoundTag tag, final String key) {
        if (tag != null && protocol.getComponentRewriter() != null) {
            protocol.getComponentRewriter().processTag(connection, tag.get(key));
        }
    }

    public void updateDialogBody(final UserConnection connection, final CompoundTag tag) {
        final String type = tag.getString("type");
        final ComponentRewriter componentRewriter = protocol.getComponentRewriter();
        if (Key.equals(type, "plain_message")) {
            if (componentRewriter != null) {
                componentRewriter.processTag(connection, tag.get("contents"));
            }
        } else if (Key.equals(type, "item")) {
            if (componentRewriter != null) {
                // Either a plain message or an inlined component
                final Tag description = tag.get("description");
                componentRewriter.processTag(connection, description);
                if (description instanceof final CompoundTag descriptionTag) {
                    componentRewriter.processTag(connection, descriptionTag.get("contents"));
                }
            }

            final StringTag itemIdTag = tag.getStringTag("item");
            if (itemIdTag != null) {
                final String mappedId = protocol.getMappingData().getFullItemMappings().mappedIdentifier(itemIdTag.getValue());
                if (mappedId != null) {
                    itemIdTag.setValue(mappedId);
                }
            } else if (componentRewriter != null) {
                componentRewriter.handleShowItem(connection, tag.getCompoundTag("item"));
            }
        }
    }

    public void updateEnchantments(final UserConnection connection, final RegistryEntry[] entries) {
        for (final RegistryEntry entry : entries) {
            if (entry.tag() == null) {
                continue;
            }

            final CompoundTag tag = (CompoundTag) entry.tag();
            updateTextComponent(connection, tag, "description");
            if (!Mappings.isFullIdentity(protocol.getMappingData().getFullItemMappings())) {
                updateItemList(tag.getListTag("supported_items", StringTag.class));
                updateItemList(tag.getListTag("primary_items", StringTag.class));
            }

            final CompoundTag effects = tag.getCompoundTag("effects");
            if (effects == null) {
                continue;
            }

            // Go through all effects, almost all of them may contain an "effect" element
            for (final Map.Entry<String, Tag> effectEntry : effects.entrySet()) {
                if (effectEntry.getValue() instanceof final CompoundTag compoundTag) {
                    updateNestedEffect(compoundTag);
                } else if (effectEntry.getValue() instanceof final ListTag<?> listTag && listTag.getElementType() == CompoundTag.class) {
                    for (final Tag effectTag : listTag) {
                        updateNestedEffect((CompoundTag) effectTag);
                    }
                }
            }

            final MappingData mappingData = protocol.getMappingData();
            if (mappingData == null) {
                continue;
            }

            if (mappingData.getAttributeMappings() != null) {
                updateAttributesFields(effects);
            }
        }
    }

    public void updateTrimMaterials(final UserConnection connection, final RegistryEntry[] entries) {
        updateTextComponents(connection, entries, "description");
        if (Mappings.isFullIdentity(protocol.getMappingData().getFullItemMappings())) {
            return;
        }

        for (final RegistryEntry entry : entries) {
            if (entry.tag() == null) {
                continue;
            }

            final StringTag ingredientTag = ((CompoundTag) entry.tag()).getStringTag("ingredient");
            if (ingredientTag == null) {
                continue;
            }

            updateItem(ingredientTag);
        }
    }

    public void updateJukeboxSongs(final UserConnection connection, final RegistryEntry[] entries) {
        updateTextComponents(connection, entries, "description");
        // can be overridden
    }

    public void updateDimensionTypes(final RegistryEntry[] entries) {
        for (final RegistryEntry entry : entries) {
            if (entry.tag() == null) {
                continue;
            }

            final CompoundTag attributes = ((CompoundTag) entry.tag()).getCompoundTag("attributes");
            if (attributes != null) {
                updateEnvironmentAttributes(attributes);
            }
        }
    }

    public void updateBiomes(final RegistryEntry[] entries) {
        for (final RegistryEntry entry : entries) {
            if (entry.tag() == null) {
                continue;
            }

            final CompoundTag tag = (CompoundTag) entry.tag();
            final CompoundTag attributes = tag.getCompoundTag("attributes");
            if (attributes != null) {
                updateEnvironmentAttributes(attributes);
            }

            final CompoundTag effects = tag.getCompoundTag("effects");
            if (effects == null) {
                continue;
            }

            final CompoundTag particle = effects.getCompoundTag("particle");
            if (particle != null) {
                handleParticleData(particle.getCompoundTag("options"));
            }
        }
    }

    protected void updateEnvironmentAttributes(final CompoundTag tag) {
        final MappingData mappings = protocol.getMappingData();
        if (mappings == null) {
            return;
        }

        if (mappings.changedEnvironmentAttributes() != null) {
            // Remove no longer present environment attributes, else the client throws
            for (final String attribute : mappings.changedEnvironmentAttributes()) {
                TagUtil.removeNamespaced(tag, attribute);
            }
        }

        Tag ambientParticles = TagUtil.getNamespacedTag(tag, "visual/ambient_particles");
        if (ambientParticles instanceof CompoundTag modifierTag) {
            ambientParticles = modifierTag.get("argument");
        }
        handleAmbientParticles(ambientParticles);

        Tag dripstoneParticle = TagUtil.getNamespacedTag(tag, "visual/default_dripstone_particle");
        if (dripstoneParticle instanceof CompoundTag modifierTag && modifierTag.contains("argument")) {
            dripstoneParticle = modifierTag.get("argument");
        }
        if (dripstoneParticle instanceof CompoundTag particle) {
            handleParticleData(particle);
        }
    }

    private void handleAmbientParticles(final @Nullable Tag ambientParticles) {
        if (!(ambientParticles instanceof ListTag<?> ambientParticlesList)) {
            return;
        }

        for (final Tag ambientParticle : ambientParticlesList) {
            if (!(ambientParticle instanceof CompoundTag ambientParticleTag)) {
                continue;
            }

            final CompoundTag particle = ambientParticleTag.getCompoundTag("particle");
            if (particle != null) {
                handleParticleData(particle);
            }
        }
    }

    public void updateTimelines(final RegistryEntry[] entries) {
        final MappingData mappings = protocol.getMappingData();
        if (mappings == null) {
            return;
        }

        for (final RegistryEntry entry : entries) {
            if (entry.tag() == null) {
                continue;
            }

            final CompoundTag tracks = ((CompoundTag) entry.tag()).getCompoundTag("tracks");
            if (tracks == null) {
                continue;
            }

            if (mappings.changedEnvironmentAttributes() != null) {
                for (final String attribute : mappings.changedEnvironmentAttributes()) {
                    TagUtil.removeNamespaced(tracks, attribute);
                }
            }

            final CompoundTag ambientParticlesTrack = TagUtil.getNamespacedCompoundTag(tracks, "visual/ambient_particles");
            if (ambientParticlesTrack == null) {
                continue;
            }

            final ListTag<CompoundTag> keyframes = ambientParticlesTrack.getListTag("keyframes", CompoundTag.class);
            if (keyframes != null) {
                for (final CompoundTag keyframe : keyframes) {
                    handleAmbientParticles(keyframe.get("value"));
                }
            }
        }
    }

    private void updateNestedEffect(final CompoundTag effectsTag) {
        final CompoundTag effect = effectsTag.getCompoundTag("effect");
        if (effect != null) {
            runEffectRewriters(effect);

            final ListTag<CompoundTag> innerEffects = effect.getListTag("effects", CompoundTag.class);
            if (innerEffects != null) {
                for (final CompoundTag innerEffect : innerEffects) {
                    runEffectRewriters(innerEffect);
                }
            }
        }

        final CompoundTag requirements = effectsTag.getCompoundTag("requirements");
        if (requirements != null) {
            updateEnchantmentTerm(requirements);
        }
    }

    public void updateEnchantmentTerm(final CompoundTag term) {
        String condition = term.getString("condition");
        if (condition == null) {
            condition = term.getString("type");
        }
        if (Key.equals(condition, "inverted")) {
            final CompoundTag childTerm = term.getCompoundTag("term");
            if (childTerm != null) {
                updateEnchantmentTerm(childTerm);
            }
        } else if (Key.equals(condition, "entity_properties")) {
            updateEntityPredicate(term.getCompoundTag("predicate"));
        } else if (Key.equals(condition, "damage_source_properties")) {
            final CompoundTag predicate = term.getCompoundTag("predicate");
            if (predicate != null) {
                updateEntityPredicate(predicate.getCompoundTag("source_entity"));
                updateEntityPredicate(predicate.getCompoundTag("direct_entity"));
            }
        } else if (Key.equals(condition, "block_state_property")) {
            updateType(term, "block", protocol.getMappingData().getFullBlockMappings());
        } else if (Key.equals(condition, "match_block")) {
            // Replace with a dummy value...
            replaceWithDummyAllOf(term, "terms");
        } else {
            final ListTag<CompoundTag> terms = term.getListTag("terms", CompoundTag.class);
            if (terms != null) {
                for (final CompoundTag childTerm : terms) {
                    updateEnchantmentTerm(childTerm);
                }
            }
        }
    }

    private void updateEntityPredicate(@Nullable final CompoundTag predicate) {
        if (predicate == null) {
            return;
        }

        // Namespaced in 26.2+
        final FullMappings entityMappings = protocol.getMappingData().getEntityMappings();
        updateType(predicate, "type", entityMappings);
        updateType(predicate, TagUtil.getNamespacedTagKey(predicate, "entity_type"), entityMappings);

        final CompoundTag effects = TagUtil.getNamespacedCompoundTag(predicate, "effects");
        if (effects != null) {
            effects.keySet().removeIf(this::isUnmappedMobEffect);
        }

        updateEntityPredicate(TagUtil.getNamespacedCompoundTag(predicate, "vehicle"));
        updateEntityPredicate(TagUtil.getNamespacedCompoundTag(predicate, "passenger"));
        updateEntityPredicate(TagUtil.getNamespacedCompoundTag(predicate, "targeted_entity"));
    }

    private void updateAttributesFields(final CompoundTag effects) {
        final ListTag<CompoundTag> attributesList = TagUtil.getNamespacedCompoundTagList(effects, "attributes");
        if (attributesList == null) {
            return;
        }

        for (final CompoundTag attributeData : attributesList) {
            updateType(attributeData, "attribute", protocol.getMappingData().getAttributeMappings());
        }
    }

    protected void handleParticleData(final CompoundTag particleData) {
        updateType(particleData, "type", protocol.getMappingData().getParticleMappings());

        final Tag blockState = particleData.get("block_state");
        if (blockState != null) {
            updateBlockState(blockState);
        }
    }

    private void runEffectRewriters(final CompoundTag effectTag) {
        String effect = effectTag.getString("type");
        if (effect == null) {
            return;
        }

        effect = Key.stripMinecraftNamespace(effect);
        if (enchantmentEffectsToRemove.contains(effect)) {
            replaceWithDummyAllOf(effectTag, "effects");
            return;
        }

        if (effect.equals("attribute")) {
            updateType(effectTag, "attribute", protocol.getMappingData().getAttributeMappings());
        } else if (effect.equals("spawn_particles")) {
            final CompoundTag particleData = effectTag.getCompoundTag("particle");
            if (particleData != null) {
                handleParticleData(particleData);
            }
        } else if (effect.equals("replace_disk") || effect.equals("replace_block")) {
            updateBlockStateProvider(effectTag.getCompoundTag("block_state"));
        } else if (effect.equals("apply_mob_effect")) {
            removeUnmappedMobEffects(effectTag, "to_apply");
        }

        final Consumer<CompoundTag> rewriter = enchantmentEffectHandlers.get(effect);
        if (rewriter != null) {
            rewriter.accept(effectTag);
        } else if (effect.equals("play_sound")) {
            updateType(effectTag, "sound", protocol.getMappingData().getFullSoundMappings());
        }
    }

    private void removeUnmappedMobEffects(final CompoundTag tag, final String key) {
        final Tag effects = tag.get(key);
        if (effects instanceof final StringTag effectTag) {
            if (isUnmappedMobEffect(effectTag.getValue())) {
                tag.put(key, new ListTag<>(StringTag.class));
            }
        } else if (effects instanceof final ListTag<?> effectsTag) {
            effectsTag.getValue().removeIf(effectTag -> effectTag instanceof final StringTag stringTag && isUnmappedMobEffect(stringTag.getValue()));
        }
    }

    private boolean isUnmappedMobEffect(final String effect) {
        return ComponentRewriterBase.isUnmapped(effect, EnumTypes.MOB_EFFECT, protocol.getMappingData().getMobEffectMappings());
    }

    public void updateBlockStateProviders(final RegistryEntry[] entries) {
        for (final RegistryEntry entry : entries) {
            if (entry.tag() == null) {
                continue;
            }

            updateBlockStateProvider((CompoundTag) entry.tag());
        }
    }

    @Override
    public boolean updateBlockStateProvider(final CompoundTag tag) {
        boolean changed = false;
        String type = tag.getString("type");
        if (type == null) {
            // Direct block state
            return updateBlockState(tag);
        }

        type = Key.stripMinecraftNamespace(type);
        switch (type) {
            case "simple", "rotated" -> {
                changed |= updateBlockState(tag.get("state"));
            }
            case "weighted" -> {
                for (final CompoundTag entry : tag.getListTag("entries", CompoundTag.class)) {
                    changed |= updateBlockState(entry.get("data"));
                }
            }
            case "noise_threshold" -> {
                changed |= updateBlockState(tag.get("default_state"));
                changed |= updateBlockStates(tag.getListTag("low_states"));
                changed |= updateBlockStates(tag.getListTag("high_states"));
            }
            case "noise", "dual_noise" -> {
                changed |= updateBlockStates(tag.getListTag("states"));
            }
            case "randomized_int_state" -> {
                changed |= updateBlockStateProvider(tag.getCompoundTag("source"));
                // "property" field is generic and can be left unchanged. If invalid, it'll be defaulted
            }
            case "rule_based_state" -> {
                final CompoundTag fallback = tag.getCompoundTag("fallback");
                if (fallback != null) {
                    changed |= updateBlockStateProvider(fallback);
                }

                // Clear rules since parsing block state predicates is quite a lot
                tag.put("rules", new ListTag<>(CompoundTag.class));
                changed = true;

                /*
                for (final CompoundTag entry : tag.getListTag("rules", CompoundTag.class)) {
                    changed |= updateBlockStateProvider(protocol, entry.getCompoundTag("then"));
                    // "if_true" block state predicate (different to the advancement block predicate)...
                }
                */
            }
            case "copy_properties" -> {
                changed |= updateBlockStateProvider(tag.getCompoundTag("source_block_state_provider"));
            }
        }
        return changed;
    }

    private boolean updateBlockStates(@Nullable final ListTag<?> statesTag) {
        if (statesTag == null) {
            return false;
        }

        boolean changed = false;
        for (final Tag stateTag : statesTag) {
            changed |= updateBlockState(stateTag);
        }
        return changed;
    }

    protected boolean updateBlockState(final Tag blockStateTag) {
        final FullMappings blockMappings = protocol.getMappingData().getFullBlockMappings();
        if (blockMappings == null) {
            return false;
        }

        if (blockStateTag instanceof CompoundTag compoundTag) {
            // {"id": "minecraft:grass_block", "properties": {"snowy": "true"}}
            final String block = compoundTag.getString("id");
            if (block == null) {
                // pre-26.3
                return false;
            }

            final int blockId = blockMappings.id(block);
            if (blockId == -1 || protocol.getMappingData().hasBlockChanged(blockId)) {
                // Return dummy block state
                compoundTag.putString("id", "minecraft:dirt");
                compoundTag.remove("properties");
                return true;
            }
        } else if (blockStateTag instanceof StringTag stringTag) {
            // Inlined block with default properties
            final int blockId = blockMappings.id(stringTag.getValue());
            if (blockId == -1 || protocol.getMappingData().hasBlockChanged(blockId)) {
                stringTag.setValue("minecraft:dirt");
                return true;
            }
        }

        return false;
    }

    private void replaceWithDummyAllOf(final CompoundTag tag, final String listKey) {
        // Replace with an empty all_of as a no-op
        tag.clear();
        tag.putString("type", "minecraft:all_of");
        tag.put(listKey, new ListTag<>(CompoundTag.class));
    }

    protected void updateType(final CompoundTag tag, final String key, final FullMappings mappings) {
        final Tag typeTag = tag.get(key);
        if (typeTag == null || Mappings.isFullIdentity(mappings)) {
            return;
        }

        if (typeTag instanceof StringTag stringTag) {
            setMappedOrDummyId(mappings, stringTag);
        } else if (typeTag instanceof ListTag<?> listTag && listTag.getElementType() == StringTag.class) {
            //noinspection unchecked
            final ListTag<StringTag> typesTag = (ListTag<StringTag>) listTag;
            for (final StringTag entry : typesTag) {
                setMappedOrDummyId(mappings, entry);
            }
        }
    }

    private void setMappedOrDummyId(final FullMappings mappings, final StringTag tag) {
        if (Key.stripMinecraftNamespace(tag.getValue()).startsWith("#")) {
            return;
        }

        String mappedType = mappings.mappedIdentifier(tag.getValue());
        if (mappedType == null) {
            mappedType = mappings.mappedIdentifier(0); // Dummy
        }
        tag.setValue(mappedType);
    }

    private void updateItemList(final ListTag<StringTag> listTag) {
        if (listTag == null) {
            return;
        }
        for (final StringTag tag : listTag) {
            updateItem(tag);
        }
    }

    private void updateItem(final StringTag tag) {
        final String mapped = protocol.getMappingData().getFullItemMappings().mappedIdentifier(tag.getValue());
        if (mapped != null) {
            tag.setValue(mapped);
        }
    }

    public RegistryEntry[] entriesFromTag(final CompoundTag tag) {
        final RegistryEntry[] entries = new RegistryEntry[tag.size()];
        int index = 0;
        for (final Map.Entry<String, Tag> entry : tag.entrySet()) {
            // Copy, as the tag is usually shared mapping data and may be modified by later protocols
            entries[index++] = new RegistryEntry(entry.getKey(), entry.getValue().copy());
        }
        return entries;
    }

    @Override
    public boolean shouldRemoveRegistry(final String registryKey) {
        return this.toRemove.contains(Key.stripMinecraftNamespace(registryKey));
    }

    @Override
    public boolean hasRegistriesToRemove() {
        return !this.toRemove.isEmpty();
    }

    @FunctionalInterface
    public interface TagHandler<T extends Tag> extends BiConsumer<String, T> {
    }
}
