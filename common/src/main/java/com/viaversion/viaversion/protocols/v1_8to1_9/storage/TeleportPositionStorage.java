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
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.viaversion.viaversion.protocols.v1_8to1_9.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.minecraft.Vector3d;
import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import org.checkerframework.checker.nullness.qual.Nullable;

/** Teleport positions awaiting acknowledgement, keyed by teleport ID. */
public final class TeleportPositionStorage implements StorableObject {
    private static final int MAX_PENDING_POSITIONS = 64;
    private static final long CANCEL_NEXT_POSITION_TIMEOUT = 250L;

    private final Int2ObjectLinkedOpenHashMap<Vector3d> pendingPositions = new Int2ObjectLinkedOpenHashMap<>();
    private int nextTeleportId = 1;
    private long cancelNextPositionUntil;

    public int addPendingPosition(final Vector3d position) {
        final int id = this.nextTeleportId++;
        this.pendingPositions.put(id, position);
        // Bound the map in case acknowledgements stop arriving.
        if (this.pendingPositions.size() > MAX_PENDING_POSITIONS) {
            this.pendingPositions.removeFirst();
        }
        return id;
    }

    public @Nullable Vector3d removePendingPosition(final int id) {
        return this.pendingPositions.remove(id);
    }

    public void setCancelNextPosition() {
        this.cancelNextPositionUntil = System.currentTimeMillis() + CANCEL_NEXT_POSITION_TIMEOUT;
    }

    // Only cancel a position packet that follows the acknowledgement closely.
    public boolean takeCancelNextPosition() {
        final boolean cancel = System.currentTimeMillis() < this.cancelNextPositionUntil;
        this.cancelNextPositionUntil = 0;
        return cancel;
    }
}
