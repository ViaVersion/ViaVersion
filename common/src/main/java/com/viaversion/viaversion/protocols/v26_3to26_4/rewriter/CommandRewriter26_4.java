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
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.ClientboundPacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.rewriter.ComponentRewriter;
import com.viaversion.viaversion.api.rewriter.RegistryDataRewriter;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.rewriter.CommandRewriter;
import com.viaversion.viaversion.util.Key;
import java.util.List;

/**
 * Rewriter for the commands packet as of 26.4, with argument data defined per argument type and suggestion types sent as registry ids.
 */
public class CommandRewriter26_4<C extends ClientboundPacketType> extends CommandRewriter<C> {

    public static final List<String> SUGGESTION_TYPES = List.of("ask_server", "available_sounds", "summonable_entities", "post_effects", "literal");
    public static final int ASK_SERVER_SUGGESTION = 0;
    public static final int LITERAL_SUGGESTION = 4;

    public CommandRewriter26_4(final Protocol<C, ?, ?, ?> protocol) {
        super(protocol);
        this.parserHandlers.put("minecraft:double", wrapper -> passthroughBounds(wrapper, Types.DOUBLE));
        this.parserHandlers.put("minecraft:float", wrapper -> passthroughBounds(wrapper, Types.FLOAT));
        this.parserHandlers.put("minecraft:integer", wrapper -> passthroughBounds(wrapper, Types.INT));
        this.parserHandlers.put("minecraft:long", wrapper -> passthroughBounds(wrapper, Types.LONG));
        this.parserHandlers.put("minecraft:time", wrapper -> passthroughBounds(wrapper, Types.INT));
        this.parserHandlers.put("minecraft:score_holder", wrapper -> wrapper.passthrough(Types.BOOLEAN)); // Allows multiple
        this.parserHandlers.put("minecraft:vec2", wrapper -> wrapper.passthrough(Types.BOOLEAN)); // Center correct
        this.parserHandlers.put("minecraft:vec3", wrapper -> wrapper.passthrough(Types.BOOLEAN)); // Center correct
        this.parserHandlers.put("minecraft:pattern", wrapper -> {
            wrapper.passthrough(Types.STRING); // Pattern
            processComponent(wrapper, wrapper.passthrough(Types.TRUSTED_OPTIONAL_TAG)); // Error message
        });
        for (final String validatedArgumentType : new String[]{"loot_table", "loot_predicate", "loot_modifier", "context_float_provider", "context_int_provider", "slot_source"}) {
            this.parserHandlers.put(Key.namespaced(validatedArgumentType), wrapper -> wrapper.passthrough(Types.VAR_INT)); // Context key set
        }
    }

    public void registerDeclareCommands26_4(final C packetType) {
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

            if (nodeType == 2) { // Argument node
                final int argumentTypeId = wrapper.read(Types.VAR_INT);
                final String argumentType = argumentType(argumentTypeId);
                if (argumentType == null) {
                    // Modded servers may send unknown argument types that are ignored by the client
                    wrapper.write(Types.VAR_INT, mapInvalidArgumentType(argumentTypeId));
                    continue;
                }

                if (!handleRemovedRegistryArgument(wrapper, argumentType)) {
                    final String newArgumentType = handleArgumentType(argumentType);
                    Preconditions.checkNotNull(newArgumentType, "No mapping for argument type %s", argumentType);
                    wrapper.write(Types.VAR_INT, mappedArgumentTypeId(newArgumentType));
                    handleArgument(wrapper, argumentType);
                }

                if ((flags & 0x10) != 0) {
                    handleSuggestionType(wrapper);
                }
            }
        }

        wrapper.passthrough(Types.VAR_INT); // Root node index
    }

    /**
     * Handles the suggestion type of an argument node.
     *
     * @param wrapper packet wrapper
     */
    public void handleSuggestionType(final PacketWrapper wrapper) {
        final int suggestionType = wrapper.passthrough(Types.VAR_INT);
        if (suggestionType == LITERAL_SUGGESTION) {
            wrapper.passthrough(Types.STRING_ARRAY); // Literals
        }
    }

    private boolean handleRemovedRegistryArgument(final PacketWrapper wrapper, final String argumentType) {
        final RegistryDataRewriter registryDataRewriter = protocol.getRegistryDataRewriter();
        if (registryDataRewriter == null || !registryDataRewriter.hasRegistriesToRemove() || !REGISTRY_ARGUMENT_TYPES.contains(Key.stripMinecraftNamespace(argumentType))) {
            return false;
        }

        final String registry = wrapper.read(Types.STRING);
        if (registryDataRewriter.shouldRemoveRegistry(registry)) {
            // Map removed registry arguments to a plain quotable string
            wrapper.write(Types.VAR_INT, mappedArgumentTypeId("quoted_string"));
            return true;
        }

        // Keep reading
        wrapper.write(Types.STRING, registry);
        wrapper.rewindReader(1);
        return false;
    }

    protected void processComponent(final PacketWrapper wrapper, final Tag tag) {
        final ComponentRewriter componentRewriter = protocol.getComponentRewriter();
        if (componentRewriter != null) {
            componentRewriter.processTag(wrapper.user(), tag);
        }
    }

    protected static <T extends Number> void passthroughBounds(final PacketWrapper wrapper, final Type<T> type) {
        final byte flags = wrapper.passthrough(Types.BYTE);
        if ((flags & 0x01) != 0) wrapper.passthrough(type); // Min value
        if ((flags & 0x02) != 0) wrapper.passthrough(type); // Max value
    }
}
