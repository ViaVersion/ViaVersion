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
package com.viaversion.viaversion.protocols.v26_3to26_4.rewriter;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.data.entity.EntityTracker;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.minecraft.SoundEvent;
import com.viaversion.viaversion.api.minecraft.Vector3d;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.data.Equippable;
import com.viaversion.viaversion.api.minecraft.item.data.consumable.Consumable1_21_2;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.chunk.ChunkBiomesType1_21_5;
import com.viaversion.viaversion.api.type.types.chunk.ChunkBiomesType26_4;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.rewriter.StructuredItemRewriter;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.util.MathUtil;
import java.util.ArrayList;
import java.util.List;
import org.checkerframework.checker.nullness.qual.Nullable;

public final class BlockItemPacketRewriter26_4 extends StructuredItemRewriter<ClientboundPacket26_3, ServerboundPacket26_3, Protocol26_3To26_4> {

    public BlockItemPacketRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);
    }

    @Override
    protected void registerPackets() {
        protocol.replaceClientbound(ClientboundPackets26_3.EXPLODE, wrapper -> {
            wrapper.passthrough(Types.DOUBLE); // Center X
            wrapper.passthrough(Types.DOUBLE); // Center Y
            wrapper.passthrough(Types.DOUBLE); // Center Z
            wrapper.passthrough(Types.FLOAT); // Radius
            wrapper.passthrough(Types.INT); // Block count

            Vector3d knockback = null;
            if (wrapper.read(Types.BOOLEAN)) {
                knockback = new Vector3d(
                    wrapper.read(Types.DOUBLE),
                    wrapper.read(Types.DOUBLE),
                    wrapper.read(Types.DOUBLE)
                );
            }

            final Particle explosionParticle = wrapper.read(protocol.getParticleRewriter().particleType());
            protocol.getParticleRewriter().rewriteParticle(wrapper.user(), explosionParticle);
            wrapper.write(Types.BOOLEAN, true);
            wrapper.write(protocol.getParticleRewriter().mappedParticleType(), explosionParticle);

            final Holder<SoundEvent> explosionSound = wrapper.read(Types.SOUND_EVENT);

            final int blockParticleCount = wrapper.read(Types.VAR_INT);
            final List<BlockParticleInfo> blockParticles = new ArrayList<>(blockParticleCount);
            for (int i = 0; i < blockParticleCount; i++) {
                final Particle particle = wrapper.read(protocol.getParticleRewriter().particleType());
                protocol.getParticleRewriter().rewriteParticle(wrapper.user(), particle);
                final float scaling = wrapper.read(Types.FLOAT);
                final float speed = wrapper.read(Types.FLOAT);
                final int weight = wrapper.read(Types.VAR_INT);
                blockParticles.add(new BlockParticleInfo(particle, scaling, speed, weight));
            }

            final boolean playSound = wrapper.read(Types.BOOLEAN);
            final Holder<SoundEvent> mappedSound = playSound ? protocol.getParticleRewriter().rewriteOptionalSound(explosionSound) : null;
            if (mappedSound != null) {
                wrapper.write(Types.BOOLEAN, true);
                wrapper.write(Types.SOUND_EVENT, mappedSound);
            } else {
                wrapper.write(Types.BOOLEAN, false);
            }

            wrapper.write(Types.VAR_INT, blockParticles.size());
            for (final BlockParticleInfo info : blockParticles) {
                wrapper.write(protocol.getParticleRewriter().mappedParticleType(), info.particle());
                wrapper.write(Types.FLOAT, info.scaling());
                wrapper.write(Types.FLOAT, info.speed());
                wrapper.write(Types.VAR_INT, info.weight());
            }

            if (knockback != null) {
                final int clientEntityId = protocol.getEntityRewriter().tracker(wrapper.user()).clientEntityId();
                if (clientEntityId != -1) {
                    final PacketWrapper motionPacket = wrapper.create(ClientboundPackets26_4.ADD_ENTITY_MOTION);
                    motionPacket.write(Types.VAR_INT, clientEntityId);
                    motionPacket.write(Types.LOW_PRECISION_VECTOR, knockback);
                    motionPacket.scheduleSend(Protocol26_3To26_4.class);
                }
            }
        });

        protocol.registerClientbound(ClientboundPackets26_3.CHUNKS_BIOMES, wrapper -> {
            final EntityTracker tracker = protocol.getEntityRewriter().tracker(wrapper.user());
            final int globalPaletteBiomeBits = MathUtil.ceilLog2(tracker.biomesSent());
            final Type<DataPalette[]> biomesType = new ChunkBiomesType1_21_5(tracker.currentWorldSectionHeight(), globalPaletteBiomeBits);
            final Type<DataPalette[]> newBiomesType = new ChunkBiomesType26_4(tracker.currentWorldSectionHeight(), globalPaletteBiomeBits);

            final int size = wrapper.passthrough(Types.VAR_INT);
            for (int i = 0; i < size; i++) {
                wrapper.passthrough(Types.CHUNK_POSITION);
                final DataPalette[] biomes = wrapper.read(biomesType);
                for (int s = 0; s < biomes.length; s++) {
                    biomes[s] = BlockPacketRewriter26_4.upscaleBiomePalette(biomes[s]);
                }
                wrapper.write(newBiomesType, biomes);
            }
        });
    }

    @Override
    protected void handleItemDataComponentsToClient(final UserConnection connection, final Item item, final StructuredDataContainer container) {
        upgradeData(container);
        super.handleItemDataComponentsToClient(connection, item, container);
    }

    @Override
    protected void handleItemDataComponentsToServer(final UserConnection connection, final Item item, final StructuredDataContainer container) {
        downgradeData(container);
        super.handleItemDataComponentsToServer(connection, item, container);
    }

    public static void upgradeData(final StructuredDataContainer container) {
        container.replaceKey(StructuredDataKey.TOOLTIP_DISPLAY, StructuredDataKey.TOOLTIP_DISPLAY26_4);
        container.replace(StructuredDataKey.CONSUMABLE26_3, StructuredDataKey.CONSUMABLE26_4, consumable -> {
            final Holder<SoundEvent> sound = toOptionalSound26_4(consumable.sound());
            if (sound == consumable.sound()) {
                return consumable;
            }
            return new Consumable1_21_2(consumable.consumeSeconds(), consumable.animationType(), sound, consumable.hasConsumeParticles(), consumable.consumeEffects());
        });
        container.replace(StructuredDataKey.EQUIPPABLE1_21_6, StructuredDataKey.EQUIPPABLE26_4, equippable -> {
            final Holder<SoundEvent> equipSound = toOptionalSound26_4(equippable.soundEvent());
            final Holder<SoundEvent> shearingSound = toOptionalSound26_4(equippable.shearingSound());
            if (equipSound == equippable.soundEvent() && shearingSound == equippable.shearingSound()) {
                return equippable;
            }
            return new Equippable(
                equippable.equipmentSlot(),
                equipSound,
                equippable.model(),
                equippable.cameraOverlay(),
                equippable.allowedEntities(),
                equippable.dispensable(),
                equippable.swappable(),
                equippable.damageOnHurt(),
                equippable.equipOnInteract(),
                equippable.canBeSheared(),
                shearingSound
            );
        });
    }

    public static void downgradeData(final StructuredDataContainer container) {
        container.replaceKey(StructuredDataKey.TOOLTIP_DISPLAY26_4, StructuredDataKey.TOOLTIP_DISPLAY);
        container.replace(StructuredDataKey.CONSUMABLE26_4, StructuredDataKey.CONSUMABLE26_3, consumable -> {
            if (consumable.sound() != null) {
                return consumable;
            }
            return new Consumable1_21_2(
                consumable.consumeSeconds(),
                consumable.animationType(),
                intentionallyEmptySoundHolder(),
                consumable.hasConsumeParticles(),
                consumable.consumeEffects()
            );
        });
        container.replace(StructuredDataKey.EQUIPPABLE26_4, StructuredDataKey.EQUIPPABLE1_21_6, equippable -> {
            if (equippable.soundEvent() != null && equippable.shearingSound() != null) {
                return equippable;
            }
            return new Equippable(
                equippable.equipmentSlot(),
                equippable.soundEvent() != null ? equippable.soundEvent() : intentionallyEmptySoundHolder(),
                equippable.model(),
                equippable.cameraOverlay(),
                equippable.allowedEntities(),
                equippable.dispensable(),
                equippable.swappable(),
                equippable.damageOnHurt(),
                equippable.equipOnInteract(),
                equippable.canBeSheared(),
                equippable.shearingSound() != null ? equippable.shearingSound() : intentionallyEmptySoundHolder()
            );
        });
    }

    public static @Nullable Holder<SoundEvent> toOptionalSound26_4(@Nullable final Holder<SoundEvent> sound) {
        if (sound == null || SoundEvent.isUnknown(sound)) {
            return null;
        }
        if (sound.isDirect() && Key.equals(sound.value().identifier(), "intentionally_empty")) {
            return null;
        }
        return sound;
    }

    private static Holder<SoundEvent> intentionallyEmptySoundHolder() {
        final int id = Protocol26_3To26_4.MAPPINGS.intentionallyEmptySoundId();
        return id != -1 ? Holder.of(id) : Holder.of(new SoundEvent("minecraft:intentionally_empty", null));
    }

    private record BlockParticleInfo(Particle particle, float scaling, float speed, int weight) {
    }
}
