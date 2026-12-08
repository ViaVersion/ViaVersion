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
package com.viaversion.viaversion.common.hash;

import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.HolderSet;
import com.viaversion.viaversion.api.minecraft.codec.CodecContext;
import com.viaversion.viaversion.api.minecraft.item.data.EnumTypes;
import com.viaversion.viaversion.api.minecraft.item.data.Equippable;
import com.viaversion.viaversion.api.minecraft.item.data.TooltipDisplay;
import com.viaversion.viaversion.api.minecraft.item.data.consumable.Consumable1_21_2;
import com.viaversion.viaversion.api.minecraft.item.data.consumable.ConsumeEffect;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.codec.CodecRegistryContext;
import com.viaversion.viaversion.codec.hash.HashFunction;
import com.viaversion.viaversion.codec.hash.HashOps;
import com.viaversion.viaversion.common.PlatformTestBase;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSortedSet;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Expected hashes are taken from a vanilla 26.4 server
class ItemHash26_4Test extends PlatformTestBase {

    private static final int GENERIC_EAT_SOUND = 500;
    private static final int ARMOR_EQUIP_GENERIC_SOUND = 50;
    private static final int ALLAY_ENTITY = 2;
    private static final int DYED_COLOR_COMPONENT = 48;
    private static final int EAT_ANIMATION = 1;
    private static HashOps hasher;

    @BeforeAll
    static void loadContext() {
        final UserConnectionImpl dummyConnection = new UserConnectionImpl(null);
        final Protocol<?, ?, ?, ?> protocol = Via.getManager().getProtocolManager().getProtocol(Protocol26_3To26_4.class);
        protocol.init(dummyConnection);
        final CodecRegistryContext context = new CodecRegistryContext(null, CodecContext.RegistryAccess.of(protocol, dummyConnection), true);
        hasher = new HashOps(context, HashFunction.crc32c());
    }

    @BeforeEach
    void resetHasher() {
        hasher.reset();
    }

    @Test
    void testDefaultTooltipDisplay() {
        hasher.write(TooltipDisplay.TYPE26_4, new TooltipDisplay(true, false, new IntLinkedOpenHashSet()));
        Assertions.assertEquals(-982207288, hasher.hash(), "tooltip_display hash mismatch");
    }

    @Test
    void testTooltipDisplay() {
        final IntSortedSet hiddenComponents = new IntLinkedOpenHashSet();
        hiddenComponents.add(DYED_COLOR_COMPONENT);
        hasher.write(TooltipDisplay.TYPE26_4, new TooltipDisplay(false, true, hiddenComponents));
        Assertions.assertEquals(-1854414759, hasher.hash(), "tooltip_display hash mismatch");
    }

    @Test
    void testConsumableWithSound() {
        hasher.write(Consumable1_21_2.TYPE26_4, new Consumable1_21_2(1.6F, EAT_ANIMATION, Holder.of(GENERIC_EAT_SOUND), true, new ConsumeEffect<?>[0]));
        Assertions.assertEquals(-1537764575, hasher.hash(), "consumable hash mismatch");
    }

    @Test
    void testConsumableWithoutSound() {
        hasher.write(Consumable1_21_2.TYPE26_4, new Consumable1_21_2(1.6F, EAT_ANIMATION, null, true, new ConsumeEffect<?>[0]));
        Assertions.assertEquals(-982207288, hasher.hash(), "consumable hash mismatch");
    }

    @Test
    void testEquippable() {
        final int head = EnumTypes.EQUIPMENT_SLOT.idFromName("head");
        hasher.write(Equippable.TYPE26_4, new Equippable(head, Holder.of(ARMOR_EQUIP_GENERIC_SOUND), null, null, HolderSet.of(new int[]{ALLAY_ENTITY}),
            true, true, true, false, false, null));
        Assertions.assertEquals(542329502, hasher.hash(), "equippable hash mismatch");
    }
}
