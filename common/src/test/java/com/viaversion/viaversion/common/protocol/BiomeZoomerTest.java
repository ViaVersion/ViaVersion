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

import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl;
import com.viaversion.viaversion.protocols.v26_3to26_4.data.BiomeZoomer;
import java.util.Random;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class BiomeZoomerTest {

    private static final int SECTIONS = 4;
    private static final int MIN_SECTION_Y = -2;

    @Test
    void testSingleBiome() {
        final DataPalette[] noiseBiomes = new DataPalette[SECTIONS];
        for (int i = 0; i < SECTIONS; i++) {
            final DataPaletteImpl palette = new DataPaletteImpl(64, 1);
            palette.addId(7);
            noiseBiomes[i] = palette;
        }

        for (final DataPalette palette : BiomeZoomer.zoom(noiseBiomes, 3, -5, MIN_SECTION_Y, 1234L)) {
            Assertions.assertEquals(1, palette.size());
            Assertions.assertEquals(7, palette.idAt(0));
        }
    }

    @Test
    void testMatchesVanillaZoom() {
        final Random random = new Random(42);
        for (int run = 0; run < 4; run++) {
            final long seed = random.nextLong();
            final int chunkX = random.nextInt(2000) - 1000;
            final int chunkZ = random.nextInt(2000) - 1000;
            final DataPalette[] noiseBiomes = new DataPalette[SECTIONS];
            for (int i = 0; i < SECTIONS; i++) {
                final DataPaletteImpl palette = new DataPaletteImpl(64);
                for (int j = 0; j < 64; j++) {
                    palette.setIdAt(j, random.nextInt(5));
                }
                noiseBiomes[i] = palette;
            }

            final DataPalette[] biomes = BiomeZoomer.zoom(noiseBiomes, chunkX, chunkZ, MIN_SECTION_Y, seed);
            for (int section = 0; section < SECTIONS; section++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            final int blockY = ((MIN_SECTION_Y + section) << 4) + y;
                            final int expected = vanillaBiome(noiseBiomes, seed, chunkX, chunkZ, (chunkX << 4) + x, blockY, (chunkZ << 4) + z);
                            final int actual = biomes[section].idAt(biomes[section].index(x, y, z));
                            Assertions.assertEquals(expected, actual, "Biome mismatch in section " + section + " at " + x + " " + y + " " + z);
                        }
                    }
                }
            }
        }
    }

    // Reimplementation of the vanilla 26.3 BiomeManager#getBiome, with quarts outside the chunk clamped to it
    private static int vanillaBiome(final DataPalette[] noiseBiomes, final long seed, final int chunkX, final int chunkZ, final int x, final int y, final int z) {
        final int absX = x - 2;
        final int absY = y - 2;
        final int absZ = z - 2;
        final int parentX = absX >> 2;
        final int parentY = absY >> 2;
        final int parentZ = absZ >> 2;
        final double fractX = (absX & 3) / 4.0;
        final double fractY = (absY & 3) / 4.0;
        final double fractZ = (absZ & 3) / 4.0;
        int minI = 0;
        double minFiddledDistance = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 8; i++) {
            final boolean xEven = (i & 4) == 0;
            final boolean yEven = (i & 2) == 0;
            final boolean zEven = (i & 1) == 0;
            final double next = fiddledDistance(seed, xEven ? parentX : parentX + 1, yEven ? parentY : parentY + 1, zEven ? parentZ : parentZ + 1,
                xEven ? fractX : fractX - 1.0, yEven ? fractY : fractY - 1.0, zEven ? fractZ : fractZ - 1.0);
            if (minFiddledDistance > next) {
                minI = i;
                minFiddledDistance = next;
            }
        }

        final int quartX = (minI & 4) == 0 ? parentX : parentX + 1;
        final int quartY = (minI & 2) == 0 ? parentY : parentY + 1;
        final int quartZ = (minI & 1) == 0 ? parentZ : parentZ + 1;
        final int localQuartX = clamp(quartX - (chunkX << 2), 0, 3);
        final int localQuartZ = clamp(quartZ - (chunkZ << 2), 0, 3);
        final int localQuartY = clamp(quartY - (MIN_SECTION_Y << 2), 0, SECTIONS * 4 - 1);
        final DataPalette palette = noiseBiomes[localQuartY >> 2];
        return palette.idAt(palette.index(localQuartX, localQuartY & 3, localQuartZ));
    }

    private static double fiddledDistance(final long seed, final int x, final int y, final int z, final double distanceX, final double distanceY, final double distanceZ) {
        long rval = seed;
        rval = next(rval, x);
        rval = next(rval, y);
        rval = next(rval, z);
        rval = next(rval, x);
        rval = next(rval, y);
        rval = next(rval, z);
        final double fiddleX = fiddle(rval);
        rval = next(rval, seed);
        final double fiddleY = fiddle(rval);
        rval = next(rval, seed);
        final double fiddleZ = fiddle(rval);
        return square(distanceZ + fiddleZ) + square(distanceY + fiddleY) + square(distanceX + fiddleX);
    }

    private static long next(long rval, final long c) {
        rval *= rval * 6364136223846793005L + 1442695040888963407L;
        return rval + c;
    }

    private static double fiddle(final long rval) {
        return ((double) Math.floorMod(rval >> 24, 1024) / 1024.0 - 0.5) * 0.9;
    }

    private static double square(final double value) {
        return value * value;
    }

    private static int clamp(final int value, final int min, final int max) {
        return Math.max(min, Math.min(value, max));
    }
}
