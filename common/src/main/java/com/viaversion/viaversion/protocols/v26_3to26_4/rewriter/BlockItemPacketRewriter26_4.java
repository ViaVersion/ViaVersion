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
import com.viaversion.nbt.tag.IntTag;
import com.viaversion.nbt.tag.NumberTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.SoundEvent;
import com.viaversion.viaversion.api.minecraft.data.StructuredData;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.item.HashedItem;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.data.Equippable;
import com.viaversion.viaversion.api.minecraft.item.data.TooltipDisplay;
import com.viaversion.viaversion.api.minecraft.item.data.consumable.Consumable1_21_2;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.codec.hash.HashFunction;
import com.viaversion.viaversion.codec.hash.HashOps;
import com.viaversion.viaversion.data.item.OriginalHashedItem;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.data.MaxDamage26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.rewriter.StructuredItemRewriter;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.util.TagUtil;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.IntSortedSets;
import java.util.concurrent.ThreadLocalRandom;
import org.checkerframework.checker.nullness.qual.Nullable;

public final class BlockItemPacketRewriter26_4 extends StructuredItemRewriter<ClientboundPacket26_3, ServerboundPacket26_3, Protocol26_3To26_4> {

    private static final Holder<SoundEvent> EMPTY_SOUND = Holder.of(new SoundEvent("minecraft:intentionally_empty", null));
    private static final TooltipDisplay UNSPLIT_TOOLTIP_DISPLAY = new TooltipDisplay(false, false, IntSortedSets.EMPTY_SET);
    private static final int UNSPLIT_TOOLTIP_DISPLAY_HASH = hashUnsplitTooltipDisplay();
    private static final int DISPENSER_LAUNCH_EVENT = 1002;
    private static final int FIREWORK_SHOOT_EVENT = 1004;
    private static final int WIND_CHARGE_SHOOT_EVENT = 1051;
    private static final int BLOCKS_SOUND_SOURCE = 4;
    private static final int NEUTRAL_SOUND_SOURCE = 6;

    public BlockItemPacketRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);
    }

    @Override
    public void registerPackets() {
        protocol.appendClientbound(ClientboundPackets26_3.LEVEL_EVENT, wrapper -> {
            wrapper.resetReader();

            final int id = wrapper.read(Types.INT);
            final String sound;
            final int source;
            final float volume;
            final float pitch;
            if (id == DISPENSER_LAUNCH_EVENT) {
                sound = "block.dispenser.launch";
                source = BLOCKS_SOUND_SOURCE;
                volume = 1F;
                pitch = 1.2F;
            } else if (id == FIREWORK_SHOOT_EVENT) {
                sound = "entity.firework_rocket.shoot";
                source = NEUTRAL_SOUND_SOURCE;
                volume = 1F;
                pitch = 1.2F;
            } else if (id == WIND_CHARGE_SHOOT_EVENT) {
                sound = "entity.wind_charge.throw";
                source = BLOCKS_SOUND_SOURCE;
                volume = 0.5F;
                pitch = 0.4F / (ThreadLocalRandom.current().nextFloat() * 0.4F + 0.8F);
            } else {
                wrapper.write(Types.INT, id);
                return;
            }

            final BlockPosition position = wrapper.read(Types.BLOCK_POSITION1_14);
            wrapper.read(Types.INT); // Data
            wrapper.read(Types.BOOLEAN); // Global

            // Map removed level events to their normal sounds
            wrapper.setPacketType(ClientboundPackets26_4.SOUND);
            wrapper.write(Types.SOUND_EVENT, Holder.of(protocol.getMappingData().getFullSoundMappings().mappedId(sound)));
            wrapper.write(Types.VAR_INT, source);
            wrapper.write(Types.INT, position.x() * 8 + 4);
            wrapper.write(Types.INT, position.y() * 8 + 4);
            wrapper.write(Types.INT, position.z() * 8 + 4);
            wrapper.write(Types.FLOAT, volume);
            wrapper.write(Types.FLOAT, pitch);
            wrapper.write(Types.LONG, ThreadLocalRandom.current().nextLong()); // Seed
        });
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

        for (final StructuredData<?> data : container.data().values()) {
            if (data.isEmpty()) {
                continue;
            }
            if (data.value() instanceof final Item nestedItem) {
                handleInvalidDamage(nestedItem);
            } else if (data.value() instanceof final Item[] nestedItems) {
                for (final Item nestedItem : nestedItems) {
                    handleInvalidDamage(nestedItem);
                }
            }
        }

        super.handleItemDataComponentsToClient(connection, item, container);
    }

    private void handleInvalidDamage(final Item item) {
        if (Item.isEmpty(item)) {
            return;
        }

        final StructuredDataContainer container = item.dataContainer();
        final Integer damage = container.get(StructuredDataKey.DAMAGE);
        if (damage == null || container.hasValue(StructuredDataKey.UNBREAKABLE1_21_5)) {
            return;
        }

        final Integer customMaxDamage = container.get(StructuredDataKey.MAX_DAMAGE);
        final int maxDamage = customMaxDamage != null ? customMaxDamage : MaxDamage26_4.maxDamage(item.identifier());
        if (maxDamage > 0 && damage >= maxDamage) {
            saveTag(createCustomTag(item), new IntTag(damage), "damage");
            // 26.4 doesn't like item templates with 0 durability
            container.set(StructuredDataKey.DAMAGE, maxDamage - 1);
        }
    }

    @Override
    protected void handleItemDataComponentsToServer(final UserConnection connection, final Item item, final StructuredDataContainer container) {
        if (UNSPLIT_TOOLTIP_DISPLAY.equals(container.get(StructuredDataKey.TOOLTIP_DISPLAY26_4))) {
            container.remove(StructuredDataKey.TOOLTIP_DISPLAY26_4);
        }
        downgradeData(container);
        super.handleItemDataComponentsToServer(connection, item, container);
    }

    @Override
    public HashedItem handleHashedItem(final UserConnection connection, final HashedItem item) {
        if (item instanceof OriginalHashedItem) {
            return super.handleHashedItem(connection, item);
        }

        // Remove the tooltip display we add to every item
        final int tooltipDisplayId = protocol.getMappingData().getDataComponentSerializerMappings().mappedId("tooltip_display");
        final Int2IntMap dataHashes = item.dataHashesById();
        if (dataHashes.containsKey(tooltipDisplayId) && dataHashes.get(tooltipDisplayId) == UNSPLIT_TOOLTIP_DISPLAY_HASH) {
            dataHashes.remove(tooltipDisplayId);
        }
        return super.handleHashedItem(connection, item);
    }

    private static int hashUnsplitTooltipDisplay() {
        final HashOps hasher = new HashOps(null, HashFunction.crc32c());
        TooltipDisplay.TYPE26_4.write(hasher, UNSPLIT_TOOLTIP_DISPLAY);
        return hasher.hash();
    }

    /**
     * Items in text hovers and dialogs don't go through the item rewriter, so the lines of their custom name or lore
     * would still be split at 170 pixels on 26.4 clients. Nothing comes back to the server from there.
     *
     * @param componentsTag item data components
     */
    public static void keepLongTooltipLines(final CompoundTag componentsTag) {
        if (!TagUtil.containsNamespaced(componentsTag, "lore") && !TagUtil.containsNamespaced(componentsTag, "custom_name")
            && !TagUtil.containsNamespaced(componentsTag, "item_name")) {
            return;
        }

        CompoundTag display = TagUtil.getNamespacedCompoundTag(componentsTag, "tooltip_display");
        if (display == null) {
            display = new CompoundTag();
            componentsTag.put("minecraft:tooltip_display", display);
        }
        display.putBoolean("split_lines", false);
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
        if (removeBackupTag(customData, "damage") instanceof final NumberTag damage) {
            container.set(StructuredDataKey.DAMAGE, damage.asInt());
        }
    }
}
