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
package com.viaversion.viaversion.protocols.v26_3to26_4;

import com.google.common.base.Preconditions;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.FullMappings;
import com.viaversion.viaversion.api.data.MappingData;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.data.version.StructuredDataKeys26_3;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.types.EntityDataTypes26_3;
import com.viaversion.viaversion.api.protocol.AbstractProtocol;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.packet.provider.PacketTypesProvider;
import com.viaversion.viaversion.api.protocol.packet.provider.SimplePacketTypesProvider;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.misc.ParticleType;
import com.viaversion.viaversion.api.type.types.version.Types1_20_5;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocols.base.ClientboundLoginPackets;
import com.viaversion.viaversion.protocols.base.ServerboundLoginPackets;
import com.viaversion.viaversion.protocols.v1_21_7to1_21_9.packet.ServerboundConfigurationPackets1_21_9;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundConfigurationPackets26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.rewriter.RecipeDisplayRewriter26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.data.MappingData26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundConfigurationPackets26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPacket26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.BlockItemPacketRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.BlockPacketRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.CommandRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.ComponentRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.EntityPacketRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.ParticleRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.RegistryDataRewriter26_4;
import com.viaversion.viaversion.rewriter.BlockRewriter;
import com.viaversion.viaversion.rewriter.ParticleRewriter;
import com.viaversion.viaversion.rewriter.RecipeDisplayRewriter;
import com.viaversion.viaversion.rewriter.RegistryDataRewriter;
import com.viaversion.viaversion.rewriter.TagRewriter;
import com.viaversion.viaversion.rewriter.text.NBTComponentRewriter;
import com.viaversion.viaversion.util.Key;

import static com.viaversion.viaversion.util.ProtocolUtil.packetTypeMap;

public final class Protocol26_3To26_4 extends AbstractProtocol<ClientboundPacket26_3, ClientboundPacket26_4, ServerboundPacket26_3, ServerboundPacket26_3> {

    public static final MappingData26_4 MAPPINGS = new MappingData26_4();
    private static final int DEBUG_SUBSCRIPTION_ENTITY_PATHS = 5;
    private static final int CONTEXT_KEY_SET_GENERIC = 1;
    private static final int CONTEXT_KEY_SET_COMMAND_PREDICATE = 3;
    private static final int CONTEXT_KEY_SET_COMMAND_MODIFIER = 4;
    private static final int CONTEXT_KEY_SET_COMMAND_SLOT_SOURCE = 5;
    private static final int CONTEXT_KEY_SET_COMMAND_COMPUTE_DEFAULT = 6;

    private final EntityPacketRewriter26_4 entityRewriter = new EntityPacketRewriter26_4(this);
    private final BlockItemPacketRewriter26_4 itemRewriter = new BlockItemPacketRewriter26_4(this);
    private final BlockRewriter<ClientboundPacket26_3> blockRewriter = new BlockPacketRewriter26_4(this);
    private final ParticleRewriter<ClientboundPacket26_3> particleRewriter = new ParticleRewriter26_4(this);
    private final TagRewriter<ClientboundPacket26_3> tagRewriter = new TagRewriter<>(this);
    private final NBTComponentRewriter<ClientboundPacket26_3> componentRewriter = new ComponentRewriter26_4(this);
    private final RecipeDisplayRewriter<ClientboundPacket26_3> recipeRewriter = new RecipeDisplayRewriter26_3<>(this);
    private final RegistryDataRewriter registryDataRewriter = new RegistryDataRewriter26_4(this);

    public Protocol26_3To26_4() {
        super(ClientboundPacket26_3.class, ClientboundPacket26_4.class, ServerboundPacket26_3.class, ServerboundPacket26_3.class);
    }

    @Override
    protected void registerPackets() {
        super.registerPackets();

        registerClientbound(State.LOGIN, ClientboundLoginPackets.LOGIN_FINISHED, wrapper -> {
            wrapper.passthrough(Types.UUID); // UUID
            wrapper.passthrough(Types.STRING); // Name
            wrapper.passthrough(Types.PROFILE_PROPERTY_ARRAY);
            wrapper.passthrough(Types.UUID); // Session ID
            wrapper.write(Types.BYTE, (byte) 0); // Connection options
        });
        cancelServerbound(State.LOGIN, ServerboundLoginPackets.OPTIONS_APPLIED.getId());

        registerClientbound(ClientboundConfigurationPackets26_3.TRANSFER, this::handleTransfer);
        registerClientbound(ClientboundPackets26_3.TRANSFER, this::handleTransfer);

        replaceClientbound(ClientboundPackets26_3.COMMANDS, this::handleCommands);

        registerClientbound(ClientboundPackets26_3.DEBUG_ENTITY_VALUE, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Entity ID
            final int subscriptionId = wrapper.passthrough(Types.VAR_INT);
            if (subscriptionId == DEBUG_SUBSCRIPTION_ENTITY_PATHS && wrapper.passthrough(Types.BOOLEAN)) {
                wrapper.passthrough(Types.REMAINING_BYTES); // Path + maxNodeDistance
                wrapper.write(Types.VAR_INT, 0); // Stuck countdown
            }
        });
    }

    private void handleTransfer(final PacketWrapper wrapper) {
        wrapper.passthrough(Types.STRING); // Host
        wrapper.passthrough(Types.VAR_INT); // Port
        wrapper.write(Types.VAR_INT, 0); // Empty properties map
    }

    private void handleCommands(final PacketWrapper wrapper) {
        final FullMappings argumentMappings = MAPPINGS.getArgumentTypeMappings();
        final int size = wrapper.passthrough(Types.VAR_INT);
        for (int i = 0; i < size; i++) {
            final byte flags = wrapper.passthrough(Types.BYTE);
            wrapper.passthrough(Types.VAR_INT_ARRAY_PRIMITIVE); // Children indices
            if ((flags & 0x08) != 0) {
                wrapper.passthrough(Types.VAR_INT); // Redirect node index
            }

            final byte nodeType = (byte) (flags & 0x03);
            if (nodeType == 1 || nodeType == 2) {
                wrapper.passthrough(Types.STRING); // Name
            }

            if (nodeType == 2) {
                final int argumentTypeId = wrapper.read(Types.VAR_INT);
                final String argumentType = argumentMappings.identifier(argumentTypeId);
                if (argumentType == null) {
                    Preconditions.checkArgument(argumentTypeId >= argumentMappings.size(), "Unknown argument type id %s", argumentTypeId);
                    final int idx = argumentTypeId - argumentMappings.size();
                    wrapper.write(Types.VAR_INT, argumentMappings.mappedSize() + idx);
                } else if (argumentType.equals("brigadier:string")) {
                    final int behavior = wrapper.read(Types.VAR_INT);
                    final String mappedName = switch (behavior) {
                        case 0 -> "minecraft:word";
                        case 1 -> "minecraft:quoted_string";
                        default -> "minecraft:greedy_string";
                    };
                    wrapper.write(Types.VAR_INT, argumentMappings.mappedId(mappedName));
                } else {
                    final String mappedType = argumentMappings.mappedIdentifier(argumentType);
                    Preconditions.checkNotNull(mappedType, "No mapping for argument type %s", argumentType);
                    wrapper.write(Types.VAR_INT, argumentMappings.mappedId(mappedType));
                    handleCommandArgumentPayload(wrapper, argumentType);
                }

                if ((flags & 0x10) != 0) {
                    final String suggestion = wrapper.read(Types.STRING);
                    final int suggestionTypeId = switch (Key.stripMinecraftNamespace(suggestion)) {
                        case "available_sounds" -> CommandRewriter26_4.SUGGESTION_AVAILABLE_SOUNDS;
                        case "summonable_entities" -> CommandRewriter26_4.SUGGESTION_SUMMONABLE_ENTITIES;
                        case "post_effects" -> CommandRewriter26_4.SUGGESTION_POST_EFFECTS;
                        default -> CommandRewriter26_4.SUGGESTION_ASK_SERVER;
                    };
                    wrapper.write(Types.VAR_INT, suggestionTypeId);
                }
            }
        }

        wrapper.passthrough(Types.VAR_INT); // Root node index
    }

    private static void handleCommandArgumentPayload(final PacketWrapper wrapper, final String argumentType) {
        switch (argumentType) {
            case "brigadier:double" -> {
                final byte propertyFlags = wrapper.passthrough(Types.BYTE);
                if ((propertyFlags & 0x01) != 0) {
                    wrapper.passthrough(Types.DOUBLE);
                }
                if ((propertyFlags & 0x02) != 0) {
                    wrapper.passthrough(Types.DOUBLE);
                }
            }
            case "brigadier:float" -> {
                final byte propertyFlags = wrapper.passthrough(Types.BYTE);
                if ((propertyFlags & 0x01) != 0) {
                    wrapper.passthrough(Types.FLOAT);
                }
                if ((propertyFlags & 0x02) != 0) {
                    wrapper.passthrough(Types.FLOAT);
                }
            }
            case "brigadier:integer" -> {
                final byte propertyFlags = wrapper.passthrough(Types.BYTE);
                if ((propertyFlags & 0x01) != 0) {
                    wrapper.passthrough(Types.INT);
                }
                if ((propertyFlags & 0x02) != 0) {
                    wrapper.passthrough(Types.INT);
                }
            }
            case "brigadier:long" -> {
                final byte propertyFlags = wrapper.passthrough(Types.BYTE);
                if ((propertyFlags & 0x01) != 0) {
                    wrapper.passthrough(Types.LONG);
                }
                if ((propertyFlags & 0x02) != 0) {
                    wrapper.passthrough(Types.LONG);
                }
            }
            case "minecraft:time" -> {
                final int min = wrapper.read(Types.INT);
                wrapper.write(Types.BYTE, (byte) 0x01); // hasMin only
                wrapper.write(Types.INT, min);
            }
            case "minecraft:vec2", "minecraft:vec3" -> wrapper.write(Types.BOOLEAN, true); // centerCorrect
            case "minecraft:context_float_provider", "minecraft:context_int_provider" ->
                wrapper.write(Types.VAR_INT, CONTEXT_KEY_SET_COMMAND_COMPUTE_DEFAULT);
            case "minecraft:loot_modifier" -> wrapper.write(Types.VAR_INT, CONTEXT_KEY_SET_COMMAND_MODIFIER);
            case "minecraft:loot_predicate" -> wrapper.write(Types.VAR_INT, CONTEXT_KEY_SET_COMMAND_PREDICATE);
            case "minecraft:loot_table" -> wrapper.write(Types.VAR_INT, CONTEXT_KEY_SET_GENERIC);
            case "minecraft:slot_source" -> wrapper.write(Types.VAR_INT, CONTEXT_KEY_SET_COMMAND_SLOT_SOURCE);
            case "minecraft:entity", "minecraft:score_holder" -> wrapper.passthrough(Types.BYTE);
            case "minecraft:resource", "minecraft:resource_key", "minecraft:resource_or_tag",
                 "minecraft:resource_or_tag_key", "minecraft:resource_selector" -> wrapper.passthrough(Types.STRING);
        }
    }

    @Override
    protected void onMappingDataLoaded() {
        EntityTypes26_4.initialize(this);
        ParticleType.Fillers.fill26_4(this);
        mappedTypes().structuredData.filler(this).add(StructuredDataKey.CUSTOM_DATA, StructuredDataKey.MAX_STACK_SIZE, StructuredDataKey.MAX_DAMAGE,
            StructuredDataKey.UNBREAKABLE1_21_5, StructuredDataKey.RARITY, StructuredDataKey.TOOLTIP_DISPLAY26_4, StructuredDataKey.DAMAGE_RESISTANT26_1,
            StructuredDataKey.CUSTOM_NAME, StructuredDataKey.LORE, StructuredDataKey.ENCHANTMENTS1_21_5,
            StructuredDataKey.CUSTOM_MODEL_DATA1_21_4, StructuredDataKey.BLOCKS_ATTACKS26_1, StructuredDataKey.PROVIDES_BANNER_PATTERNS26_1,
            StructuredDataKey.REPAIR_COST, StructuredDataKey.CREATIVE_SLOT_LOCK, StructuredDataKey.ENCHANTMENT_GLINT_OVERRIDE,
            StructuredDataKey.INTANGIBLE_PROJECTILE, StructuredDataKey.STORED_ENCHANTMENTS1_21_5, StructuredDataKey.DYED_COLOR1_21_5,
            StructuredDataKey.MAP_ID, StructuredDataKey.MAP_DECORATIONS, StructuredDataKey.MAP_POST_PROCESSING,
            StructuredDataKey.POTION_CONTENTS1_21_2, StructuredDataKey.SUSPICIOUS_STEW_EFFECTS, StructuredDataKey.WRITABLE_BOOK_CONTENT,
            StructuredDataKey.WRITTEN_BOOK_CONTENT, StructuredDataKey.TRIM26_3, StructuredDataKey.DEBUG_STICK_STATE, StructuredDataKey.ENTITY_DATA1_21_9,
            StructuredDataKey.BUCKET_ENTITY_DATA, StructuredDataKey.BLOCK_ENTITY_DATA1_21_9, StructuredDataKey.INSTRUMENT26_3,
            StructuredDataKey.RECIPES, StructuredDataKey.LODESTONE_TRACKER, StructuredDataKey.FIREWORK_EXPLOSION, StructuredDataKey.FIREWORKS,
            StructuredDataKey.PROFILE1_21_9, StructuredDataKey.NOTE_BLOCK_SOUND, StructuredDataKey.BANNER_PATTERNS, StructuredDataKey.BASE_COLOR,
            StructuredDataKey.BLOCK_STATE, StructuredDataKey.BEES1_21_9, StructuredDataKey.LOCK1_21_2,
            StructuredDataKey.CONTAINER_LOOT, StructuredDataKey.TOOL1_21_5, StructuredDataKey.ITEM_NAME, StructuredDataKey.OMINOUS_BOTTLE_AMPLIFIER,
            StructuredDataKey.FOOD1_21_2, StructuredDataKey.JUKEBOX_PLAYABLE26_1, StructuredDataKey.ATTRIBUTE_MODIFIERS1_21_6,
            StructuredDataKey.REPAIRABLE, StructuredDataKey.ENCHANTABLE, StructuredDataKey.CONSUMABLE26_4, StructuredDataKey.ATTACK_RANGE,
            StructuredDataKey.USE_COOLDOWN, StructuredDataKey.DAMAGE, StructuredDataKey.EQUIPPABLE26_4, StructuredDataKey.ITEM_MODEL,
            StructuredDataKey.GLIDER, StructuredDataKey.TOOLTIP_STYLE, StructuredDataKey.DEATH_PROTECTION26_3, StructuredDataKey.WEAPON,
            StructuredDataKey.POTION_DURATION_SCALE, StructuredDataKey.VILLAGER_VARIANT, StructuredDataKey.WOLF_VARIANT, StructuredDataKey.WOLF_COLLAR,
            StructuredDataKey.FOX_VARIANT, StructuredDataKey.SALMON_SIZE, StructuredDataKey.PARROT_VARIANT, StructuredDataKey.TROPICAL_FISH_PATTERN,
            StructuredDataKey.TROPICAL_FISH_BASE_COLOR, StructuredDataKey.TROPICAL_FISH_PATTERN_COLOR, StructuredDataKey.MOOSHROOM_VARIANT,
            StructuredDataKey.RABBIT_VARIANT, StructuredDataKey.PIG_VARIANT, StructuredDataKey.FROG_VARIANT, StructuredDataKey.HORSE_VARIANT,
            StructuredDataKey.PAINTING_VARIANT, StructuredDataKey.LLAMA_VARIANT, StructuredDataKey.AXOLOTL_VARIANT, StructuredDataKey.CAT_VARIANT,
            StructuredDataKey.CAT_COLLAR, StructuredDataKey.SHEEP_COLOR, StructuredDataKey.SHULKER_COLOR, StructuredDataKey.PROVIDES_TRIM_MATERIAL26_3,
            StructuredDataKey.BREAK_SOUND, StructuredDataKey.COW_VARIANT, StructuredDataKey.CHICKEN_VARIANT26_1, StructuredDataKey.WOLF_SOUND_VARIANT,
            StructuredDataKey.USE_EFFECTS, StructuredDataKey.MINIMUM_ATTACK_CHARGE, StructuredDataKey.DAMAGE_TYPE26_1, StructuredDataKey.PIERCING_WEAPON,
            StructuredDataKey.KINETIC_WEAPON, StructuredDataKey.ZOMBIE_NAUTILUS_VARIANT26_1, StructuredDataKey.ADDITIONAL_TRADE_COST,
            StructuredDataKey.DYE, StructuredDataKey.PIG_SOUND_VARIANT, StructuredDataKey.COW_SOUND_VARIANT, StructuredDataKey.CHICKEN_SOUND_VARIANT, StructuredDataKey.CAT_SOUND_VARIANT,
            StructuredDataKey.PROVIDES_POTTERY_PATTERN, StructuredDataKey.BLOCK_TRANSFORMER, StructuredDataKey.COMPOSTABLE, StructuredDataKey.VILLAGER_FOOD,
            StructuredDataKey.COOKING_FUEL, StructuredDataKey.BREWING_FUEL, StructuredDataKey.MOB_VISIBILITY, StructuredDataKey.SIGN_TEXT_BACK, StructuredDataKey.SIGN_TEXT_FRONT,
            StructuredDataKey.WAXED, StructuredDataKey.CUSHION_COLOR, StructuredDataKey.ATTACK_ANIMATION, StructuredDataKey.INTERACT_ANIMATION);

        registryDataRewriter.addEntries("block_sound_set", registryDataRewriter.entriesFromTag(MAPPINGS.blockSoundSetRegistry()));

        super.onMappingDataLoaded();
    }

    @Override
    public void init(final UserConnection connection) {
        addEntityTracker(connection);
        addItemHasher(connection);
    }

    @Override
    public MappingData getMappingData() {
        return MAPPINGS;
    }

    @Override
    public EntityPacketRewriter26_4 getEntityRewriter() {
        return entityRewriter;
    }

    @Override
    public BlockItemPacketRewriter26_4 getItemRewriter() {
        return itemRewriter;
    }

    @Override
    public BlockRewriter<ClientboundPacket26_3> getBlockRewriter() {
        return blockRewriter;
    }

    @Override
    public RegistryDataRewriter getRegistryDataRewriter() {
        return registryDataRewriter;
    }

    @Override
    public RecipeDisplayRewriter<ClientboundPacket26_3> getRecipeRewriter() {
        return recipeRewriter;
    }

    @Override
    public ParticleRewriter<ClientboundPacket26_3> getParticleRewriter() {
        return particleRewriter;
    }

    @Override
    public TagRewriter<ClientboundPacket26_3> getTagRewriter() {
        return tagRewriter;
    }

    @Override
    public NBTComponentRewriter<ClientboundPacket26_3> getComponentRewriter() {
        return componentRewriter;
    }

    @Override
    public Types1_20_5<StructuredDataKeys26_3, EntityDataTypes26_3> types() {
        return VersionedTypes.V26_3;
    }

    @Override
    public Types1_20_5<StructuredDataKeys26_3, EntityDataTypes26_3> mappedTypes() {
        return VersionedTypes.V26_4;
    }

    @Override
    protected PacketTypesProvider<ClientboundPacket26_3, ClientboundPacket26_4, ServerboundPacket26_3, ServerboundPacket26_3> createPacketTypesProvider() {
        return new SimplePacketTypesProvider<>(
            packetTypeMap(unmappedClientboundPacketType, ClientboundPackets26_3.class, ClientboundConfigurationPackets26_3.class),
            packetTypeMap(mappedClientboundPacketType, ClientboundPackets26_4.class, ClientboundConfigurationPackets26_4.class),
            packetTypeMap(mappedServerboundPacketType, ServerboundPackets26_3.class, ServerboundConfigurationPackets1_21_9.class),
            packetTypeMap(unmappedServerboundPacketType, ServerboundPackets26_3.class, ServerboundConfigurationPackets1_21_9.class)
        );
    }
}
