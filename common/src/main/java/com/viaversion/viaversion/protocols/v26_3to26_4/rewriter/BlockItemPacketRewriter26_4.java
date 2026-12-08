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
import com.viaversion.viaversion.api.data.FullMappings;
import com.viaversion.viaversion.api.data.item.ItemHasher;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.SoundEvent;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.data.Equippable;
import com.viaversion.viaversion.api.minecraft.item.data.consumable.Consumable1_21_2;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.rewriter.StructuredItemRewriter;
import com.viaversion.viaversion.util.Key;
import org.checkerframework.checker.nullness.qual.Nullable;

public final class BlockItemPacketRewriter26_4 extends StructuredItemRewriter<ClientboundPacket26_3, ServerboundPacket26_3, Protocol26_3To26_4> {

    // Older versions used this sound to explicitly play no sound, 26.4 uses an absent sound instead
    private static final String EMPTY_SOUND = "intentionally_empty";

    public BlockItemPacketRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);
    }

    @Override
    protected void handleRewritablesToClient(final UserConnection connection, final StructuredDataContainer container, @Nullable final ItemHasher itemHasher) {
        // Has to happen before the sounds are remapped, as the empty sound no longer exists
        container.replace(StructuredDataKey.CONSUMABLE26_3, StructuredDataKey.CONSUMABLE26_4, consumable -> new Consumable1_21_2(
            consumable.consumeSeconds(), consumable.animationType(), soundOrEmpty(consumable.sound()), consumable.hasConsumeParticles(), consumable.consumeEffects()
        ));
        container.replace(StructuredDataKey.EQUIPPABLE1_21_6, StructuredDataKey.EQUIPPABLE26_4, equippable -> new Equippable(
            equippable.equipmentSlot(), soundOrEmpty(equippable.soundEvent()), equippable.model(), equippable.cameraOverlay(), equippable.allowedEntities(),
            equippable.dispensable(), equippable.swappable(), equippable.damageOnHurt(), equippable.equipOnInteract(), equippable.canBeSheared(),
            soundOrEmpty(equippable.shearingSound())
        ));
        super.handleRewritablesToClient(connection, container, itemHasher);
    }

    @Override
    protected void handleItemDataComponentsToClient(final UserConnection connection, final Item item, final StructuredDataContainer container) {
        container.replaceKey(StructuredDataKey.TOOLTIP_DISPLAY, StructuredDataKey.TOOLTIP_DISPLAY26_4);
        super.handleItemDataComponentsToClient(connection, item, container);
    }

    @Override
    protected void handleItemDataComponentsToServer(final UserConnection connection, final Item item, final StructuredDataContainer container) {
        container.remove(StructuredDataKey.DISPENSE_BEHAVIOR);
        container.replaceKey(StructuredDataKey.TOOLTIP_DISPLAY26_4, StructuredDataKey.TOOLTIP_DISPLAY);
        container.replace(StructuredDataKey.CONSUMABLE26_4, StructuredDataKey.CONSUMABLE26_3, consumable -> new Consumable1_21_2(
            consumable.consumeSeconds(), consumable.animationType(), soundOrDefault(consumable.sound()), consumable.hasConsumeParticles(), consumable.consumeEffects()
        ));
        container.replace(StructuredDataKey.EQUIPPABLE26_4, StructuredDataKey.EQUIPPABLE1_21_6, equippable -> new Equippable(
            equippable.equipmentSlot(), soundOrDefault(equippable.soundEvent()), equippable.model(), equippable.cameraOverlay(), equippable.allowedEntities(),
            equippable.dispensable(), equippable.swappable(), equippable.damageOnHurt(), equippable.equipOnInteract(), equippable.canBeSheared(),
            soundOrDefault(equippable.shearingSound())
        ));
        super.handleItemDataComponentsToServer(connection, item, container);
    }

    private @Nullable Holder<SoundEvent> soundOrEmpty(@Nullable final Holder<SoundEvent> sound) {
        if (sound == null) {
            return null;
        }
        if (sound.isDirect()) {
            return Key.equals(sound.value().identifier(), EMPTY_SOUND) ? null : sound;
        }
        return sound.id() == emptySoundId() ? null : sound;
    }

    private Holder<SoundEvent> soundOrDefault(@Nullable final Holder<SoundEvent> sound) {
        return sound != null ? sound : Holder.of(emptySoundId());
    }

    private int emptySoundId() {
        final FullMappings soundMappings = protocol.getMappingData().getFullSoundMappings();
        return soundMappings.id(EMPTY_SOUND);
    }
}
