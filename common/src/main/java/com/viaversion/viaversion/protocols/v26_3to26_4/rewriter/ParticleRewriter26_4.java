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
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.rewriter.ParticleRewriter;

public final class ParticleRewriter26_4 extends ParticleRewriter<ClientboundPacket26_3> {

    // Values used by vanilla where these particles previously had no options
    private static final float CURRENT_DOWN_RADIUS = 0.5F;
    private static final float BUBBLE_COLUMN_UP_POP_CHANCE = 0.5F;
    private int currentDownId = -1;
    private int bubbleColumnUpId = -1;

    public ParticleRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);
    }

    @Override
    public void rewriteParticle(final UserConnection connection, final Particle particle) {
        super.rewriteParticle(connection, particle);

        final int id = particle.id();
        if (id == currentDownId) {
            particle.add(Types.FLOAT, CURRENT_DOWN_RADIUS);
        } else if (id == bubbleColumnUpId) {
            particle.add(Types.FLOAT, BUBBLE_COLUMN_UP_POP_CHANCE);
        }
    }

    public void onMappingDataLoaded() {
        currentDownId = protocol.getMappingData().getParticleMappings().mappedId("current_down");
        bubbleColumnUpId = protocol.getMappingData().getParticleMappings().mappedId("bubble_column_up");
    }
}
