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
package com.viaversion.viaversion.util;

import com.google.common.base.Preconditions;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.data.FullMappings;
import com.viaversion.viaversion.api.minecraft.entities.EntityType;
import com.viaversion.viaversion.api.minecraft.entities.ObjectType;
import com.viaversion.viaversion.api.protocol.Protocol;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.checkerframework.checker.nullness.qual.Nullable;

public final class EntityTypeUtil {

    private static final EntityType[] EMPTY_ARRAY = new EntityType[0];

    /**
     * Returns an ordered array with each index representing the actual entity id.
     *
     * @param values entity types
     * @return ordered array with each index representing the actual entity id
     */
    public static EntityType[] toOrderedArray(final EntityType[] values) {
        final List<EntityType> types = new ArrayList<>();
        for (final EntityType type : values) {
            if (type.getId() != -1) {
                types.add(type);
            }
        }

        types.sort(Comparator.comparingInt(EntityType::getId));
        return types.toArray(EMPTY_ARRAY);
    }

    /**
     * Sets entity type ids based on the protocol's mapping data and fills the given typesToFill array with the index corresponding to the id.
     *
     * @param values      full enum values
     * @param typesToFill yet unfilled array to be filled with types ordered by id
     * @param protocol    protocol to get entity types from
     * @param idSetter    function to set the internal entity id
     * @param <T>         entity type
     */
    public static <T extends EntityType> void initialize(final T[] values, final EntityType[] typesToFill, final Protocol<?, ?, ?, ?> protocol, final EntityIdSetter<T> idSetter) {
        final FullMappings mappings = protocol.getMappingData().getEntityMappings();
        for (final T type : values) {
            if (type.isAbstractType()) {
                continue;
            }

            final int id = mappings.mappedId(type.identifier());
            Preconditions.checkArgument(id != -1, "Entity type %s has no id", type.identifier());
            Preconditions.checkArgument(id < typesToFill.length, "Types array too small (missing enum entry?). Tried setting id %s into array of size %s", id, typesToFill.length);
            idSetter.setId(type, id);
            typesToFill[id] = type;
        }

        if (typesToFill.length != mappings.mappedSize()) {
            throw new IllegalArgumentException("typesToFill length doesn't match the amount of entity types: " + typesToFill.length + " != " + mappings.size());
        }
    }

    public static EntityType[] createSizedArray(final EntityType[] values) {
        int count = 0;
        for (final EntityType type : values) {
            if (!type.isAbstractType()) {
                count++;
            }
        }
        return new EntityType[count];
    }

    /**
     * Returns the entity type from id, or the given fallback if out of bounds.
     *
     * @param values   sorted entity type array
     * @param typeId   entity type id
     * @param fallback fallback/base entity type
     * @return entity type from id
     */
    public static EntityType getTypeFromId(final EntityType[] values, final int typeId, final EntityType fallback) {
        final EntityType type;
        if (typeId < 0 || typeId >= values.length || (type = values[typeId]) == null) {
            Via.getPlatform().getLogger().severe("Could not find " + fallback.getClass().getSimpleName() + " type id " + typeId);
            return fallback;
        }
        return type;
    }

    /**
     * Returns the given id, throwing if the entity type's ids have not been initialized yet.
     *
     * @param type entity type
     * @param id   entity type id, -1 if not initialized
     * @return the given id
     * @throws IllegalStateException if the id has not been initialized
     */
    public static int checkInitialized(final EntityType type, final int id) {
        if (id == -1) {
            throw new IllegalStateException("Ids have not been initialized yet (type " + type.name() + ")");
        }
        return id;
    }

    /**
     * Returns a map of entity types by their hardcoded id, used by legacy entity types.
     *
     * @param values entity types
     * @param <T>    entity type
     * @return map of entity types by id
     */
    public static <T extends EntityType> Int2ObjectMap<T> createIdMap(final T[] values) {
        final Int2ObjectMap<T> types = new Int2ObjectOpenHashMap<>(values.length);
        for (final T type : values) {
            types.put(type.getId(), type);
        }
        return types;
    }

    /**
     * Returns the entity type by id from a map created by {@link #createIdMap(EntityType[])}.
     *
     * @param types map of entity types by id
     * @param id    entity type id
     * @param <T>   entity type
     * @return entity type, or null if not found or abstract
     */
    public static <T extends EntityType> @Nullable T findById(final Int2ObjectMap<T> types, final int id) {
        return id == -1 ? null : types.get(id);
    }

    /**
     * Returns a map of object types by their id and data, used by legacy object types.
     *
     * @param values object types
     * @param <T>    object type
     * @return map of object types by id and data
     */
    public static <T extends ObjectType> Int2ObjectMap<Int2ObjectMap<T>> createObjectTypeMap(final T[] values) {
        final Int2ObjectMap<Int2ObjectMap<T>> types = new Int2ObjectOpenHashMap<>();
        for (final T type : values) {
            types.computeIfAbsent(type.getId(), k -> new Int2ObjectOpenHashMap<>()).put(type.getData(), type);
        }
        return types;
    }

    /**
     * Returns the object type by id and data from a map created by {@link #createObjectTypeMap(ObjectType[])},
     * falling back to the object type with data 0 if there is none with the given data.
     *
     * @param types map of object types by id and data
     * @param id    object type id
     * @param data  object data
     * @param <T>   object type
     * @return object type, or null if not found
     */
    public static <T extends ObjectType> @Nullable T findObjectType(final Int2ObjectMap<Int2ObjectMap<T>> types, final int id, final int data) {
        final Int2ObjectMap<T> dataTypes = types.get(id);
        if (dataTypes == null) {
            return null;
        }

        final T type = dataTypes.get(data);
        return type != null ? type : dataTypes.get(0);
    }

    @FunctionalInterface
    public interface EntityIdSetter<T extends EntityType> {

        void setId(T entityType, int id);
    }
}
