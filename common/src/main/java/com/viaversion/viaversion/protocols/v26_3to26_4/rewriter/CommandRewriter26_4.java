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
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.rewriter.CommandRewriter;
import com.viaversion.viaversion.util.Key;
import java.util.Set;

public class CommandRewriter26_4<C extends ClientboundPacketType> extends CommandRewriter<C> {

    public static final int SUGGESTION_ASK_SERVER = 0;
    public static final int SUGGESTION_AVAILABLE_SOUNDS = 1;
    public static final int SUGGESTION_SUMMONABLE_ENTITIES = 2;
    public static final int SUGGESTION_POST_EFFECTS = 3;
    public static final int SUGGESTION_LITERAL = 4;

    private static final Set<String> REGISTRY_ARGUMENT_TYPES = Set.of("resource", "resource_or_tag", "resource_selector");

    public CommandRewriter26_4(final Protocol<C, ?, ?, ?> protocol) {
        super(protocol);
        this.parserHandlers.clear();
        this.parserHandlers.put("minecraft:double", wrapper -> {
            final byte propertyFlags = wrapper.passthrough(Types.BYTE);
            if ((propertyFlags & 0x01) != 0) {
                wrapper.passthrough(Types.DOUBLE);
            }
            if ((propertyFlags & 0x02) != 0) {
                wrapper.passthrough(Types.DOUBLE);
            }
        });
        this.parserHandlers.put("minecraft:float", wrapper -> {
            final byte propertyFlags = wrapper.passthrough(Types.BYTE);
            if ((propertyFlags & 0x01) != 0) {
                wrapper.passthrough(Types.FLOAT);
            }
            if ((propertyFlags & 0x02) != 0) {
                wrapper.passthrough(Types.FLOAT);
            }
        });
        this.parserHandlers.put("minecraft:integer", wrapper -> {
            final byte propertyFlags = wrapper.passthrough(Types.BYTE);
            if ((propertyFlags & 0x01) != 0) {
                wrapper.passthrough(Types.INT);
            }
            if ((propertyFlags & 0x02) != 0) {
                wrapper.passthrough(Types.INT);
            }
        });
        this.parserHandlers.put("minecraft:long", wrapper -> {
            final byte propertyFlags = wrapper.passthrough(Types.BYTE);
            if ((propertyFlags & 0x01) != 0) {
                wrapper.passthrough(Types.LONG);
            }
            if ((propertyFlags & 0x02) != 0) {
                wrapper.passthrough(Types.LONG);
            }
        });
        this.parserHandlers.put("minecraft:time", wrapper -> {
            final byte propertyFlags = wrapper.passthrough(Types.BYTE);
            if ((propertyFlags & 0x01) != 0) {
                wrapper.passthrough(Types.INT);
            }
            if ((propertyFlags & 0x02) != 0) {
                wrapper.passthrough(Types.INT);
            }
        });
        this.parserHandlers.put("minecraft:entity", wrapper -> wrapper.passthrough(Types.BYTE));
        this.parserHandlers.put("minecraft:score_holder", wrapper -> wrapper.passthrough(Types.BYTE));
        this.parserHandlers.put("minecraft:resource", wrapper -> wrapper.passthrough(Types.STRING));
        this.parserHandlers.put("minecraft:resource_or_tag", wrapper -> wrapper.passthrough(Types.STRING));
        this.parserHandlers.put("minecraft:resource_selector", wrapper -> wrapper.passthrough(Types.STRING));
        this.parserHandlers.put("minecraft:vec2", wrapper -> wrapper.passthrough(Types.BOOLEAN));
        this.parserHandlers.put("minecraft:vec3", wrapper -> wrapper.passthrough(Types.BOOLEAN));
        this.parserHandlers.put("minecraft:context_float_provider", wrapper -> wrapper.passthrough(Types.VAR_INT));
        this.parserHandlers.put("minecraft:context_int_provider", wrapper -> wrapper.passthrough(Types.VAR_INT));
        this.parserHandlers.put("minecraft:loot_modifier", wrapper -> wrapper.passthrough(Types.VAR_INT));
        this.parserHandlers.put("minecraft:loot_predicate", wrapper -> wrapper.passthrough(Types.VAR_INT));
        this.parserHandlers.put("minecraft:loot_table", wrapper -> wrapper.passthrough(Types.VAR_INT));
        this.parserHandlers.put("minecraft:slot_source", wrapper -> wrapper.passthrough(Types.VAR_INT));
        this.parserHandlers.put("minecraft:pattern", wrapper -> {
            wrapper.passthrough(Types.STRING); // Regex pattern
            final Tag errorMessage = wrapper.passthrough(Types.TRUSTED_OPTIONAL_TAG);
            final ComponentRewriter componentRewriter = protocol.getComponentRewriter();
            if (errorMessage != null && componentRewriter != null) {
                componentRewriter.processTag(wrapper.user(), errorMessage);
            }
        });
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
                    wrapper.write(Types.VAR_INT, mapInvalidArgumentTypeId(argumentTypeId));
                    continue;
                }

                final String newArgumentType = handleArgumentType(argumentType);
                Preconditions.checkNotNull(newArgumentType, "No mapping for argument type %s", argumentType);

                boolean removedRegistryArgument = false;
                final RegistryDataRewriter registryDataRewriter = protocol.getRegistryDataRewriter();
                if (registryDataRewriter != null && registryDataRewriter.hasRegistriesToRemove() && REGISTRY_ARGUMENT_TYPES.contains(Key.stripMinecraftNamespace(argumentType))) {
                    final String registry = wrapper.read(Types.STRING);
                    if (registryDataRewriter.shouldRemoveRegistry(registry)) {
                        removedRegistryArgument = true;
                        wrapper.write(Types.VAR_INT, mappedArgumentTypeId("minecraft:quoted_string"));
                    } else {
                        wrapper.write(Types.STRING, registry);
                        wrapper.rewindReader(1);
                    }
                }

                if (!removedRegistryArgument) {
                    wrapper.write(Types.VAR_INT, mappedArgumentTypeId(newArgumentType));
                    handleArgument(wrapper, argumentType);
                }

                if ((flags & 0x10) != 0) {
                    handleSuggestion26_4(wrapper);
                }
            }
        }

        wrapper.passthrough(Types.VAR_INT); // Root node index
    }

    protected void handleSuggestion26_4(final PacketWrapper wrapper) {
        final int suggestionTypeId = wrapper.passthrough(Types.VAR_INT);
        if (suggestionTypeId == SUGGESTION_LITERAL) {
            wrapper.passthrough(Types.STRING_ARRAY);
        }
    }

    private int mapInvalidArgumentTypeId(final int id) {
        if (id < 0) {
            return id;
        }
        final int idx = id - protocol.getMappingData().getArgumentTypeMappings().size();
        return protocol.getMappingData().getArgumentTypeMappings().mappedSize() + idx;
    }
}
