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
package com.viaversion.viaversion.rewriter;

import com.viaversion.viaversion.api.data.Mappings;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.SoundEvent;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.ClientboundPacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Types;
import org.checkerframework.checker.nullness.qual.Nullable;

public class SoundRewriter<C extends ClientboundPacketType> {
    protected final Protocol<C, ?, ?, ?> protocol;

    public SoundRewriter(Protocol<C, ?, ?, ?> protocol) {
        this.protocol = protocol;
    }

    public void registerSound(C packetType) {
        if (protocol.getMappingData() == null || Mappings.isIntIdIdentity(protocol.getMappingData().getSoundMappings())) {
            return;
        }
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Sound id
            handleSound(wrapper);
        });
    }

    public void registerNamedSound(final C packetType) {
        if (protocol.getMappingData() == null || Mappings.isFullIdentity(protocol.getMappingData().getFullSoundMappings())) {
            return;
        }
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.STRING); // Sound identifier
            handleNamedSound(wrapper);
        });
    }

    public void registerStopSound(final C packetType) {
        if (protocol.getMappingData() == null || Mappings.isFullIdentity(protocol.getMappingData().getFullSoundMappings())) {
            return;
        }
        protocol.registerClientbound(packetType, wrapper -> {
            final byte flags = wrapper.passthrough(Types.BYTE);
            if ((flags & 0x01) != 0) {
                wrapper.passthrough(Types.VAR_INT); // Source
            }

            if ((flags & 0x02) == 0) return; // No sound specified
            final String soundId = wrapper.read(Types.STRING);
            final String mappedId = protocol.getMappingData().getFullSoundMappings().mappedIdentifier(soundId);
            if (mappedId == null) {
                // No mapping found
                wrapper.write(Types.STRING, soundId);
                return;
            }

            if (!mappedId.isEmpty()) {
                wrapper.write(Types.STRING, mappedId);
            } else {
                // Cancel if set to empty
                wrapper.cancel();
            }
        });
    }

    public PacketHandler getNamedSoundHandler() {
        return this::handleNamedSound;
    }

    public void handleNamedSound(final PacketWrapper wrapper) {
        final String soundId = wrapper.get(Types.STRING, 0);
        final String mappedId = protocol.getMappingData().getFullSoundMappings().mappedIdentifier(soundId);
        if (mappedId == null) {
            return;
        }

        if (!mappedId.isEmpty()) {
            wrapper.set(Types.STRING, 0, mappedId);
        } else {
            wrapper.cancel();
        }
    }

    public void registerSound1_19_3(C packetType) {
        if (protocol.getMappingData() != null && !Mappings.isFullIdentity(protocol.getMappingData().getFullSoundMappings())) {
            protocol.registerClientbound(packetType, soundHolderHandler());
        }
    }

    public PacketHandler soundHolderHandler() {
        return this::handleSoundHolder;
    }

    public void handleSoundHolder(final PacketWrapper wrapper) {
        Holder<SoundEvent> soundEventHolder = wrapper.read(Types.SOUND_EVENT);
        if (soundEventHolder.isDirect()) {
            // Is followed by the resource loation
            wrapper.write(Types.SOUND_EVENT, rewriteSoundEvent(wrapper, soundEventHolder));
            return;
        }

        final int mappedId = protocol.getMappingData().getSoundMappings().getNewId(soundEventHolder.id());
        if (mappedId == -1) {
            wrapper.cancel();
            return;
        }

        if (mappedId != soundEventHolder.id()) {
            soundEventHolder = Holder.of(mappedId);
        }

        wrapper.write(Types.SOUND_EVENT, soundEventHolder);
    }

    public Holder<SoundEvent> rewriteSoundEvent(final PacketWrapper wrapper, final Holder<SoundEvent> soundEventHolder) {
        final SoundEvent soundEvent = soundEventHolder.value();
        final String mappedIdentifier = protocol.getMappingData().getFullSoundMappings().mappedIdentifier(soundEvent.identifier());
        if (mappedIdentifier != null) {
            if (!mappedIdentifier.isEmpty()) {
                return Holder.of(soundEvent.withIdentifier(mappedIdentifier));
            }
            wrapper.cancel();
        }
        return soundEventHolder;
    }

    /**
     * Rewrites an optional sound event holder, writing an empty value if the sound has been removed.
     *
     * @param wrapper packet wrapper
     */
    public void handleOptionalSoundHolder(final PacketWrapper wrapper) {
        final Holder<SoundEvent> soundEventHolder = wrapper.read(Types.OPTIONAL_SOUND_EVENT);
        wrapper.write(Types.OPTIONAL_SOUND_EVENT, soundEventHolder != null ? rewriteSoundHolder(soundEventHolder) : null);
    }

    /**
     * Rewrites the given sound event holder.
     *
     * @param soundEventHolder sound event holder
     * @return the rewritten sound event holder, or null if the sound has been removed
     */
    public @Nullable Holder<SoundEvent> rewriteSoundHolder(final Holder<SoundEvent> soundEventHolder) {
        if (soundEventHolder.isDirect()) {
            final SoundEvent soundEvent = soundEventHolder.value();
            final String mappedIdentifier = protocol.getMappingData().getFullSoundMappings().mappedIdentifier(soundEvent.identifier());
            if (mappedIdentifier == null) {
                return soundEventHolder;
            }
            return !mappedIdentifier.isEmpty() ? Holder.of(soundEvent.withIdentifier(mappedIdentifier)) : null;
        }

        final int mappedId = protocol.getMappingData().getSoundMappings().getNewId(soundEventHolder.id());
        if (mappedId == -1) {
            return null;
        }
        return mappedId != soundEventHolder.id() ? Holder.of(mappedId) : soundEventHolder;
    }

    public PacketHandler getSoundHandler() {
        return this::handleSound;
    }

    public void handleSound(final PacketWrapper wrapper) {
        final int soundId = wrapper.get(Types.VAR_INT, 0);
        final int mappedId = protocol.getMappingData().getSoundMappings().getNewId(soundId);
        if (mappedId == -1) {
            wrapper.cancel();
        } else if (soundId != mappedId) {
            wrapper.set(Types.VAR_INT, 0, mappedId);
        }
    }
}
