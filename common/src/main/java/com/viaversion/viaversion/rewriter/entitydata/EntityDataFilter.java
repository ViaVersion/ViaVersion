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

package com.viaversion.viaversion.rewriter.entitydata;

import com.google.common.base.Preconditions;
import com.viaversion.viaversion.api.minecraft.entities.EntityType;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityDataType;
import com.viaversion.viaversion.api.minecraft.entitydata.types.AbstractEntityDataTypes;
import com.viaversion.viaversion.rewriter.EntityRewriter;
import it.unimi.dsi.fastutil.ints.Int2ObjectFunction;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntArraySet;
import it.unimi.dsi.fastutil.ints.IntComparators;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.Objects;
import org.checkerframework.checker.nullness.qual.Nullable;

public record EntityDataFilter(@Nullable EntityType type, boolean filterFamily,
                               @Nullable EntityDataType dataType, int index, EntityDataHandler handler) {

    public EntityDataFilter {
        Preconditions.checkNotNull(handler, "EntityDataHandler cannot be null");
    }

    public EntityDataFilter(final EntityDataHandler handler) {
        this(null, true, null, -1, handler);
    }

    /**
     * Returns the entity data index to filter, or -1.
     *
     * @return entity data index, or -1 if unset
     */
    public int index() {
        return index;
    }

    /**
     * Returns the filtered entity type if present.
     *
     * @return filtered entity type if present
     */
    public @Nullable EntityType type() {
        return type;
    }

    /**
     * Returns the entity data type to filter, or null.
     *
     * @return the entity data type to filter, or null if unset
     */
    public @Nullable EntityDataType dataType() {
        return dataType;
    }

    /**
     * Returns the entity data handler.
     *
     * @return entity data handler
     */
    public EntityDataHandler handler() {
        return handler;
    }

    /**
     * Returns whether entity parent types should be checked against as well.
     *
     * @return whether entity parent types should be checked against
     */
    public boolean filterFamily() {
        return filterFamily;
    }

    /**
     * Returns whether if the entity data should be handled by this filter.
     *
     * @param type       entity type
     * @param entityData entityData
     * @return whether the data should be filtered
     */
    public boolean isFiltered(@Nullable EntityType type, EntityData entityData) {
        return isFilteredData(entityData) && isFilteredType(type);
    }

    /**
     * Returns whether entity data of the given entity type can be handled by this filter.
     *
     * @param type entity type, or null if untracked
     * @return whether the entity type is filtered
     */
    public boolean isFilteredType(@Nullable EntityType type) {
        // Check if the filter has no entity type or the type is equal to or part of the filtered parent type
        return this.type == null || matchesType(type);
    }

    /**
     * Returns whether the entity data should be handled by this filter, without checking the entity type.
     *
     * @param entityData entity data
     * @return whether the data's index and type are filtered
     */
    public boolean isFilteredData(EntityData entityData) {
        // Check if no specific index is filtered or the indexes are equal, same for the data type
        return (this.index == -1 || entityData.id() == this.index)
            && (this.dataType == null || entityData.dataType() == this.dataType);
    }

    private boolean matchesType(EntityType type) {
        if (type == null) {
            return false;
        }
        return this.filterFamily ? type.isOrHasParent(this.type) : this.type == type;
    }

    @Override
    public boolean equals(final Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        EntityDataFilter that = (EntityDataFilter) o;
        if (index != that.index) return false;
        if (filterFamily != that.filterFamily) return false;
        if (!handler.equals(that.handler)) return false;
        if (!Objects.equals(dataType, that.dataType)) return false;
        return Objects.equals(type, that.type);
    }

    @Override
    public int hashCode() {
        int result = handler.hashCode();
        result = 31 * result + (type != null ? type.hashCode() : 0);
        result = 31 * result + (dataType != null ? dataType.hashCode() : 0);
        result = 31 * result + index;
        result = 31 * result + (filterFamily ? 1 : 0);
        return result;
    }

    @Override
    public String toString() {
        return "EntityDataFilter{" +
            "type=" + type +
            ", filterFamily=" + filterFamily +
            ", dataType=" + dataType +
            ", index=" + index +
            ", handler=" + handler +
            '}';
    }

    public static final class Builder {
        private final EntityRewriter<?, ?> rewriter;
        private EntityType type;
        private EntityDataType dataType;
        private int index = -1;
        private boolean filterFamily;
        private EntityDataHandler handler;

        public Builder(EntityRewriter<?, ?> rewriter) {
            this.rewriter = rewriter;
        }

        public Builder dataType(EntityDataType dataType) {
            Preconditions.checkArgument(this.dataType == null);
            this.dataType = dataType;
            return this;
        }

        /**
         * Sets the type to filter, including subtypes.
         * <p>
         * You should always register a type when accessing specific indexes,
         * even if it is the base entity type, to avoid entity data from unregistered
         * entities causing issues.
         *
         * @param type entity type to filter
         * @return this builder
         */
        public Builder type(EntityType type) {
            Preconditions.checkArgument(this.type == null);
            this.type = type;
            this.filterFamily = true;
            return this;
        }

        /**
         * Sets the type to filter, not including subtypes.
         * <p>
         * You should always register a type when accessing specific indexes,
         * even if it is the base entity type, to avoid entity data from unregistered
         * entities causing issues.
         *
         * @param type exact entity type to filter
         * @return this builder
         */
        public Builder exactType(EntityType type) {
            Preconditions.checkArgument(this.type == null);
            this.type = type;
            this.filterFamily = false;
            return this;
        }

        public Builder index(int index) {
            Preconditions.checkArgument(this.index == -1);
            this.index = index;
            return this;
        }

        public Builder handlerNoRegister(EntityDataHandler handler) {
            Preconditions.checkArgument(this.handler == null);
            this.handler = handler;
            return this;
        }

        /**
         * Sets the entity data handler and registers the entity data filter.
         * Should always be called last.
         *
         * @param handler entity data handler
         * @throws IllegalArgumentException if a handler has already been set
         */
        public void handler(EntityDataHandler handler) {
            Preconditions.checkArgument(this.handler == null);
            this.handler = handler;
            register();
        }

        // Mainly for pre-1.20.5 use
        public void mapDataType(Int2ObjectFunction<EntityDataType> updateFunction) {
            handler((event, data) -> {
                EntityDataType mappedType = updateFunction.apply(data.dataType().typeId());
                if (mappedType != null) {
                    data.setDataType(mappedType);
                } else {
                    event.cancel();
                }
            });
        }

        /**
         * Sets a handler to remove entity data at the given index without affecting any other indexes and registers the filter.
         * Should always be called last.
         *
         * @param index index to cancel
         */
        public void cancel(int index) {
            this.index = index;
            handler((event, data) -> event.cancel());
        }

        /**
         * Sets a handler to change the index. Does not do any other transformation or shifting and registers the filter.
         * Should always be called last.
         *
         * @param newIndex new index
         * @throws IllegalArgumentException if no index has been set yet
         */
        public void toIndex(int newIndex) {
            Preconditions.checkArgument(this.index != -1);
            handler((event, data) -> event.setIndex(newIndex));
        }

        /**
         * Sets a handler incrementing every index above the given one and registers the filter.
         * Should always be called last.
         *
         * @param index index to pad
         * @throws IllegalArgumentException if the index has already been set
         */
        public void addIndex(int index) {
            Preconditions.checkArgument(this.index == -1);
            handler((event, data) -> {
                if (event.index() >= index) {
                    event.setIndex(event.index() + 1);
                }
            });
        }

        /**
         * Sets a handler to remove entity data at the given index, decrementing every index above it and registers the filter.
         * Should always be called last.
         *
         * @param index index to remove
         * @throws IllegalArgumentException if the index has already been set
         */
        public void removeIndex(int index) {
            Preconditions.checkArgument(this.index == -1);
            handler((event, data) -> {
                int dataIndex = event.index();
                if (dataIndex == index) {
                    event.cancel();
                } else if (dataIndex > index) {
                    event.setIndex(dataIndex - 1);
                }
            });
        }

        /**
         * Creates and registers the created EntityDataFilter in the linked {@link EntityRewriter} instance.
         */
        public void register() {
            rewriter.registerFilter(build());
        }

        /**
         * Returns a new entity data filter without registering it.
         *
         * @return created data filter
         */
        public EntityDataFilter build() {
            Preconditions.checkNotNull(handler, "EntityDataHandler cannot be null");
            return new EntityDataFilter(type, filterFamily, dataType, index, handler);
        }
    }

    public static final class DataTypeMapper {
        private final IntList addedTypeIds = new IntArrayList();
        private final IntList removedTypeIds = new IntArrayList();
        private final IntSet skippedTypeIds = new IntArraySet();
        private final EntityRewriter<?, ?> rewriter;
        private final AbstractEntityDataTypes mappedDataTypes;

        public DataTypeMapper(final EntityRewriter<?, ?> rewriter) {
            this.rewriter = rewriter;
            this.mappedDataTypes = rewriter.protocol().mappedTypes().entityDataTypes();
        }

        /**
         * Marks a mapped entity data type as added.
         *
         * @param dataType added mapped entity data type
         * @return self
         */
        public DataTypeMapper added(final EntityDataType dataType) {
            Preconditions.checkArgument(dataType.getClass() == mappedDataTypes.getDataTypeClass());
            this.addedTypeIds.add(dataType.typeId());
            return this;
        }

        /**
         * Marks an unmapped entity data type as removed.
         * <p>
         * Matching unmapped types are left untouched for the regular handlers to process and must be canceled or updated manually.
         *
         * @param dataType removed unmapped entity data type
         * @return self
         */
        public DataTypeMapper removed(final EntityDataType dataType) {
            Preconditions.checkArgument(dataType.getClass() == rewriter.protocol().types().entityDataTypes().getDataTypeClass());
            this.removedTypeIds.add(dataType.typeId());
            return this;
        }

        /**
         * Skips automatic remapping for an unmapped entity data type so another handler can process it later.
         *
         * @param dataType unmapped entity data type to leave untouched
         * @return self
         */
        public DataTypeMapper skip(final EntityDataType dataType) {
            Preconditions.checkArgument(dataType.getClass() == rewriter.protocol().types().entityDataTypes().getDataTypeClass());
            this.skippedTypeIds.add(dataType.typeId());
            return this;
        }

        public void register() {
            if (addedTypeIds.isEmpty() && removedTypeIds.isEmpty() && skippedTypeIds.isEmpty()) {
                // Simple handler
                rewriter.filter().handler((event, data) -> {
                    final EntityDataType dataType = mappedDataTypes.byId(data.dataType().typeId());
                    data.setDataType(dataType);
                });
                return;
            }

            this.addedTypeIds.sort(IntComparators.NATURAL_COMPARATOR);
            this.removedTypeIds.sort(IntComparators.OPPOSITE_COMPARATOR);

            rewriter.registerFilter(new EntityDataFilter((event, data) -> {
                // Do not cancel removed elements yet so that filters can handle them (unless something sent an invalid packet for untracked entities)
                final EntityDataType mappedType = mappedType(data.dataType());
                if (mappedType != null) {
                    data.setDataType(mappedType);
                } else if (event.entityType() == null) {
                    event.cancel();
                }
            }));
        }

        private @Nullable EntityDataType mappedType(final EntityDataType dataType) {
            if (skippedTypeIds.contains(dataType.typeId()) || shouldCancel(dataType)) {
                return null;
            }

            final int mappedId = mappedTypeId(dataType.typeId());
            return mappedDataTypes.byId(mappedId);
        }

        private boolean shouldCancel(final EntityDataType dataType) {
            return !removedTypeIds.isEmpty() && removedTypeIds.contains(dataType.typeId());
        }

        private int mappedTypeId(int typeId) {
            // Starts with the highest removed
            for (final int removedTypeId : removedTypeIds) {
                if (typeId > removedTypeId) {
                    typeId--;
                }
            }
            // Starts with the first added
            for (final int addedTypeId : addedTypeIds) {
                if (typeId >= addedTypeId) {
                    typeId++;
                }
            }
            return typeId;
        }
    }
}
