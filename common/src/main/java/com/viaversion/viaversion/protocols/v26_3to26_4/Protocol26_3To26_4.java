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

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.MappingData;
import com.viaversion.viaversion.api.data.entity.EntityTracker;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.SoundEvent;
import com.viaversion.viaversion.api.minecraft.Vector3d;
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
import com.viaversion.viaversion.connection.ProtocolStorablesBase;
import com.viaversion.viaversion.protocols.base.ClientboundLoginPackets;
import com.viaversion.viaversion.protocols.base.ServerboundHandshakePackets;
import com.viaversion.viaversion.protocols.base.ServerboundLoginPackets;
import com.viaversion.viaversion.protocols.v1_19_3to1_19_4.rewriter.CommandRewriter1_19_4;
import com.viaversion.viaversion.protocols.v1_21_11to26_1.Protocol1_21_11To26_1;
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
import com.viaversion.viaversion.protocols.v26_3to26_4.storage.CompressionOptionsHandler;
import com.viaversion.viaversion.protocols.v26_3to26_4.storage.ProtocolStorables26_4;
import com.viaversion.viaversion.rewriter.ParticleRewriter;
import com.viaversion.viaversion.rewriter.RecipeDisplayRewriter;
import com.viaversion.viaversion.rewriter.RegistryDataRewriter;
import com.viaversion.viaversion.rewriter.SoundRewriter;
import com.viaversion.viaversion.rewriter.TagRewriter;
import com.viaversion.viaversion.rewriter.text.NBTComponentRewriter;
import com.viaversion.viaversion.util.Key;
import io.netty.channel.ChannelPipeline;

import static com.viaversion.viaversion.util.ProtocolUtil.packetTypeMap;

public final class Protocol26_3To26_4 extends AbstractProtocol<ClientboundPacket26_3, ClientboundPacket26_4, ServerboundPacket26_3, ServerboundPacket26_3> {

    public static final MappingData26_4 MAPPINGS = new MappingData26_4();
    private static final byte ENCRYPTION_OPTION = 1;
    private static final byte COMPRESSION_OPTION = 2;
    private final EntityPacketRewriter26_4 entityRewriter = new EntityPacketRewriter26_4(this);
    private final BlockItemPacketRewriter26_4 itemRewriter = new BlockItemPacketRewriter26_4(this);
    private final BlockPacketRewriter26_4 blockRewriter = new BlockPacketRewriter26_4(this);
    private final ParticleRewriter<ClientboundPacket26_3> particleRewriter = new ParticleRewriter<>(this);
    private final TagRewriter<ClientboundPacket26_3> tagRewriter = new TagRewriter<>(this);
    private final NBTComponentRewriter<ClientboundPacket26_3> componentRewriter = new ComponentRewriter26_4(this);
    private final RecipeDisplayRewriter<ClientboundPacket26_3> recipeRewriter = new RecipeDisplayRewriter26_3<>(this);
    private final RegistryDataRewriter registryDataRewriter = new RegistryDataRewriter(this);
    private final SoundRewriter<ClientboundPacket26_3> soundRewriter = new SoundRewriter<>(this);

    public Protocol26_3To26_4() {
        super(ClientboundPacket26_3.class, ClientboundPacket26_4.class, ServerboundPacket26_3.class, ServerboundPacket26_3.class);
    }

    @Override
    protected void registerPackets() {
        super.registerPackets();

        registerClientbound(ClientboundPackets26_3.TRANSFER, this::handleTransfer);
        registerClientbound(ClientboundConfigurationPackets26_3.TRANSFER, this::handleTransfer);

        blockRewriter.registerChunksBiomes(ClientboundPackets26_3.CHUNKS_BIOMES);

        final CommandRewriter1_19_4<ClientboundPacket26_3> commandRewriter = new CommandRewriter1_19_4<>(this) {
            @Override
            public void handleArgument(final PacketWrapper wrapper, final String argumentType) {
                switch (argumentType) {
                    case "minecraft:time" -> {
                        wrapper.write(Types.BYTE, (byte) 0x01); // Flags with minimum set
                        wrapper.passthrough(Types.INT); // Minimum
                    }
                    case "minecraft:vec2", "minecraft:vec3" -> wrapper.write(Types.BOOLEAN, true); // Auto center
                    case "minecraft:loot_table", "minecraft:loot_predicate", "minecraft:loot_modifier", "minecraft:context_float_provider",
                         "minecraft:context_int_provider", "minecraft:slot_source" -> wrapper.write(Types.VAR_INT, 1); // Generic context
                    default -> super.handleArgument(wrapper, argumentType);
                }
            }

            @Override
            protected void handleSuggestionType(final PacketWrapper wrapper) {
                // Now a registry entry
                final String suggestionType = Key.stripMinecraftNamespace(wrapper.read(Types.STRING));
                final int suggestionTypeId = switch (suggestionType) {
                    case "available_sounds" -> 1;
                    case "summonable_entities" -> 2;
                    case "post_effects" -> 3;
                    default -> 0; // ask server
                };
                wrapper.write(Types.VAR_INT, suggestionTypeId);
            }

            @Override
            protected String mappedStringArgumentType() {
                return "string";
            }
        };
        replaceClientbound(ClientboundPackets26_3.COMMANDS, commandRewriter::handle1_19);

        replaceClientbound(ClientboundPackets26_3.EXPLODE, wrapper -> {
            wrapper.passthrough(Types.DOUBLE); // X
            wrapper.passthrough(Types.DOUBLE); // Y
            wrapper.passthrough(Types.DOUBLE); // Z
            wrapper.passthrough(Types.FLOAT); // Power
            wrapper.passthrough(Types.INT); // Block count

            // Knockback is now sent separately
            if (wrapper.read(Types.BOOLEAN)) {
                final Vector3d knockback = wrapper.read(Types.VECTOR3D);
                final EntityTracker tracker = entityRewriter.tracker(wrapper.user());
                if (tracker.hasClientEntityId()) {
                    final PacketWrapper addEntityMotion = wrapper.create(ClientboundPackets26_4.ADD_ENTITY_MOTION);
                    addEntityMotion.write(Types.VAR_INT, tracker.clientEntityId());
                    addEntityMotion.write(Types.LOW_PRECISION_VECTOR, knockback);
                    addEntityMotion.send(Protocol26_3To26_4.class);
                }
            }

            wrapper.write(Types.BOOLEAN, true); // Explosion particle is now optional
            particleRewriter.passthroughParticle(wrapper);

            // Explosion sound is now optional, set after reading the removed play sound boolean at the end
            final Holder<SoundEvent> sound = wrapper.read(Types.SOUND_EVENT);
            wrapper.write(Types.OPTIONAL_SOUND_EVENT, null);

            final int blockParticles = wrapper.passthrough(Types.VAR_INT);
            for (int i = 0; i < blockParticles; i++) {
                particleRewriter.passthroughParticle(wrapper);
                wrapper.passthrough(Types.FLOAT); // Scaling
                wrapper.passthrough(Types.FLOAT); // Speed
                wrapper.passthrough(Types.VAR_INT); // Weight
            }

            if (wrapper.read(Types.BOOLEAN)) {
                wrapper.set(Types.OPTIONAL_SOUND_EVENT, 0, soundRewriter.rewriteOptionalSoundEvent(sound));
            }
        });

        appendClientbound(ClientboundConfigurationPackets26_3.FINISH_CONFIGURATION, wrapper -> {
            final PacketWrapper blockSoundSetsPacket = wrapper.create(ClientboundConfigurationPackets26_3.REGISTRY_DATA);
            blockSoundSetsPacket.write(Types.STRING, "block_sound_set");
            blockSoundSetsPacket.write(Types.REGISTRY_ENTRY_ARRAY, registryDataRewriter.entriesFromTag(MAPPINGS.blockSoundSetRegistry()));
            blockSoundSetsPacket.send(Protocol26_3To26_4.class);
        });

        // Client intention now allows additional query params, but those are backwards compatible.
        // Strip down if needed to stay under the old 255 limit
        registerServerbound(State.HANDSHAKE, ServerboundHandshakePackets.CLIENT_INTENTION, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Protocol version
            final String host = wrapper.read(Types.STRING);
            wrapper.write(Types.STRING, stripQueryParams(host));
        });

        registerClientbound(State.LOGIN, ClientboundLoginPackets.LOGIN_FINISHED, wrapper -> {
            wrapper.passthrough(Types.UUID); // UUID
            wrapper.passthrough(Types.STRING); // Name
            wrapper.passthrough(Types.PROFILE_PROPERTY_ARRAY);
            wrapper.passthrough(Types.UUID); // Session id

            wrapper.write(Types.BYTE, (byte) 0); // Options to apply
        });

        // The client now only enables encryption once told to, old servers enable it right after receiving the key.
        // Hold the key until the client has acknowledged the options, then send it
        registerServerbound(State.LOGIN, ServerboundLoginPackets.ENCRYPTION_KEY, wrapper -> {
            wrapper.cancel();

            final byte[] encryptedSecretKey = wrapper.read(Types.BYTE_ARRAY_PRIMITIVE);
            final byte[] encryptedChallenge = wrapper.read(Types.BYTE_ARRAY_PRIMITIVE);
            final ProtocolStorables26_4 storables = wrapper.user().storables(Protocol26_3To26_4.this);
            storables.setPendingEncryptionKey(encryptedSecretKey, encryptedChallenge);

            final PacketWrapper applyOptions = wrapper.create(ClientboundLoginPackets.APPLY_OPTIONS);
            applyOptions.write(Types.BYTE, ENCRYPTION_OPTION);
            applyOptions.send(Protocol26_3To26_4.class);
        });
        registerServerbound(State.LOGIN, ServerboundLoginPackets.OPTIONS_APPLIED, wrapper -> {
            final ProtocolStorables26_4 storables = wrapper.user().storables(Protocol26_3To26_4.this);
            if (!storables.hasPendingEncryptionKey()) {
                wrapper.cancel();

                final ChannelPipeline pipeline = wrapper.user().getChannel().pipeline();
                if (pipeline.get(CompressionOptionsHandler.NAME) instanceof final CompressionOptionsHandler handler) {
                    handler.release(pipeline);
                }
                return;
            }

            wrapper.setPacketType(ServerboundLoginPackets.ENCRYPTION_KEY);
            wrapper.write(Types.BYTE_ARRAY_PRIMITIVE, storables.pendingEncryptedSecretKey());
            wrapper.write(Types.BYTE_ARRAY_PRIMITIVE, storables.pendingEncryptedChallenge());
            storables.clearPendingEncryptionKey();
        });
        registerClientbound(State.LOGIN, ClientboundLoginPackets.SETUP_COMPRESSION, wrapper -> {
            if (!wrapper.user().isClientSide()) {
                // Servers enable compression once this packet has been sent, hold that back until the client has acknowledged it
                final CompressionOptionsHandler handler = new CompressionOptionsHandler(COMPRESSION_OPTION);
                wrapper.user().getChannel().pipeline().addBefore(Via.getManager().getInjector().getEncoderName(), CompressionOptionsHandler.NAME, handler);
                return;
            }

            wrapper.send(Protocol26_3To26_4.class);
            wrapper.cancel();

            final PacketWrapper applyOptions = wrapper.create(ClientboundLoginPackets.APPLY_OPTIONS);
            applyOptions.write(Types.BYTE, COMPRESSION_OPTION);
            applyOptions.send(Protocol26_3To26_4.class);
        });

        registryDataRewriter.addEntries("jukebox_song", Protocol1_21_11To26_1.createJukeboxPlayableEntry("flurry"));
    }

    private static String stripQueryParams(final String host) {
        if (host.length() <= 255) {
            return host;
        }

        final int queryStart = host.indexOf('?');
        if (queryStart == -1) {
            return host;
        }
        return host.substring(0, queryStart);
    }

    private void handleTransfer(final PacketWrapper wrapper) {
        wrapper.passthrough(Types.STRING); // Host
        wrapper.passthrough(Types.VAR_INT); // Port
        wrapper.write(Types.VAR_INT, 0); // No properties
    }

    @Override
    protected void onMappingDataLoaded() {
        EntityTypes26_4.initialize(this);
        ParticleType.Fillers.fill26_2(this);
        mappedTypes().structuredData.filler(this).add(StructuredDataKey.CUSTOM_DATA, StructuredDataKey.MAX_STACK_SIZE, StructuredDataKey.MAX_DAMAGE,
            StructuredDataKey.UNBREAKABLE1_21_5, StructuredDataKey.RARITY, StructuredDataKey.TOOLTIP_DISPLAY, StructuredDataKey.DAMAGE_RESISTANT26_1,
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
        super.onMappingDataLoaded();
    }

    @Override
    public ProtocolStorablesBase createStorables() {
        return new ProtocolStorables26_4();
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
    public BlockPacketRewriter26_4 getBlockRewriter() {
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
