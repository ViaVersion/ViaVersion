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
package com.viaversion.viaversion.protocols.v1_8to1_9.storage;

import com.viaversion.viaversion.api.connection.StorableObject;

public class MovementTracker implements StorableObject {
    private static final long IDLE_PACKET_DELAY = 50L; // Update every 50ms (20tps)
    private static final long IDLE_PACKET_LIMIT = 20; // Max 20 ticks behind
    private static final int DEATH_MOVEMENT_PACKETS = 20; // Length of the death animation in ticks
    private long nextIdlePacket;
    private boolean ground;
    private boolean movementReceivedThisTick;
    private int deathMovementPackets = -1; // -1 while alive

    public void markMovementReceived() {
        this.movementReceivedThisTick = true;
    }

    public boolean endClientTick() {
        final boolean receivedMovement = this.movementReceivedThisTick;
        this.movementReceivedThisTick = false;
        return receivedMovement;
    }

    public void incrementIdlePacket() {
        // Notify of next update
        // Allow a maximum lag spike of 1 second (20 ticks/updates)
        this.nextIdlePacket = Math.max(nextIdlePacket + IDLE_PACKET_DELAY, System.currentTimeMillis() - IDLE_PACKET_DELAY * IDLE_PACKET_LIMIT);
    }

    public long getNextIdlePacket() {
        return nextIdlePacket;
    }

    public boolean isGround() {
        return ground;
    }

    public void setGround(boolean ground) {
        this.ground = ground;
    }

    /**
     * Whether the player has died and not respawned yet.
     */
    public boolean isDead() {
        return deathMovementPackets != -1;
    }

    public void setDead(boolean dead) {
        if (!dead) {
            this.deathMovementPackets = -1;
        } else if (this.deathMovementPackets == -1) {
            this.deathMovementPackets = 0;
        }
    }

    /**
     * Counts a movement packet about to be sent to the server and returns whether it should be sent.
     * <p>
     * After dying, a 1.8 client keeps sending movement during the 20 ticks of its death animation, so the body still moves
     * with knockback, and then stops. A 1.8 server advances the player's death animation once per accepted movement packet,
     * marks the player dead after 20, and from then on would answer further movement with position corrections.
     *
     * @return false once the movement of the death animation has been sent
     */
    public boolean countMovement() {
        if (deathMovementPackets == -1) {
            return true;
        }
        if (deathMovementPackets >= DEATH_MOVEMENT_PACKETS) {
            return false;
        }
        deathMovementPackets++;
        return true;
    }
}
