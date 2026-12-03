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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.SoundEvent;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.data.Equippable;
import com.viaversion.viaversion.api.minecraft.item.data.TooltipDisplay;
import com.viaversion.viaversion.api.minecraft.item.data.consumable.Consumable1_21_2;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.rewriter.StructuredItemRewriter;
import com.viaversion.viaversion.util.Key;
import it.unimi.dsi.fastutil.ints.IntSortedSets;
import org.checkerframework.checker.nullness.qual.Nullable;

public final class BlockItemPacketRewriter26_4 extends StructuredItemRewriter<ClientboundPacket26_3, ServerboundPacket26_3, Protocol26_3To26_4> {

    private static final Holder<SoundEvent> EMPTY_SOUND = Holder.of(new SoundEvent("minecraft:intentionally_empty", null));
    private static final TooltipDisplay UNSPLIT_TOOLTIP_DISPLAY = new TooltipDisplay(false, false, IntSortedSets.EMPTY_SET);

    public BlockItemPacketRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);
    }

    @Override
    public void registerPackets() {
    }

    @Override
    protected void backupInconvertibleData(final UserConnection connection, final Item item, final StructuredDataContainer container, final CompoundTag backupTag) {
        super.backupInconvertibleData(connection, item, container, backupTag);
        // back up any data if needed here, called before the method below
    }

    @Override
    protected void handleItemDataComponentsToClient(final UserConnection connection, final Item item, final StructuredDataContainer container) {
        upgradeData(container);

        // Don't wrap lines
        final TooltipDisplay tooltipDisplay = container.get(StructuredDataKey.TOOLTIP_DISPLAY26_4);
        if (!container.has(StructuredDataKey.TOOLTIP_DISPLAY26_4)) {
            container.set(StructuredDataKey.TOOLTIP_DISPLAY26_4, UNSPLIT_TOOLTIP_DISPLAY);
        } else if (tooltipDisplay != null) {
            container.set(StructuredDataKey.TOOLTIP_DISPLAY26_4, new TooltipDisplay(false, tooltipDisplay.hideTooltip(), tooltipDisplay.hiddenComponents()));
        }

        super.handleItemDataComponentsToClient(connection, item, container);
    }

    @Override
    protected void handleItemDataComponentsToServer(final UserConnection connection, final Item item, final StructuredDataContainer container) {
        if (UNSPLIT_TOOLTIP_DISPLAY.equals(container.get(StructuredDataKey.TOOLTIP_DISPLAY26_4))) {
            container.remove(StructuredDataKey.TOOLTIP_DISPLAY26_4);
        }
        downgradeData(container);
        super.handleItemDataComponentsToServer(connection, item, container);
    }

    public static void upgradeData(final StructuredDataContainer container) {
        container.replace(StructuredDataKey.CONSUMABLE26_3, StructuredDataKey.CONSUMABLE26_4, consumable -> {
            if (!isEmptySound(consumable.sound())) {
                return consumable;
            }
            return new Consumable1_21_2(consumable.consumeSeconds(), consumable.animationType(), null, consumable.hasConsumeParticles(), consumable.consumeEffects());
        });
        container.replace(StructuredDataKey.EQUIPPABLE1_21_6, StructuredDataKey.EQUIPPABLE26_4, equippable -> {
            final boolean emptyEquipSound = isEmptySound(equippable.soundEvent());
            final boolean emptyShearingSound = isEmptySound(equippable.shearingSound());
            if (!emptyEquipSound && !emptyShearingSound) {
                return equippable;
            }
            return new Equippable(equippable.equipmentSlot(), emptyEquipSound ? null : equippable.soundEvent(), equippable.model(),
                equippable.cameraOverlay(), equippable.allowedEntities(), equippable.dispensable(), equippable.swappable(), equippable.damageOnHurt(),
                equippable.equipOnInteract(), equippable.canBeSheared(), emptyShearingSound ? null : equippable.shearingSound());
        });
        container.replaceKey(StructuredDataKey.TOOLTIP_DISPLAY1_21_5, StructuredDataKey.TOOLTIP_DISPLAY26_4);
    }

    private static boolean isEmptySound(@Nullable final Holder<SoundEvent> sound) {
        return sound != null && sound.isDirect() && Key.equals(sound.value().identifier(), "intentionally_empty");
    }

    public static void downgradeData(final StructuredDataContainer container) {
        container.remove(StructuredDataKey.DISPENSE_BEHAVIOR);
        container.replaceKey(StructuredDataKey.TOOLTIP_DISPLAY26_4, StructuredDataKey.TOOLTIP_DISPLAY1_21_5);
        container.replace(StructuredDataKey.CONSUMABLE26_4, StructuredDataKey.CONSUMABLE26_3, consumable -> {
            if (consumable.sound() != null) {
                return consumable;
            }
            return new Consumable1_21_2(consumable.consumeSeconds(), consumable.animationType(), EMPTY_SOUND, consumable.hasConsumeParticles(), consumable.consumeEffects());
        });
        container.replace(StructuredDataKey.EQUIPPABLE26_4, StructuredDataKey.EQUIPPABLE1_21_6, equippable -> {
            if (equippable.soundEvent() != null && equippable.shearingSound() != null) {
                return equippable;
            }
            return new Equippable(equippable.equipmentSlot(), equippable.soundEvent() != null ? equippable.soundEvent() : EMPTY_SOUND, equippable.model(),
                equippable.cameraOverlay(), equippable.allowedEntities(), equippable.dispensable(), equippable.swappable(), equippable.damageOnHurt(),
                equippable.equipOnInteract(), equippable.canBeSheared(), equippable.shearingSound() != null ? equippable.shearingSound() : EMPTY_SOUND);
        });
    }

    @Override
    protected void restoreBackupData(final Item item, final StructuredDataContainer container, final CompoundTag customData) {
        super.restoreBackupData(item, container, customData);
        // restore any data if needed here
    }
}
