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

import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.ClientboundPacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.rewriter.CommandRewriter;
import java.util.List;

public class CommandRewriter26_4<C extends ClientboundPacketType> extends CommandRewriter<C> {

    public CommandRewriter26_4(final Protocol<C, ?, ?, ?> protocol) {
        super(protocol);

        this.parserHandlers.put("minecraft:double", wrapper -> {
            final byte flags = wrapper.passthrough(Types.BYTE); // Flags
            if ((flags & 0x01) != 0) wrapper.passthrough(Types.DOUBLE); // Min Value
            if ((flags & 0x02) != 0) wrapper.passthrough(Types.DOUBLE); // Max Value
        });
        this.parserHandlers.put("minecraft:float", wrapper -> {
            final byte flags = wrapper.passthrough(Types.BYTE); // Flags
            if ((flags & 0x01) != 0) wrapper.passthrough(Types.FLOAT); // Min Value
            if ((flags & 0x02) != 0) wrapper.passthrough(Types.FLOAT); // Max Value
        });
        this.parserHandlers.put("minecraft:integer", this::passthroughIntBounds);
        this.parserHandlers.put("minecraft:time", this::passthroughIntBounds);
        this.parserHandlers.put("minecraft:long", wrapper -> {
            final byte flags = wrapper.passthrough(Types.BYTE); // Flags
            if ((flags & 0x01) != 0) wrapper.passthrough(Types.LONG); // Min Value
            if ((flags & 0x02) != 0) wrapper.passthrough(Types.LONG); // Max Value
        });
        this.parserHandlers.put("minecraft:string", wrapper -> wrapper.passthrough(Types.VAR_INT)); // String type
        this.parserHandlers.put("minecraft:pattern", wrapper -> {
            wrapper.passthrough(Types.STRING); // Pattern
            wrapper.passthrough(Types.TRUSTED_OPTIONAL_TAG); // Error message
        });
        this.parserHandlers.put("minecraft:vec2", wrapper -> wrapper.passthrough(Types.BOOLEAN)); // Auto center
        this.parserHandlers.put("minecraft:vec3", wrapper -> wrapper.passthrough(Types.BOOLEAN)); // Auto center
        for (final String argumentType : List.of("loot_table", "loot_predicate", "loot_modifier", "context_float_provider", "context_int_provider", "slot_source")) {
            this.parserHandlers.put("minecraft:" + argumentType, wrapper -> wrapper.passthrough(Types.VAR_INT)); // Context key set
        }
    }

    private void passthroughIntBounds(final PacketWrapper wrapper) {
        final byte flags = wrapper.passthrough(Types.BYTE); // Flags
        if ((flags & 0x01) != 0) wrapper.passthrough(Types.INT); // Min Value
        if ((flags & 0x02) != 0) wrapper.passthrough(Types.INT); // Max Value
    }

    @Override
    protected void handleSuggestionType(final PacketWrapper wrapper) {
        final int suggestionType = wrapper.passthrough(Types.VAR_INT);
        if (suggestionType == 4) { // Literal suggestion
            wrapper.passthrough(Types.STRING_ARRAY); // Values
        }
    }

    @Override
    protected String mappedStringArgumentType() {
        return "string";
    }
}
