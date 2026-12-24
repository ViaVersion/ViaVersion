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
package com.viaversion.viaversion.api.type.types.misc;

import com.viaversion.viaversion.api.minecraft.RegistryKey;
import com.viaversion.viaversion.api.minecraft.codec.Ops;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.VarIntType;
import com.viaversion.viaversion.util.Key;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;

public final class RegistryValueType extends VarIntType implements RegistryKey {

    private final Key registry;
    private final Key[] keys;
    private final Object2IntMap<String> keyToId;

    public RegistryValueType(final Key registry, final String... keys) {
        this.registry = registry;
        this.keys = new Key[keys.length];
        this.keyToId = new Object2IntOpenHashMap<>(keys.length);
        this.keyToId.defaultReturnValue(-1);
        for (int i = 0; i < keys.length; i++) {
            this.keys[i] = Key.of(keys[i]);
            this.keyToId.put(this.keys[i].minimized(), i);
        }
    }

    @Override
    public void write(final Ops ops, final Integer value) {
        Types.IDENTIFIER.write(ops, keys[value]);
    }

    public Key[] keys() {
        return keys;
    }

    public Key byId(final int id) {
        return keys[id];
    }

    public int idFromKey(final String identifier) {
        return keyToId.getInt(Key.stripMinecraftNamespace(identifier));
    }

    @Override
    public Key registry() {
        return registry;
    }
}
