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

import com.viaversion.viaversion.api.minecraft.chunks.Chunk;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.types.chunk.ChunkType26_1;
import com.viaversion.viaversion.api.type.types.chunk.ChunkType26_4;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.rewriter.block.BlockRewriter1_21_5;

public final class BlockPacketRewriter26_4 extends BlockRewriter1_21_5<ClientboundPacket26_3> {

    public BlockPacketRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol, ChunkType26_1::new, ChunkType26_4::new);
    }

    @Override
    public Chunk handleChunk1_18(final PacketWrapper wrapper) {
        final Chunk chunk = super.handleChunk1_18(wrapper);
        for (final ChunkSection section : chunk.getSections()) {
            final DataPalette biomes = section.palette(PaletteType.BIOMES);
            if (biomes != null) {
                section.addPalette(PaletteType.BIOMES, upscaleBiomePalette(biomes));
            }
        }
        return chunk;
    }

    /**
     * Upscales a 4x4x4 biome palette (64 entries, 26.3 and older) into a 16x16x16 biome palette (4096 entries, 26.4+).
     *
     * @param biomePalette 4x4x4 biome palette
     * @return upscaled 16x16x16 biome palette
     */
    public static DataPalette upscaleBiomePalette(final DataPalette biomePalette) {
        final int size = biomePalette.size();
        if (size <= 1) {
            final DataPaletteImpl upscaled = new DataPaletteImpl(ChunkSection.SIZE, 1);
            if (size == 1) {
                upscaled.addId(biomePalette.idByIndex(0));
            }
            return upscaled;
        }

        final DataPaletteImpl upscaled = new DataPaletteImpl(ChunkSection.SIZE, size);
        for (int i = 0; i < size; i++) {
            upscaled.addId(biomePalette.idByIndex(i));
        }

        for (int qy = 0; qy < 4; qy++) {
            final int baseY = qy << 2;
            for (int qz = 0; qz < 4; qz++) {
                final int baseZ = qz << 2;
                for (int qx = 0; qx < 4; qx++) {
                    final int paletteIndex = biomePalette.paletteIndexAt((qy << 2 | qz) << 2 | qx);
                    final int baseX = qx << 2;
                    for (int dy = 0; dy < 4; dy++) {
                        final int yOffset = (baseY + dy) << 8;
                        for (int dz = 0; dz < 4; dz++) {
                            final int yzOffset = yOffset | ((baseZ + dz) << 4);
                            for (int dx = 0; dx < 4; dx++) {
                                upscaled.setPaletteIndexAt(yzOffset | (baseX + dx), paletteIndex);
                            }
                        }
                    }
                }
            }
        }
        return upscaled;
    }
}
