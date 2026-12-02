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
package com.viaversion.viaversion.common.protocol;

import com.google.common.collect.Range;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersionRange;
import com.viaversion.viaversion.protocol.SpecialProtocolVersion;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class ProtocolVersionTest {

    @Test
    void testVersionWildcard() {
        Assertions.assertEquals(ProtocolVersion.v1_8, ProtocolVersion.getClosest("1.8.3"));
        Assertions.assertEquals(ProtocolVersion.v1_8, ProtocolVersion.getClosest("1.8"));
        Assertions.assertEquals(ProtocolVersion.v1_8, ProtocolVersion.getClosest("1.8.x"));
    }

    @Test
    void testVersionRange() {
        Assertions.assertEquals(ProtocolVersion.v1_20, ProtocolVersion.getClosest("1.20"));
        Assertions.assertEquals(ProtocolVersion.v1_20, ProtocolVersion.getClosest("1.20.0"));
        Assertions.assertEquals(ProtocolVersion.v1_20, ProtocolVersion.getClosest("1.20.1"));
        Assertions.assertEquals(ProtocolVersion.v1_7_2, ProtocolVersion.getClosest("1.7.2"));
        Assertions.assertEquals(ProtocolVersion.v1_7_2, ProtocolVersion.getClosest("1.7.5"));
    }

    @Test
    void testSpecialVersionComparesAsItsDelegate() {
        final ProtocolVersion special = new SpecialProtocolVersion(-1000, "Special", ProtocolVersion.v1_20);
        Assertions.assertEquals(0, special.compareTo(special));
        Assertions.assertEquals(0, special.compareTo(ProtocolVersion.v1_20));
        Assertions.assertTrue(special.newerThan(ProtocolVersion.v1_19_4));
        Assertions.assertTrue(special.olderThan(ProtocolVersion.v1_20_2));
        Assertions.assertTrue(ProtocolVersion.v1_20_2.newerThan(special));
        Assertions.assertTrue(ProtocolVersion.v1_19_4.olderThan(special));
    }

    @Test
    void testGet() {
        Assertions.assertEquals(ProtocolVersion.v1_16_3, ProtocolVersion.getProtocol(753));
    }

    @Test
    void testProtocolVersionRange() {
        Assertions.assertTrue(ProtocolVersionRange.of(Range.atLeast(ProtocolVersion.v1_8)).contains(ProtocolVersion.v1_10));
        Assertions.assertFalse(ProtocolVersionRange.of(Range.atLeast(ProtocolVersion.v1_8)).contains(ProtocolVersion.v1_7_2));
        Assertions.assertTrue(ProtocolVersionRange.of(ProtocolVersion.v1_8, ProtocolVersion.v1_10).contains(ProtocolVersion.v1_9));

        final ProtocolVersionRange complexRange = ProtocolVersionRange.of(Range.atLeast(ProtocolVersion.v1_11)).add(Range.singleton(ProtocolVersion.v1_8)).add(Range.lessThan(ProtocolVersion.v1_7_2));
        Assertions.assertEquals(complexRange.toString(), ProtocolVersionRange.fromString(complexRange.toString()).toString());
        Assertions.assertEquals(complexRange, ProtocolVersionRange.fromString(complexRange.toString()));

        final ProtocolVersionRange openRange = ProtocolVersionRange.of(Range.open(ProtocolVersion.v1_8, ProtocolVersion.v1_10));
        Assertions.assertEquals(openRange, ProtocolVersionRange.fromString(openRange.toString()));
        Assertions.assertFalse(ProtocolVersionRange.fromString(openRange.toString()).contains(ProtocolVersion.v1_8));

        final ProtocolVersionRange closedRange = ProtocolVersionRange.of(ProtocolVersion.v1_8, ProtocolVersion.v1_10);
        Assertions.assertEquals(closedRange, ProtocolVersionRange.fromString(closedRange.toString()));
        Assertions.assertTrue(ProtocolVersionRange.fromString(closedRange.toString()).contains(ProtocolVersion.v1_8));

        final ProtocolVersionRange halfOpenRange = ProtocolVersionRange.of(Range.closedOpen(ProtocolVersion.v1_8, ProtocolVersion.v1_10))
            .add(Range.greaterThan(ProtocolVersion.v1_12));
        Assertions.assertEquals(halfOpenRange, ProtocolVersionRange.fromString(halfOpenRange.toString()));
    }
}
