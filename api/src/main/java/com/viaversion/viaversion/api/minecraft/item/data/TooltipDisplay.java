/*
 * This file is part of ViaVersion - https://github.com/ViaVersion/ViaVersion
 * Copyright (C) 2016-2026 ViaVersion and contributors
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package com.viaversion.viaversion.api.minecraft.item.data;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.codec.Ops;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.util.Key;
import com.viaversion.viaversion.util.Limit;
import com.viaversion.viaversion.util.Rewritable;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSortedSet;

public record TooltipDisplay(boolean splitLines, boolean hideTooltip,
                             IntSortedSet hiddenComponents) implements Rewritable { // Keeping the ids raw makes this less annoying to deal with...

    public TooltipDisplay(final boolean hideTooltip, final IntSortedSet hiddenComponents) {
        this(true, hideTooltip, hiddenComponents);
    }

    public static final Type<TooltipDisplay> TYPE1_21_5 = new Type<>(TooltipDisplay.class) {

        @Override
        public TooltipDisplay read(final ByteBuf buffer) {
            final boolean hideTooltip = buffer.readBoolean();
            final IntSortedSet hiddenComponents = readHiddenComponents(buffer);
            return new TooltipDisplay(hideTooltip, hiddenComponents);
        }

        @Override
        public void write(final ByteBuf buffer, final TooltipDisplay value) {
            buffer.writeBoolean(value.hideTooltip());
            writeHiddenComponents(buffer, value.hiddenComponents());
        }

        @Override
        public void write(final Ops ops, final TooltipDisplay value) {
            final Key[] hiddenComponents = value.hiddenComponents.intStream().mapToObj(id -> ops.context().registryAccess().dataComponentType(id)).toArray(Key[]::new);
            ops.writeMap(map -> map
                .writeOptional("hide_tooltip", Types.BOOLEAN, value.hideTooltip, false)
                .writeOptional("hidden_components", Types.IDENTIFIER_ARRAY, hiddenComponents, new Key[0]));
        }
    };
    public static final Type<TooltipDisplay> TYPE26_4 = new Type<>(TooltipDisplay.class) {

        @Override
        public TooltipDisplay read(final ByteBuf buffer) {
            final boolean splitLines = buffer.readBoolean();
            final boolean hideTooltip = buffer.readBoolean();
            final IntSortedSet hiddenComponents = readHiddenComponents(buffer);
            return new TooltipDisplay(splitLines, hideTooltip, hiddenComponents);
        }

        @Override
        public void write(final ByteBuf buffer, final TooltipDisplay value) {
            buffer.writeBoolean(value.splitLines());
            buffer.writeBoolean(value.hideTooltip());
            writeHiddenComponents(buffer, value.hiddenComponents());
        }

        @Override
        public void write(final Ops ops, final TooltipDisplay value) {
            final Key[] hiddenComponents = value.hiddenComponents.intStream().mapToObj(id -> ops.context().registryAccess().dataComponentType(id)).toArray(Key[]::new);
            ops.writeMap(map -> map
                .writeOptional("split_lines", Types.BOOLEAN, value.splitLines, true)
                .writeOptional("hide_tooltip", Types.BOOLEAN, value.hideTooltip, false)
                .writeOptional("hidden_components", Types.IDENTIFIER_ARRAY, hiddenComponents, new Key[0]));
        }
    };

    private static IntSortedSet readHiddenComponents(final ByteBuf buffer) {
        final int size = Limit.max(Types.VAR_INT.readPrimitive(buffer), 256);
        final IntSortedSet hiddenComponents = new IntLinkedOpenHashSet(size);
        for (int i = 0; i < size; i++) {
            hiddenComponents.add(Types.VAR_INT.readPrimitive(buffer));
        }
        return hiddenComponents;
    }

    private static void writeHiddenComponents(final ByteBuf buffer, final IntSortedSet hiddenComponents) {
        Types.VAR_INT.writePrimitive(buffer, hiddenComponents.size());
        for (final int hiddenComponent : hiddenComponents) {
            Types.VAR_INT.writePrimitive(buffer, hiddenComponent);
        }
    }

    @Override
    public TooltipDisplay rewrite(final UserConnection connection, final Protocol<?, ?, ?, ?> protocol, final boolean clientbound) {
        if (hiddenComponents.isEmpty() || !hasChangedIds(protocol, clientbound)) {
            return this;
        }

        final IntSortedSet newHiddenComponents = new IntLinkedOpenHashSet(hiddenComponents.size());
        for (final int hiddenComponent : hiddenComponents) {
            final int mappedId = Rewritable.rewriteDataComponentType(protocol, clientbound, hiddenComponent);
            if (mappedId != -1) {
                newHiddenComponents.add(mappedId);
            }
        }
        return new TooltipDisplay(splitLines, hideTooltip, newHiddenComponents);
    }

    private boolean hasChangedIds(final Protocol<?, ?, ?, ?> protocol, final boolean clientbound) {
        for (final int hiddenComponent : hiddenComponents) {
            final int mappedId = Rewritable.rewriteDataComponentType(protocol, clientbound, hiddenComponent);
            if (mappedId == -1 || mappedId != hiddenComponent) {
                return true;
            }
        }
        return false;
    }
}
