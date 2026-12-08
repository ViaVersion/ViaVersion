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
package com.viaversion.viaversion.protocols.v26_3to26_4.storage;

import com.viaversion.viaversion.connection.ProtocolStorablesBase;

public final class ProtocolStorables26_4 extends ProtocolStorablesBase {

    private int compressionThreshold = -1;
    private boolean compressionDelayed;
    private long biomeZoomSeed;

    public int compressionThreshold() {
        return compressionThreshold;
    }

    public void setCompressionThreshold(final int compressionThreshold) {
        this.compressionThreshold = compressionThreshold;
    }

    public boolean compressionDelayed() {
        return compressionDelayed;
    }

    public void setCompressionDelayed(final boolean compressionDelayed) {
        this.compressionDelayed = compressionDelayed;
    }

    /**
     * Returns the hashed world seed of the current dimension, used by older clients to smooth biome borders.
     *
     * @return hashed world seed
     */
    public long biomeZoomSeed() {
        return biomeZoomSeed;
    }

    public void setBiomeZoomSeed(final long biomeZoomSeed) {
        this.biomeZoomSeed = biomeZoomSeed;
    }
}
