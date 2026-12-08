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

import com.google.common.base.Preconditions;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v1_19_3to1_19_4.rewriter.CommandRewriter1_19_4;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPacket26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.util.Key;

/**
 * Converts the 26.3 commands packet to the 26.4 format, where argument types carry their own data and suggestion types are registry ids.
 */
public final class CommandPacketRewriter26_4 extends CommandRewriter1_19_4<ClientboundPacket26_3> {

    private static final String[] STRING_ARGUMENT_TYPES = {"word", "quoted_string", "greedy_string"};
    // Context key set ids in 26.4, matching the sets used by the respective vanilla commands
    private static final int CHEST_CONTEXT = 2;
    private static final int COMMAND_PREDICATE_CONTEXT = 3;
    private static final int COMMAND_MODIFIER_CONTEXT = 4;
    private static final int COMMAND_SLOT_SOURCE_CONTEXT = 5;
    private static final int COMMAND_COMPUTE_DEFAULT_CONTEXT = 6;
    private static final byte MIN_BOUND = 0x01;

    public CommandPacketRewriter26_4(final Protocol26_3To26_4 protocol) {
        super(protocol);

        this.parserHandlers.put("minecraft:time", wrapper -> {
            final int min = wrapper.read(Types.INT);
            wrapper.write(Types.BYTE, MIN_BOUND);
            wrapper.write(Types.INT, min);
        });
        // Older clients always centered the coordinates
        this.parserHandlers.put("minecraft:vec2", wrapper -> wrapper.write(Types.BOOLEAN, true));
        this.parserHandlers.put("minecraft:vec3", wrapper -> wrapper.write(Types.BOOLEAN, true));
        // Arguments are now validated in the context the server uses them in, use the vanilla command contexts
        this.parserHandlers.put("minecraft:loot_table", wrapper -> wrapper.write(Types.VAR_INT, CHEST_CONTEXT));
        this.parserHandlers.put("minecraft:loot_predicate", wrapper -> wrapper.write(Types.VAR_INT, COMMAND_PREDICATE_CONTEXT));
        this.parserHandlers.put("minecraft:loot_modifier", wrapper -> wrapper.write(Types.VAR_INT, COMMAND_MODIFIER_CONTEXT));
        this.parserHandlers.put("minecraft:slot_source", wrapper -> wrapper.write(Types.VAR_INT, COMMAND_SLOT_SOURCE_CONTEXT));
        this.parserHandlers.put("minecraft:context_float_provider", wrapper -> wrapper.write(Types.VAR_INT, COMMAND_COMPUTE_DEFAULT_CONTEXT));
        this.parserHandlers.put("minecraft:context_int_provider", wrapper -> wrapper.write(Types.VAR_INT, COMMAND_COMPUTE_DEFAULT_CONTEXT));
    }

    public void registerDeclareCommands26_4(final ClientboundPacket26_3 packetType) {
        protocol.registerClientbound(packetType, this::handle26_4);
    }

    public void handle26_4(final PacketWrapper wrapper) {
        final int size = wrapper.passthrough(Types.VAR_INT);
        for (int i = 0; i < size; i++) {
            final byte flags = wrapper.passthrough(Types.BYTE);
            wrapper.passthrough(Types.VAR_INT_ARRAY_PRIMITIVE); // Children indices
            if ((flags & 0x08) != 0) {
                wrapper.passthrough(Types.VAR_INT); // Redirect node index
            }

            final byte nodeType = (byte) (flags & 0x03);
            if (nodeType == 1 || nodeType == 2) { // Literal/argument node
                wrapper.passthrough(Types.STRING); // Name
            }

            if (nodeType != 2) {
                continue;
            }

            final int argumentTypeId = wrapper.read(Types.VAR_INT);
            final String argumentType = argumentType(argumentTypeId);
            if (argumentType == null) {
                // Modded servers may send unknown argument types that are ignored by the client
                wrapper.write(Types.VAR_INT, mapInvalidArgumentType(argumentTypeId));
                continue;
            }

            if (argumentType.equals("brigadier:string")) {
                // The string type is now split into separate argument types
                final int stringType = wrapper.read(Types.VAR_INT);
                final String mappedType = stringType >= 0 && stringType < STRING_ARGUMENT_TYPES.length ? STRING_ARGUMENT_TYPES[stringType] : "greedy_string";
                wrapper.write(Types.VAR_INT, mappedArgumentTypeId(mappedType));
            } else {
                final String newArgumentType = handleArgumentType(argumentType);
                Preconditions.checkNotNull(newArgumentType, "No mapping for argument type %s", argumentType);
                wrapper.write(Types.VAR_INT, mappedArgumentTypeId(newArgumentType));
                handleArgument(wrapper, argumentType);
            }

            if ((flags & 0x10) != 0) {
                // Suggestion providers are now registry entries, unknown providers fall back to asking the server
                final String suggestionType = Key.stripMinecraftNamespace(wrapper.read(Types.STRING));
                final int suggestionTypeId = CommandRewriter26_4.SUGGESTION_TYPES.indexOf(suggestionType);
                wrapper.write(Types.VAR_INT, suggestionTypeId != -1 && suggestionTypeId != CommandRewriter26_4.LITERAL_SUGGESTION
                    ? suggestionTypeId : CommandRewriter26_4.ASK_SERVER_SUGGESTION);
            }
        }

        wrapper.passthrough(Types.VAR_INT); // Root node index
    }
}
