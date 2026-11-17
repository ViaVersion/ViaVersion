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

import com.google.common.base.Preconditions;
import com.viaversion.viaversion.api.data.FullMappings;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.ClientboundPacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.rewriter.RegistryDataRewriter;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.util.Key;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.checkerframework.checker.nullness.qual.Nullable;

/**
 * Abstract rewriter for the declare commands packet to handle argument type name and content changes.
 */
public class CommandRewriter<C extends ClientboundPacketType> {

    private static final Set<String> REGISTRY_ARGUMENT_TYPES = Set.of("resource", "resource_key", "resource_or_tag", "resource_or_tag_key", "resource_selector");
    protected final Protocol<C, ?, ?, ?> protocol;
    protected final Map<String, CommandArgumentConsumer> parserHandlers = new HashMap<>();

    public CommandRewriter(Protocol<C, ?, ?, ?> protocol) {
        this.protocol = protocol;

        // Register default parsers
        this.parserHandlers.put("brigadier:double", wrapper -> {
            byte propertyFlags = wrapper.passthrough(Types.BYTE); // Flags
            if ((propertyFlags & 0x01) != 0) wrapper.passthrough(Types.DOUBLE); // Min Value
            if ((propertyFlags & 0x02) != 0) wrapper.passthrough(Types.DOUBLE); // Max Value
        });
        this.parserHandlers.put("brigadier:float", wrapper -> {
            byte propertyFlags = wrapper.passthrough(Types.BYTE); // Flags
            if ((propertyFlags & 0x01) != 0) wrapper.passthrough(Types.FLOAT); // Min Value
            if ((propertyFlags & 0x02) != 0) wrapper.passthrough(Types.FLOAT); // Max Value
        });
        this.parserHandlers.put("brigadier:integer", wrapper -> {
            byte propertyFlags = wrapper.passthrough(Types.BYTE); // Flags
            if ((propertyFlags & 0x01) != 0) wrapper.passthrough(Types.INT); // Min Value
            if ((propertyFlags & 0x02) != 0) wrapper.passthrough(Types.INT); // Max Value
        });
        this.parserHandlers.put("brigadier:long", wrapper -> {
            byte propertyFlags = wrapper.passthrough(Types.BYTE); // Flags
            if ((propertyFlags & 0x01) != 0) wrapper.passthrough(Types.LONG); // Min Value
            if ((propertyFlags & 0x02) != 0) wrapper.passthrough(Types.LONG); // Max Value
        });
        this.parserHandlers.put("brigadier:string", wrapper -> wrapper.passthrough(Types.VAR_INT)); // Flags
        this.parserHandlers.put("minecraft:entity", wrapper -> wrapper.passthrough(Types.BYTE)); // Flags
        this.parserHandlers.put("minecraft:score_holder", wrapper -> wrapper.passthrough(Types.BYTE)); // Flags
        this.parserHandlers.put("minecraft:resource", wrapper -> wrapper.passthrough(Types.STRING)); // Resource location
        this.parserHandlers.put("minecraft:resource_or_tag", wrapper -> wrapper.passthrough(Types.STRING)); // Resource location/tag
        this.parserHandlers.put("minecraft:resource_or_tag_key", wrapper -> wrapper.passthrough(Types.STRING)); // Resource location
        this.parserHandlers.put("minecraft:resource_key", wrapper -> wrapper.passthrough(Types.STRING)); // Resource location/tag
        this.parserHandlers.put("minecraft:resource_selector", wrapper -> wrapper.passthrough(Types.STRING));
    }

    public void registerDeclareCommands(C packetType) {
        protocol.registerClientbound(packetType, wrapper -> {
            int size = wrapper.passthrough(Types.VAR_INT);
            for (int i = 0; i < size; i++) {
                byte flags = wrapper.passthrough(Types.BYTE);
                wrapper.passthrough(Types.VAR_INT_ARRAY_PRIMITIVE); // Children indices
                if ((flags & 0x08) != 0) {
                    wrapper.passthrough(Types.VAR_INT); // Redirect node index
                }

                byte nodeType = (byte) (flags & 0x03);
                if (nodeType == 1 || nodeType == 2) { // Literal/argument node
                    wrapper.passthrough(Types.STRING); // Name
                }

                if (nodeType == 2) { // Argument node
                    String argumentType = wrapper.read(Types.STRING);
                    String newArgumentType = handleArgumentType(argumentType);
                    if (newArgumentType != null) {
                        wrapper.write(Types.STRING, newArgumentType);
                    }

                    // Always call the handler using the previous name
                    handleArgument(wrapper, argumentType);
                }

                if ((flags & 0x10) != 0) {
                    handleSuggestionType(wrapper);
                }
            }

            wrapper.passthrough(Types.VAR_INT); // Root node index
        });
    }

    public void registerDeclareCommands1_19(C packetType) {
        // Don't check for identity mappings here, since overrides may be needed outside of id remapping
        protocol.registerClientbound(packetType, this::handle1_19);
    }

    public void handle1_19(PacketWrapper wrapper) {
        int size = wrapper.passthrough(Types.VAR_INT);
        for (int i = 0; i < size; i++) {
            byte flags = wrapper.passthrough(Types.BYTE);
            wrapper.passthrough(Types.VAR_INT_ARRAY_PRIMITIVE); // Children indices
            if ((flags & 0x08) != 0) {
                wrapper.passthrough(Types.VAR_INT); // Redirect node index
            }

            byte nodeType = (byte) (flags & 0x03);
            if (nodeType == 1 || nodeType == 2) { // Literal/argument node
                wrapper.passthrough(Types.STRING); // Name
            }

            if (nodeType == 2) { // Argument node
                int argumentTypeId = wrapper.read(Types.VAR_INT);
                String argumentType = argumentType(argumentTypeId);
                if (argumentType == null) {
                    // Modded servers may send unknown argument types that are ignored by the client
                    // Adjust the id to the hopefully still assumed out-of-bounds pos...
                    wrapper.write(Types.VAR_INT, mapInvalidArgumentType(argumentTypeId));
                    continue;
                }

                String newArgumentType = handleArgumentType(wrapper, argumentType);
                Preconditions.checkNotNull(newArgumentType, "No mapping for argument type %s", argumentType);

                boolean removedRegistryArgument = false;
                final RegistryDataRewriter registryDataRewriter = protocol.getRegistryDataRewriter();
                if (registryDataRewriter != null && registryDataRewriter.hasRegistriesToRemove() && REGISTRY_ARGUMENT_TYPES.contains(Key.stripMinecraftNamespace(argumentType))) {
                    final String registry = wrapper.read(Types.STRING);
                    if (registryDataRewriter.shouldRemoveRegistry(registry)) {
                        // Map removed registry arguments to a plain quotable string
                        removedRegistryArgument = true;
                        writeQuotableStringArgument(wrapper);
                    } else {
                        // Keep reading
                        wrapper.write(Types.STRING, registry);
                        wrapper.rewindReader(1);
                    }
                }

                if (!removedRegistryArgument) {
                    wrapper.write(Types.VAR_INT, mappedArgumentTypeId(newArgumentType));
                    // Call the handler using the previous name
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
     * Reads and writes the custom suggestion type. Can be overridden.
     *
     * @param wrapper packet wrapper
     */
    protected void handleSuggestionType(final PacketWrapper wrapper) {
        wrapper.passthrough(Types.STRING); // Suggestion type
    }

    /**
     * Writes the mapped argument type id and properties of a quotable string argument, used as a fallback for removed argument types.
     *
     * @param wrapper packet wrapper
     */
    protected void writeQuotableStringArgument(final PacketWrapper wrapper) {
        wrapper.write(Types.VAR_INT, mappedArgumentTypeId("brigadier:string"));
        wrapper.write(Types.VAR_INT, 1); // Quotable phrase
    }

    public void handleArgument(PacketWrapper wrapper, String argumentType) {
        CommandArgumentConsumer handler = parserHandlers.get(argumentType);
        if (handler != null) {
            handler.accept(wrapper);
        }
    }

    /**
     * Can be overridden if needed.
     *
     * @param argumentType argument type
     * @return mapped argument type
     */
    public String handleArgumentType(final String argumentType) {
        if (protocol.getMappingData() != null && protocol.getMappingData().getArgumentTypeMappings() != null) {
            return protocol.getMappingData().getArgumentTypeMappings().mappedIdentifier(argumentType);
        }
        return argumentType;
    }

    /**
     * Can be overridden if the mapped argument type depends on the argument's properties, which can be read from the wrapper.
     * Properties consumed here are not passed to {@link #handleArgument(PacketWrapper, String)} anymore.
     *
     * @param wrapper      packet wrapper, positioned at the argument's properties
     * @param argumentType argument type
     * @return mapped argument type
     */
    protected String handleArgumentType(final PacketWrapper wrapper, final String argumentType) {
        return handleArgumentType(argumentType);
    }

    protected @Nullable String argumentType(final int argumentTypeId) {
        final FullMappings mappings = protocol.getMappingData().getArgumentTypeMappings();
        final String identifier = mappings.identifier(argumentTypeId);
        // Allow unknown argument types to be passed through as long as they are actually out of bounds
        Preconditions.checkArgument(identifier != null || argumentTypeId >= mappings.size(), "Unknown argument type id %s", argumentTypeId);
        return identifier;
    }

    protected int mappedArgumentTypeId(final String mappedArgumentType) {
        return protocol.getMappingData().getArgumentTypeMappings().mappedId(mappedArgumentType);
    }

    private int mapInvalidArgumentType(final int id) {
        if (id < 0) {
            return id;
        }

        final FullMappings mappings = protocol.getMappingData().getArgumentTypeMappings();
        final int idx = id - mappings.size();
        return mappings.mappedSize() + idx;
    }

    @FunctionalInterface
    public interface CommandArgumentConsumer {

        void accept(PacketWrapper wrapper);
    }
}
