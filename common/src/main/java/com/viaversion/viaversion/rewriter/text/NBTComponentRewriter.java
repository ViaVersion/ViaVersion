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
package com.viaversion.viaversion.rewriter.text;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.item.data.ChatType;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.ClientboundPacketType;
import com.viaversion.viaversion.api.rewriter.RegistryDataRewriter;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import org.checkerframework.checker.nullness.qual.Nullable;

/**
 * Rewrites nbt serialized components from 1.21.5 upwards, with basic handling for json components.
 *
 * @param <C> clientbound packet type
 */
public class NBTComponentRewriter<C extends ClientboundPacketType> extends ComponentRewriterBase<C> {

    public NBTComponentRewriter(final Protocol<C, ?, ?, ?> protocol) {
        super(protocol, ReadType.NBT);
    }

    @Override
    protected void processCompoundTag(final UserConnection connection, final CompoundTag tag) {
        super.processCompoundTag(connection, tag);

        final CompoundTag clickEvent = tag.getCompoundTag("click_event");
        if (clickEvent != null) {
            handleClickEvent(connection, clickEvent);
        }
    }

    @Override
    protected void handleHoverEvent(final UserConnection connection, final JsonObject hoverEvent) {
        // To override if needed (don't forget to call super)
        final JsonElement actionElement = hoverEvent.get("action");
        if (actionElement == null || !actionElement.isJsonPrimitive()) {
            return;
        }

        final String action = actionElement.getAsString();
        if (action.equals("show_text")) {
            processText(connection, hoverEvent.get("value"));
        } else if (action.equals("show_entity")) {
            processText(connection, hoverEvent.get("name"));

            final JsonElement idElement = hoverEvent.get("id");
            if (idElement != null && idElement.isJsonPrimitive() && protocol.getEntityRewriter() != null) {
                hoverEvent.addProperty("id", protocol.getEntityRewriter().mappedEntityIdentifier(idElement.getAsString()));
            }
        } else if (action.equals("show_item")) {
            // Ideally handled via handleShowItem, but that requires NBT, so only the id is mapped and components are dropped
            final JsonElement idElement = hoverEvent.get("id");
            if (idElement != null && idElement.isJsonPrimitive()) {
                final String mappedId = protocol.getMappingData().getFullItemMappings().mappedIdentifier(idElement.getAsString());
                if (mappedId != null) {
                    hoverEvent.addProperty("id", mappedId);
                }
            }
            hoverEvent.remove("components");
        }
    }

    @Override
    protected void handleHoverEvent(final UserConnection connection, final CompoundTag hoverEventTag) {
        // To override if needed (don't forget to call super)
        final StringTag actionTag = hoverEventTag.getStringTag("action");
        if (actionTag == null) {
            return;
        }

        final String action = actionTag.getValue();
        if (action.equals("show_text")) {
            processTag(connection, hoverEventTag.get("value"));
        } else if (action.equals("show_entity")) {
            processTag(connection, hoverEventTag.get("name"));

            final StringTag idTag = hoverEventTag.getStringTag("id");
            if (idTag != null && protocol.getEntityRewriter() != null) {
                idTag.setValue(protocol.getEntityRewriter().mappedEntityIdentifier(idTag.getValue()));
            }
        } else if (action.equals("show_item")) {
            final CompoundTag componentsTag = hoverEventTag.getCompoundTag("components");
            handleShowItem(connection, hoverEventTag, componentsTag);
        }
    }

    protected void handleClickEvent(final UserConnection connection, final CompoundTag clickEventTag) {
        // To override if needed (don't forget to call super)
        final StringTag actionTag = clickEventTag.getStringTag("action");
        if (actionTag == null) {
            return;
        }

        final String action = actionTag.getValue();
        if (!action.equals("show_dialog")) {
            return;
        }

        final CompoundTag dialogTag = clickEventTag.getCompoundTag("dialog");
        if (dialogTag == null) {
            return;
        }

        final RegistryDataRewriter registryRewriter = protocol.getRegistryDataRewriter();
        if (registryRewriter != null) {
            registryRewriter.updateDialog(connection, dialogTag);
        }
    }

    @Override
    protected void handleNestedComponent(final UserConnection connection, @Nullable final Tag tag) {
        processTag(connection, tag);
    }

    @Override
    protected String hoverEventKey() {
        return "hover_event";
    }

    public void registerPlayerChat1_21_5(final C packetType) {
        registerPlayerChat(packetType, Types.LONG_ARRAY_PRIMITIVE);
    }

    public void registerPlayerChat26_3(final C packetType) {
        registerPlayerChat(packetType, Types.BIT_SET);
    }

    private void registerPlayerChat(final C packetType, final Type<?> maskType) {
        protocol.registerClientbound(packetType, wrapper -> {
            wrapper.passthrough(Types.VAR_INT); // Index
            wrapper.passthrough(Types.UUID); // Sender
            wrapper.passthrough(Types.VAR_INT); // Index
            wrapper.passthrough(Types.OPTIONAL_SIGNATURE_BYTES); // Signature
            wrapper.passthrough(Types.STRING); // Plain content
            wrapper.passthrough(Types.LONG); // Timestamp
            wrapper.passthrough(Types.LONG); // Salt

            final int lastSeen = wrapper.passthrough(Types.VAR_INT);
            for (int i = 0; i < lastSeen; i++) {
                final int index = wrapper.passthrough(Types.VAR_INT);
                if (index == 0) {
                    wrapper.passthrough(Types.SIGNATURE_BYTES);
                }
            }

            processTag(wrapper.user(), wrapper.passthrough(Types.TRUSTED_OPTIONAL_TAG)); // Unsigned content

            final int filterMaskType = wrapper.passthrough(Types.VAR_INT);
            if (filterMaskType == 2) { // Partially filtered
                wrapper.passthrough(maskType); // Mask
            }

            wrapper.passthrough(ChatType.TYPE); // Chat Type
            processTag(wrapper.user(), wrapper.passthrough(Types.TRUSTED_TAG)); // Name
            processTag(wrapper.user(), wrapper.passthrough(Types.TRUSTED_OPTIONAL_TAG)); // Target Name
        });
    }
}
