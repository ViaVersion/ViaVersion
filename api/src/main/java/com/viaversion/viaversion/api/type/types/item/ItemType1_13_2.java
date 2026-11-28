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
package com.viaversion.viaversion.api.type.types.item;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.minecraft.item.DataItem;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.ByteBuf;
import org.checkerframework.checker.nullness.qual.Nullable;

public class ItemType1_13_2 extends Type<Item> {
    private final Type<CompoundTag> tagType;

    public ItemType1_13_2() {
        this(Types.NAMED_COMPOUND_TAG);
    }

    protected ItemType1_13_2(final Type<CompoundTag> tagType) {
        super(Item.class);
        this.tagType = tagType;
    }

    @Override
    public @Nullable Item read(final ByteBuf buffer) {
        if (!buffer.readBoolean()) {
            return null;
        }

        final Item item = new DataItem();
        item.setIdentifier(Types.VAR_INT.readPrimitive(buffer));
        item.setAmount(buffer.readByte());
        item.setTag(tagType.read(buffer));
        return item;
    }

    @Override
    public void write(final ByteBuf buffer, @Nullable final Item object) {
        if (object == null) {
            buffer.writeBoolean(false);
        } else {
            buffer.writeBoolean(true);
            Types.VAR_INT.writePrimitive(buffer, object.identifier());
            buffer.writeByte(object.amount());
            tagType.write(buffer, object.tag());
        }
    }
}
