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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.MappingData;
import com.viaversion.viaversion.api.data.entity.EntityTracker;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.minecraft.RegistryType;
import com.viaversion.viaversion.api.minecraft.SoundEvent;
import com.viaversion.viaversion.api.minecraft.Vector3d;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.data.version.StructuredDataKeys26_3;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.types.EntityDataTypes26_3;
import com.viaversion.viaversion.api.platform.providers.ViaProviders;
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
import com.viaversion.viaversion.protocols.v26_3to26_4.provider.LoginCompressionProvider;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.BlockItemPacketRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.BlockPacketRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.CommandPacketRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.EntityPacketRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.ParticleRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.RegistryDataRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.TagRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.storage.ProtocolStorables26_4;
import com.viaversion.viaversion.rewriter.RecipeDisplayRewriter;
import com.viaversion.viaversion.rewriter.RegistryDataRewriter;
import com.viaversion.viaversion.rewriter.SoundRewriter;
import com.viaversion.viaversion.rewriter.text.NBTComponentRewriter;
import com.viaversion.viaversion.util.ComponentUtil;
import com.viaversion.viaversion.util.Key;
import java.util.concurrent.ThreadLocalRandom;

import static com.viaversion.viaversion.util.ProtocolUtil.packetTypeMap;

public final class Protocol26_3To26_4 extends AbstractProtocol<ClientboundPacket26_3, ClientboundPacket26_4, ServerboundPacket26_3, ServerboundPacket26_3> {

    public static final MappingData26_4 MAPPINGS = new MappingData26_4();
    private static final String ONLINE_MODE_DISCONNECT = "This server runs in online mode, which is not supported for 26.4 clients through ViaVersion, as login encryption has fundamentally changed in 26.4.";
    private static final String COMPRESSION_DISCONNECT = "This platform does not support delaying login compression for 26.4 clients. Disable network compression on this server or use a platform supporting it.";
    private static final int COMPRESSION_OPTION = 1 << 1;
    private static final int SOUND_DISPENSER_PROJECTILE_LAUNCH = 1002;
    private static final int SOUND_FIREWORK_SHOOT = 1004;
    private static final int SOUND_WIND_CHARGE_SHOOT = 1051;
    private static final int BLOCKS_SOUND_SOURCE = 4;
    private static final String MOD_LIST_CHANNEL = "mod_list";
    private final EntityPacketRewriter26_4 entityRewriter = new EntityPacketRewriter26_4(this);
    private final BlockItemPacketRewriter26_4 itemRewriter = new BlockItemPacketRewriter26_4(this);
    private final BlockPacketRewriter26_4 blockRewriter = new BlockPacketRewriter26_4(this);
    private final ParticleRewriter26_4 particleRewriter = new ParticleRewriter26_4(this);
    private final TagRewriter26_4 tagRewriter = new TagRewriter26_4(this);
    private final NBTComponentRewriter<ClientboundPacket26_3> componentRewriter = new NBTComponentRewriter<>(this);
    private final RecipeDisplayRewriter<ClientboundPacket26_3> recipeRewriter = new RecipeDisplayRewriter26_3<>(this);
    private final RegistryDataRewriter registryDataRewriter = new RegistryDataRewriter26_4(this);

    public Protocol26_3To26_4() {
        super(ClientboundPacket26_3.class, ClientboundPacket26_4.class, ServerboundPacket26_3.class, ServerboundPacket26_3.class);
    }

    @Override
    protected void registerPackets() {
        super.registerPackets();

        registerServerbound(State.HANDSHAKE, ServerboundHandshakePackets.CLIENT_INTENTION, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Protocol version

            // 26.4 clients may append connection properties as a query to the host
            final String host = wrapper.read(Types.STRING);
            final int forwardingDataStart = host.indexOf('\0');
            final String hostName = forwardingDataStart != -1 ? host.substring(0, forwardingDataStart) : host;
            final int queryStart = hostName.indexOf('?');
            wrapper.write(Types.STRING, queryStart != -1 ? hostName.substring(0, queryStart) + host.substring(hostName.length()) : host);
        });

        registerLoginPackets();

        final CommandPacketRewriter26_4 commandRewriter = new CommandPacketRewriter26_4(this);
        replaceClientbound(ClientboundPackets26_3.COMMANDS, commandRewriter::handle26_4);

        registerClientbound(ClientboundPackets26_3.TRANSFER, this::appendTransferProperties);
        registerClientbound(ClientboundConfigurationPackets26_3.TRANSFER, this::appendTransferProperties);
        registerServerbound(ServerboundPackets26_3.CUSTOM_PAYLOAD, this::cancelModList);
        registerServerbound(ServerboundConfigurationPackets1_21_9.CUSTOM_PAYLOAD, this::cancelModList);

        blockRewriter.registerChunksBiomes(ClientboundPackets26_3.CHUNKS_BIOMES);

        final SoundRewriter<ClientboundPacket26_3> soundRewriter = new SoundRewriter<>(this);
        replaceClientbound(ClientboundPackets26_3.EXPLODE, wrapper -> {
            wrapper.passthrough(Types.DOUBLE); // X
            wrapper.passthrough(Types.DOUBLE); // Y
            wrapper.passthrough(Types.DOUBLE); // Z
            wrapper.passthrough(Types.FLOAT); // Radius
            wrapper.passthrough(Types.INT); // Block count

            // Player knockback is now sent in its own packet before the explosion
            if (wrapper.read(Types.BOOLEAN)) {
                final double knockbackX = wrapper.read(Types.DOUBLE);
                final double knockbackY = wrapper.read(Types.DOUBLE);
                final double knockbackZ = wrapper.read(Types.DOUBLE);
                sendPlayerKnockback(wrapper, new Vector3d(knockbackX, knockbackY, knockbackZ));
            }

            wrapper.write(Types.BOOLEAN, true); // Has explosion particle
            particleRewriter.passthroughParticle(wrapper);

            final Holder<SoundEvent> sound = wrapper.read(Types.SOUND_EVENT);
            final int blockParticleCount = wrapper.read(Types.VAR_INT);
            final Particle[] blockParticles = new Particle[blockParticleCount];
            final float[] scalings = new float[blockParticleCount];
            final float[] speeds = new float[blockParticleCount];
            final int[] weights = new int[blockParticleCount];
            for (int i = 0; i < blockParticleCount; i++) {
                blockParticles[i] = wrapper.read(particleRewriter.particleType());
                particleRewriter.rewriteParticle(wrapper.user(), blockParticles[i]);
                scalings[i] = wrapper.read(Types.FLOAT);
                speeds[i] = wrapper.read(Types.FLOAT);
                weights[i] = wrapper.read(Types.VAR_INT);
            }

            // The play sound boolean has been replaced by an optional sound
            final boolean playSound = wrapper.read(Types.BOOLEAN);
            wrapper.write(Types.OPTIONAL_SOUND_EVENT, playSound ? soundRewriter.rewriteSoundHolder(sound) : null);

            wrapper.write(Types.VAR_INT, blockParticleCount);
            for (int i = 0; i < blockParticleCount; i++) {
                wrapper.write(particleRewriter.mappedParticleType(), blockParticles[i]);
                wrapper.write(Types.FLOAT, scalings[i]);
                wrapper.write(Types.FLOAT, speeds[i]);
                wrapper.write(Types.VAR_INT, weights[i]);
            }
        });

        // Dispenser projectile sounds are no longer played through level events
        appendClientbound(ClientboundPackets26_3.LEVEL_EVENT, wrapper -> {
            final int event = wrapper.get(Types.INT, 0);
            final ThreadLocalRandom random = ThreadLocalRandom.current();
            switch (event) {
                case SOUND_DISPENSER_PROJECTILE_LAUNCH -> sendBlockSound(wrapper, "block.dispenser.launch", 1.0F, 1.2F);
                case SOUND_FIREWORK_SHOOT -> sendBlockSound(wrapper, "entity.firework_rocket.shoot", 1.0F, 1.2F);
                case SOUND_WIND_CHARGE_SHOOT -> sendBlockSound(wrapper, "entity.wind_charge.throw", 0.5F, 1 / 3F + random.nextFloat() * (0.5F - 1 / 3F));
                default -> {
                    return;
                }
            }
            wrapper.cancel();
        });
    }

    private void registerLoginPackets() {
        // Login encryption now uses key agreement with different session server hashes, none of which can be translated
        registerClientbound(State.LOGIN, ClientboundLoginPackets.HELLO, wrapper -> {
            wrapper.cancel();
            disconnectDuringLogin(wrapper.user(), ONLINE_MODE_DISCONNECT);
        });

        registerClientbound(State.LOGIN, ClientboundLoginPackets.LOGIN_COMPRESSION, wrapper -> {
            final int threshold = wrapper.passthrough(Types.VAR_INT);
            final ProtocolStorables26_4 storables = wrapper.user().storables(this);
            storables.setCompressionThreshold(threshold);
            if (threshold < 0) {
                return;
            }

            // 26.4 clients only enable compression after the login has been acknowledged, while older servers enable it right away
            final LoginCompressionProvider provider = Via.getManager().getProviders().get(LoginCompressionProvider.class);
            if (provider.delayCompression(wrapper.user())) {
                storables.setCompressionDelayed(true);
            } else {
                wrapper.cancel();
                disconnectDuringLogin(wrapper.user(), COMPRESSION_DISCONNECT);
            }
        });

        registerClientbound(State.LOGIN, ClientboundLoginPackets.LOGIN_FINISHED, wrapper -> {
            wrapper.passthrough(Types.UUID); // UUID
            wrapper.passthrough(Types.STRING); // Name
            wrapper.passthrough(Types.PROFILE_PROPERTY_ARRAY);
            wrapper.passthrough(Types.UUID); // Session id

            final ProtocolStorables26_4 storables = wrapper.user().storables(this);
            wrapper.write(Types.BYTE, (byte) (storables.compressionThreshold() >= 0 ? COMPRESSION_OPTION : 0)); // Options to enable
        });

        registerServerbound(State.LOGIN, ServerboundLoginPackets.LOGIN_ACKNOWLEDGED, wrapper -> {
            final ProtocolStorables26_4 storables = wrapper.user().storables(this);
            if (storables.compressionDelayed()) {
                storables.setCompressionDelayed(false);
                Via.getManager().getProviders().get(LoginCompressionProvider.class).enableDelayedCompression(wrapper.user());
            }
        });

        // Only sent in response to encryption, which can't be reached
        cancelServerbound(State.LOGIN, ServerboundLoginPackets.OPTIONS_APPLIED.getId());
    }

    private void disconnectDuringLogin(final UserConnection connection, final String message) {
        final PacketWrapper disconnect = PacketWrapper.create(ClientboundLoginPackets.LOGIN_DISCONNECT, connection);
        disconnect.write(Types.COMPONENT, ComponentUtil.plainToJson(message));
        disconnect.sendFutureRaw().addListener(future -> connection.getChannel().close());
    }

    private void appendTransferProperties(final PacketWrapper wrapper) {
        wrapper.passthrough(Types.STRING); // Host
        wrapper.passthrough(Types.VAR_INT); // Port
        wrapper.write(Types.VAR_INT, 0); // Properties
    }

    private void cancelModList(final PacketWrapper wrapper) {
        // Older servers don't know about the client's mods payload
        final String channel = wrapper.passthrough(Types.STRING);
        if (Key.stripMinecraftNamespace(channel).equals(MOD_LIST_CHANNEL)) {
            wrapper.cancel();
        }
    }

    private void sendPlayerKnockback(final PacketWrapper wrapper, final Vector3d knockback) {
        final EntityTracker tracker = entityRewriter.tracker(wrapper.user());
        if (!tracker.hasClientEntityId()) {
            return;
        }

        final PacketWrapper entityMotion = wrapper.create(ClientboundPackets26_4.ADD_ENTITY_MOTION);
        entityMotion.write(Types.VAR_INT, tracker.clientEntityId());
        entityMotion.write(Types.MOVEMENT_VECTOR, knockback);
        entityMotion.send(Protocol26_3To26_4.class);
    }

    private void sendBlockSound(final PacketWrapper wrapper, final String sound, final float volume, final float pitch) {
        final int soundId = MAPPINGS.getFullSoundMappings().mappedId(sound);
        if (soundId == -1) {
            return;
        }

        final BlockPosition position = wrapper.get(Types.BLOCK_POSITION1_14, 0);
        final PacketWrapper soundPacket = wrapper.create(ClientboundPackets26_4.SOUND);
        soundPacket.write(Types.SOUND_EVENT, Holder.of(soundId));
        soundPacket.write(Types.VAR_INT, BLOCKS_SOUND_SOURCE);
        soundPacket.write(Types.INT, position.x() * 8 + 4); // Block center, encoded with 3 decimal bits
        soundPacket.write(Types.INT, position.y() * 8 + 4);
        soundPacket.write(Types.INT, position.z() * 8 + 4);
        soundPacket.write(Types.FLOAT, volume);
        soundPacket.write(Types.FLOAT, pitch);
        soundPacket.write(Types.LONG, ThreadLocalRandom.current().nextLong()); // Seed
        soundPacket.send(Protocol26_3To26_4.class);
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
            StructuredDataKey.DISPENSE_BEHAVIOR, StructuredDataKey.COOKING_FUEL, StructuredDataKey.BREWING_FUEL, StructuredDataKey.MOB_VISIBILITY,
            StructuredDataKey.SIGN_TEXT_BACK, StructuredDataKey.SIGN_TEXT_FRONT, StructuredDataKey.WAXED, StructuredDataKey.CUSHION_COLOR,
            StructuredDataKey.ATTACK_ANIMATION, StructuredDataKey.INTERACT_ANIMATION);

        particleRewriter.onMappingDataLoaded();

        tagRewriter.renameTag(RegistryType.ENTITY, "freeze_immune_entity_types", "immune_to_freezing");
        tagRewriter.renameTag(RegistryType.ENTITY, "ignores_poison_and_regen", "immune_to_poison");
        tagRewriter.copyTag(RegistryType.ENTITY, "ignores_poison_and_regen", "immune_to_regeneration");

        // Entries for new registries and entries referenced by the client's builtin items
        for (final String registry : new String[]{"block_sound_set", "dispense_behavior", "block_transformer", "jukebox_song"}) {
            final CompoundTag entries = MAPPINGS.registryEntries(registry);
            registryDataRewriter.addEntries(registry, registryDataRewriter.entriesFromTag(entries));
        }

        super.onMappingDataLoaded();
    }

    @Override
    public void register(final ViaProviders providers) {
        providers.register(LoginCompressionProvider.class, new LoginCompressionProvider());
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
    public ParticleRewriter26_4 getParticleRewriter() {
        return particleRewriter;
    }

    @Override
    public TagRewriter26_4 getTagRewriter() {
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
