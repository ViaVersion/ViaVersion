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
package com.viaversion.viaversion.protocols.v26_3to26_4.data;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;

public final class MaxDamage26_4 {

    private static final Int2IntMap MAPPING = new Int2IntOpenHashMap();

    static {
        MAPPING.put(994, 25);
        MAPPING.put(995, 100);
        MAPPING.put(997, 432);
        MAPPING.put(1024, 275);
        fill(1027, 1028, 64);
        MAPPING.put(1031, 384);
        fill(1048, 1052, 59);
        fill(1053, 1057, 190);
        fill(1058, 1062, 131);
        fill(1063, 1067, 32);
        fill(1068, 1072, 250);
        fill(1073, 1077, 1561);
        fill(1078, 1082, 2031);
        MAPPING.put(1091, 55);
        MAPPING.put(1092, 80);
        MAPPING.put(1093, 75);
        MAPPING.put(1094, 65);
        MAPPING.put(1095, 121);
        MAPPING.put(1096, 176);
        MAPPING.put(1097, 165);
        MAPPING.put(1098, 143);
        MAPPING.put(1099, 165);
        MAPPING.put(1100, 240);
        MAPPING.put(1101, 225);
        MAPPING.put(1102, 195);
        MAPPING.put(1103, 165);
        MAPPING.put(1104, 240);
        MAPPING.put(1105, 225);
        MAPPING.put(1106, 195);
        MAPPING.put(1107, 363);
        MAPPING.put(1108, 528);
        MAPPING.put(1109, 495);
        MAPPING.put(1110, 429);
        MAPPING.put(1111, 77);
        MAPPING.put(1112, 112);
        MAPPING.put(1113, 105);
        MAPPING.put(1114, 91);
        MAPPING.put(1115, 407);
        MAPPING.put(1116, 592);
        MAPPING.put(1117, 555);
        MAPPING.put(1118, 481);
        MAPPING.put(1210, 64);
        MAPPING.put(1279, 238);
        MAPPING.put(1399, 500);
        MAPPING.put(1471, 336);
        MAPPING.put(1472, 59);
        MAPPING.put(1473, 131);
        MAPPING.put(1474, 190);
        MAPPING.put(1475, 250);
        MAPPING.put(1476, 32);
        MAPPING.put(1477, 1561);
        MAPPING.put(1478, 2031);
        MAPPING.put(1509, 250);
        MAPPING.put(1517, 465);
        MAPPING.put(1606, 64);
    }

    public static int maxDamage(final int id) {
        return MAPPING.get(id);
    }

    private static void fill(final int start, final int end, final int value) {
        for (int i = start; i <= end; i++) {
            MAPPING.put(i, value);
        }
    }
}
