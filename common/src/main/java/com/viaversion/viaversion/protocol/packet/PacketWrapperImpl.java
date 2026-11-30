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
package com.viaversion.viaversion.protocol.packet;

import com.google.common.base.Preconditions;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.connection.ProtocolInfo;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.protocol.Protocol;
import com.viaversion.viaversion.api.protocol.packet.Direction;
import com.viaversion.viaversion.api.protocol.packet.PacketType;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandler;
import com.viaversion.viaversion.api.type.Type;
import com.viaversion.viaversion.api.type.TypeConverter;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.CancelException;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.util.ArrayUtil;
import com.viaversion.viaversion.util.PipelineUtil;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelFuture;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.checkerframework.checker.nullness.qual.Nullable;

public class PacketWrapperImpl implements PacketWrapper {
    // Interleaved [type0, value0, type1, value1, ...] storage; 12 slots = 6 entries (64 bytes on compressed-oops JVMs)
    private static final int INITIAL_SLOTS = 12;
    private static final Object[] EMPTY_ENTRIES = new Object[0];

    private final @Nullable ByteBuf inputBuffer;
    private final UserConnection userConnection;
    private Object @Nullable [] readEntries;
    private int readHead;
    private int readTail;
    private Object @Nullable [] writeEntries;
    private int writeSize;
    private boolean send = true;
    /**
     * Only non-null if specifically set and gotten before packet transformation
     */
    private @Nullable PacketType packetType;
    /**
     * Makes passthrough act as a read, and write no-ops. Only use this if really necessary for avoiding large amounts of code duplication.
     */
    private boolean allActionsRead;
    private int id;

    public PacketWrapperImpl(int packetId, @Nullable ByteBuf inputBuffer, UserConnection userConnection) {
        this.id = packetId;
        this.inputBuffer = inputBuffer;
        this.userConnection = userConnection;
    }

    public PacketWrapperImpl(@Nullable PacketType packetType, @Nullable ByteBuf inputBuffer, UserConnection userConnection) {
        this.packetType = packetType;
        this.id = packetType != null ? packetType.getId() : -1;
        this.inputBuffer = inputBuffer;
        this.userConnection = userConnection;
    }

    private void ensureWriteCapacity(final int needed) {
        if (writeEntries == null) {
            int cap = INITIAL_SLOTS;
            while (cap < needed) {
                cap <<= 1;
            }
            writeEntries = new Object[cap];
        } else if (needed > writeEntries.length) {
            int cap = writeEntries.length << 1;
            while (cap < needed) {
                cap <<= 1;
            }
            writeEntries = Arrays.copyOf(writeEntries, cap);
        }
    }

    private void appendWrite(final Type<?> type, @Nullable final Object value) {
        if (allActionsRead) {
            return;
        }
        if (writeEntries == null) {
            writeEntries = new Object[INITIAL_SLOTS];
        } else if (writeSize == writeEntries.length) {
            writeEntries = Arrays.copyOf(writeEntries, writeEntries.length << 1);
        }
        writeEntries[writeSize] = type;
        writeEntries[writeSize + 1] = value;
        writeSize += 2;
    }

    private void prependToRead(final Object[] src, final int srcPos, final int slots) {
        final int rem = readTail - readHead;
        if (readEntries != null && readHead >= slots) {
            final int dest = readHead - slots;
            System.arraycopy(src, srcPos, readEntries, dest, slots);
            readHead = dest;
            return;
        }
        final int needed = slots + rem;
        if (readEntries != null && readEntries.length >= needed) {
            if (rem > 0) {
                System.arraycopy(readEntries, readHead, readEntries, slots, rem);
            }
            if (readTail > needed) {
                Arrays.fill(readEntries, needed, readTail, null);
            }
            System.arraycopy(src, srcPos, readEntries, 0, slots);
            readHead = 0;
            readTail = needed;
            return;
        }
        int cap = INITIAL_SLOTS;
        while (cap < needed) {
            cap <<= 1;
        }
        final Object[] grown = new Object[cap];
        System.arraycopy(src, srcPos, grown, 0, slots);
        if (rem > 0) {
            System.arraycopy(readEntries, readHead, grown, slots, rem);
        }
        readEntries = grown;
        readHead = 0;
        readTail = needed;
    }

    private void drainReadToWrite() {
        final int rem = readTail - readHead;
        if (rem <= 0) {
            return;
        }
        if (writeSize == 0) {
            if (readHead > 0) {
                System.arraycopy(readEntries, readHead, readEntries, 0, rem);
                Arrays.fill(readEntries, rem, readTail, null);
            }
            final Object[] tmp = writeEntries;
            writeEntries = readEntries;
            writeSize = rem;
            readEntries = tmp;
            readHead = 0;
            readTail = 0;
            return;
        }
        ensureWriteCapacity(writeSize + rem);
        System.arraycopy(readEntries, readHead, writeEntries, writeSize, rem);
        Arrays.fill(readEntries, readHead, readTail, null);
        writeSize += rem;
        readHead = 0;
        readTail = 0;
    }

    @Override
    public <T> T get(Type<T> type, int index) throws InformativeException {
        int currentIndex = 0;
        for (int i = 0; i < writeSize; i += 2) {
            if (writeEntries[i] != type) {
                continue;
            }
            if (currentIndex == index) {
                //noinspection unchecked
                return (T) writeEntries[i + 1];
            }
            currentIndex++;
        }
        throw createInformativeException(new ArrayIndexOutOfBoundsException("Could not find type " + type.getTypeName() + " at " + index), type, index);
    }

    @Override
    public boolean is(Type type, int index) {
        int currentIndex = 0;
        for (int i = 0; i < writeSize; i += 2) {
            if (writeEntries[i] != type) {
                continue;
            }
            if (currentIndex == index) {
                return true;
            }
            currentIndex++;
        }
        return false;
    }

    @Override
    public boolean isReadable(Type type, int index) {
        int currentIndex = 0;
        final Class<?> baseClass = type.getBaseClass();
        for (int i = readHead; i < readTail; i += 2) {
            if (((Type<?>) readEntries[i]).getBaseClass() != baseClass) {
                continue;
            }
            if (currentIndex == index) {
                return true;
            }
            currentIndex++;
        }
        return false;
    }

    @Override
    public <T> void set(Type<T> type, int index, @Nullable T value) throws InformativeException {
        int currentIndex = 0;
        for (int i = 0; i < writeSize; i += 2) {
            if (writeEntries[i] != type) {
                continue;
            }
            if (currentIndex == index) {
                writeEntries[i + 1] = value;
                return;
            }
            currentIndex++;
        }
        throw createInformativeException(new ArrayIndexOutOfBoundsException("Could not find type " + type.getTypeName() + " at " + index), type, index);
    }

    @Override
    public <T> T read(Type<T> type) {
        if (readHead == readTail) {
            return readFromBuffer(type);
        }
        final int idx = readHead;
        final Type<?> readType = (Type<?>) readEntries[idx];
        final Object value = readEntries[idx + 1];
        readEntries[idx] = null;
        readEntries[idx + 1] = null;
        readHead = idx + 2;
        if (readType == type
            || (type.getBaseClass() == readType.getBaseClass()
            && type.getOutputClass() == readType.getOutputClass())) {
            //noinspection unchecked
            return (T) value;
        }
        throw createInformativeException(new IOException("Unable to read type " + type.getTypeName() + ", found " + readType.getTypeName()), type, (readTail - readHead) >>> 1);
    }

    private <T> T readFromBuffer(Type<T> type) {
        Preconditions.checkNotNull(inputBuffer, "This packet does not have an input buffer.");
        try {
            return type.read(inputBuffer);
        } catch (Exception e) {
            throw createInformativeException(e, type, (writeSize >>> 1) + 1);
        }
    }

    @Override
    public <T> void write(Type<T> type, T value) {
        appendWrite(type, value);
    }

    /**
     * Returns the value if already matching, else the converted value or possibly unmatched value.
     *
     * @param expectedType expected type
     * @param value        value
     * @return value if already matching, else the converted value or possibly unmatched value
     */
    private <T> @Nullable T attemptTransform(Type<T> expectedType, @Nullable Object value) {
        if (value != null && !expectedType.getOutputClass().isAssignableFrom(value.getClass())) {
            // Attempt conversion
            if (expectedType instanceof TypeConverter<?>) {
                //noinspection unchecked
                return ((TypeConverter<T>) expectedType).from(value);
            }

            Via.getPlatform().getLogger().warning("Possible type mismatch: " + value.getClass().getName() + " -> " + expectedType.getOutputClass());
        }
        //noinspection unchecked
        return (T) value;
    }

    @Override
    public <T> T passthrough(Type<T> type) throws InformativeException {
        if (readHead == readTail) {
            final T value = readFromBuffer(type);
            appendWrite(type, value);
            return value;
        }
        final int idx = readHead;
        final Type<?> readType = (Type<?>) readEntries[idx];
        final Object value = readEntries[idx + 1];
        readEntries[idx] = null;
        readEntries[idx + 1] = null;
        readHead = idx + 2;
        if (readType == type
            || (type.getBaseClass() == readType.getBaseClass()
            && type.getOutputClass() == readType.getOutputClass())) {
            appendWrite(readType, value);
            //noinspection unchecked
            return (T) value;
        }
        throw createInformativeException(new IOException("Unable to read type " + type.getTypeName() + ", found " + readType.getTypeName()), type, (readTail - readHead) >>> 1);
    }

    @Override
    public <T> T passthroughAndMap(Type<?> type, Type<T> mappedType) throws InformativeException {
        if (type == mappedType) {
            return passthrough(mappedType);
        }

        final Object value = read(type);
        final T mappedValue = attemptTransform(mappedType, value);
        write(mappedType, mappedValue);
        return mappedValue;
    }

    @Override
    public void passthroughAll() throws InformativeException {
        // Copy previous objects
        drainReadToWrite();
        // If the buffer has readable bytes, copy them.
        if (inputBuffer != null && inputBuffer.isReadable()) {
            passthrough(Types.REMAINING_BYTES);
        }
    }

    @Override
    public void writeToBuffer(ByteBuf buffer) throws InformativeException {
        writeProcessedValues(buffer);
        if (inputBuffer != null) {
            buffer.writeBytes(inputBuffer);
        }
    }

    public boolean areStoredPacketValuesEmpty() {
        // Check for read/added packet values, not the input buffer
        return writeSize == 0 && readHead == readTail;
    }

    public void writeProcessedValues(ByteBuf buffer) throws InformativeException {
        if (id != -1) {
            Types.VAR_INT.writePrimitive(buffer, id);
        }
        drainReadToWrite();

        for (int i = 0; i < writeSize; i += 2) {
            //noinspection unchecked
            final Type<Object> type = (Type<Object>) writeEntries[i];
            try {
                type.write(buffer, writeEntries[i + 1]);
            } catch (final Exception e) {
                throw createInformativeException(e, type, i >>> 1);
            }
        }
    }

    private InformativeException createInformativeException(final Exception cause, final Type<?> type, final int index) {
        final ProtocolInfo protocolInfo = this.user().getProtocolInfo();
        final Object[] snapshot = writeSize > 0 ? Arrays.copyOf(writeEntries, writeSize) : EMPTY_ENTRIES;
        return new InformativeException(cause)
            .set("Packet Type", this.packetType)
            .set("Client Protocol", protocolInfo.protocolVersion().getName())
            .set("Server Protocol", protocolInfo.serverProtocolVersion().getName())
            .set("Index", index)
            .set("Type", type.getTypeName())
            .set("Data", new PacketValuesSummary(snapshot))
            .set("Packet ID", this.id);
    }

    @Override
    public void clearInputBuffer() {
        if (inputBuffer != null) {
            inputBuffer.clear();
        }
        if (readHead < readTail) {
            Arrays.fill(readEntries, readHead, readTail, null);
            readHead = 0;
            readTail = 0;
        }
    }

    @Override
    public void clearPacket() {
        clearInputBuffer();
        if (writeSize > 0) {
            Arrays.fill(writeEntries, 0, writeSize, null);
            writeSize = 0;
        }
    }

    @Override
    public void send(Class<? extends Protocol> protocol, boolean skipCurrentPipeline) throws InformativeException {
        send0(protocol, skipCurrentPipeline, true);
    }

    @Override
    public void scheduleSend(Class<? extends Protocol> protocol, boolean skipCurrentPipeline) throws InformativeException {
        send0(protocol, skipCurrentPipeline, false);
    }

    private void send0(Class<? extends Protocol> protocol, boolean skipCurrentPipeline, boolean currentThread) throws InformativeException {
        if (isCancelled()) {
            return;
        }

        final UserConnection connection = user();
        if (currentThread) {
            sendNow(protocol, skipCurrentPipeline);
        } else {
            connection.getChannel().eventLoop().execute(() -> sendNow(protocol, skipCurrentPipeline));
        }
    }

    private void sendNow(final Class<? extends Protocol> protocol, final boolean skipCurrentPipeline) throws InformativeException {
        try {
            final ByteBuf output = constructPacket(protocol, skipCurrentPipeline, Direction.CLIENTBOUND);
            user().sendRawPacket(output);
        } catch (InformativeException e) {
            throw e;
        } catch (CancelException ignored) {
        } catch (Exception e) {
            if (!PipelineUtil.containsCause(e, CancelException.class)) {
                throw new InformativeException(e);
            }
        }
    }

    /**
     * Let the packet go through the protocol pipes and write it to ByteBuf
     *
     * @param protocolClass       protocol class to send the packet from, or null to go through the full pipeline
     * @param skipCurrentPipeline whether to start from the next protocol in the pipeline, or the provided one
     * @return created packet buffer
     */
    private ByteBuf constructPacket(@Nullable Class<? extends Protocol> protocolClass, boolean skipCurrentPipeline, Direction direction) throws InformativeException, CancelException {
        resetReader(); // Reset reader before we start

        final ProtocolInfo protocolInfo = user().getProtocolInfo();
        final List<Protocol> protocols = protocolInfo.getPipeline().pipes(protocolClass, skipCurrentPipeline, direction);
        // Use the packet's own state if known to avoid issues with stale tracked connection state
        // (e.g. a previous protocol in the pipeline already having changed serverState to PLAY while still processing FINISH_CONFIGURATION)
        final State state = this.packetType != null ? this.packetType.state() : protocolInfo.getState(direction);
        apply(direction, state, protocols);
        final ByteBuf output = allocateOutputBuffer();
        try {
            writeToBuffer(output);
            return output.retain();
        } finally {
            output.release();
        }
    }

    @Override
    public ChannelFuture sendFuture(Class<? extends Protocol> protocolClass) throws InformativeException {
        if (!isCancelled()) {
            final ByteBuf output;
            try {
                output = constructPacket(protocolClass, true, Direction.CLIENTBOUND);
            } catch (final CancelException e) {
                return user().getChannel().newFailedFuture(new RuntimeException("Cancelled packet"));
            }
            return user().sendRawPacketFuture(output);
        }
        return cancelledFuture();
    }

    @Override
    public void sendRaw() throws InformativeException {
        sendRaw(true);
    }

    @Override
    public ChannelFuture sendFutureRaw() throws InformativeException {
        if (isCancelled()) {
            return cancelledFuture();
        }

        ByteBuf output = allocateOutputBuffer();
        try {
            writeToBuffer(output);
            return user().sendRawPacketFuture(output.retain());
        } finally {
            output.release();
        }
    }

    @Override
    public void scheduleSendRaw() throws InformativeException {
        sendRaw(false);
    }

    private void sendRaw(boolean currentThread) throws InformativeException {
        if (isCancelled()) {
            return;
        }

        ByteBuf output = allocateOutputBuffer();
        try {
            writeToBuffer(output);
            if (currentThread) {
                user().sendRawPacket(output.retain());
            } else {
                user().scheduleSendRawPacket(output.retain());
            }
        } finally {
            output.release();
        }
    }

    private ByteBuf allocateOutputBuffer() {
        if (inputBuffer == null) {
            return user().getChannel().alloc().buffer();
        }
        // May have already been partially or fully read
        return inputBuffer.alloc().buffer(Math.max(inputBuffer.readableBytes(), 256));
    }

    private ChannelFuture cancelledFuture() {
        return user().getChannel().newFailedFuture(new RuntimeException("Tried to send cancelled packet"));
    }

    @Override
    public PacketWrapperImpl create(int packetId) {
        return new PacketWrapperImpl(packetId, null, user());
    }

    @Override
    public PacketWrapperImpl create(int packetId, PacketHandler handler) throws InformativeException {
        PacketWrapperImpl wrapper = create(packetId);
        handler.handle(wrapper);
        return wrapper;
    }

    @Override
    public PacketWrapperImpl create(final PacketType packetType) {
        return new PacketWrapperImpl(packetType, null, user());
    }

    @Override
    public PacketWrapperImpl create(final PacketType packetType, final PacketHandler handler) throws InformativeException {
        PacketWrapperImpl wrapper = create(packetType);
        handler.handle(wrapper);
        return wrapper;
    }

    @Override
    public void apply(Direction direction, State state, List<Protocol> pipeline) throws InformativeException, CancelException {
        // Indexed loop to allow additions to the tail
        for (int i = 0, size = pipeline.size(); i < size; i++) {
            Protocol<?, ?, ?, ?> protocol = pipeline.get(i);
            protocol.transform(direction, state, this);
            resetReader();
            if (this.packetType != null) {
                state = this.packetType.state();
            }
        }
    }

    @Override
    public boolean isCancelled() {
        return !this.send;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.send = !cancel;
    }

    @Override
    public UserConnection user() {
        return this.userConnection;
    }

    @Override
    public void resetReader() {
        if (writeSize == 0) {
            return;
        }
        if (readHead == readTail) {
            // O(1) zero-copy swap between write and read buffers when all previous values were consumed
            final Object[] tmp = readEntries;
            readEntries = writeEntries;
            readHead = 0;
            readTail = writeSize;
            writeEntries = tmp;
            writeSize = 0;
            return;
        }
        // Move all packet values before any remaining unread values for the next protocol
        prependToRead(writeEntries, 0, writeSize);
        Arrays.fill(writeEntries, 0, writeSize, null);
        writeSize = 0;
    }

    @Override
    public void rewindReader(final int values) {
        if (allActionsRead) {
            return;
        }

        final int count = writeSize >>> 1;
        Preconditions.checkArgument(values <= count, "Tried resetting more values than there are readable values");
        if (values <= 0) {
            return;
        }
        final int slots = values << 1;
        final int start = writeSize - slots;
        prependToRead(writeEntries, start, slots);
        Arrays.fill(writeEntries, start, writeSize, null);
        writeSize = start;
    }

    @Override
    public void sendToServerRaw() throws InformativeException {
        sendToServerRaw(true);
    }

    @Override
    public void scheduleSendToServerRaw() throws InformativeException {
        sendToServerRaw(false);
    }

    private void sendToServerRaw(boolean currentThread) throws InformativeException {
        if (isCancelled()) {
            return;
        }

        ByteBuf output = allocateOutputBuffer();
        try {
            writeToBuffer(output);
            if (currentThread) {
                user().sendRawPacketToServer(output.retain());
            } else {
                user().scheduleSendRawPacketToServer(output.retain());
            }
        } finally {
            output.release();
        }
    }

    @Override
    public void sendToServer(Class<? extends Protocol> protocol, boolean skipCurrentPipeline) throws InformativeException {
        sendToServer0(protocol, skipCurrentPipeline, true);
    }

    @Override
    public void scheduleSendToServer(Class<? extends Protocol> protocol, boolean skipCurrentPipeline) throws InformativeException {
        sendToServer0(protocol, skipCurrentPipeline, false);
    }

    private void sendToServer0(Class<? extends Protocol> protocol, boolean skipCurrentPipeline, boolean currentThread) throws InformativeException {
        if (isCancelled()) {
            return;
        }

        final UserConnection connection = user();
        if (currentThread) {
            try {
                final ByteBuf output = constructPacket(protocol, skipCurrentPipeline, Direction.SERVERBOUND);
                connection.sendRawPacketToServer(output);
            } catch (InformativeException e) {
                throw e;
            } catch (CancelException ignored) {
            } catch (Exception e) {
                if (!PipelineUtil.containsCause(e, CancelException.class)) {
                    throw new InformativeException(e);
                }
            }
            return;
        }

        connection.getChannel().eventLoop().execute(() -> {
            try {
                final ByteBuf output = constructPacket(protocol, skipCurrentPipeline, Direction.SERVERBOUND);
                connection.sendRawPacketToServer(output);
            } catch (InformativeException e) {
                throw e;
            } catch (CancelException ignored) {
            } catch (Exception e) {
                if (!PipelineUtil.containsCause(e, CancelException.class)) {
                    throw new InformativeException(e);
                }
            }
        });
    }

    @Override
    public @Nullable PacketType getPacketType() {
        return packetType;
    }

    @Override
    public void setPacketType(PacketType packetType) {
        this.packetType = packetType;
        this.id = packetType != null ? packetType.getId() : -1;
    }

    @Override
    public int getId() {
        return id;
    }

    @Override
    @Deprecated
    public void setId(int id) {
        // Loses packet type info
        this.packetType = null;
        this.id = id;
    }

    public @Nullable ByteBuf getInputBuffer() {
        return inputBuffer;
    }

    public void setAllActionsRead(final boolean allActionsRead) {
        this.allActionsRead = allActionsRead;
    }

    @Override
    public void consumeReadsOnly(final Runnable runnable) {
        final boolean previous = this.allActionsRead;
        this.allActionsRead = true;
        try {
            runnable.run();
        } finally {
            this.allActionsRead = previous;
        }
    }

    private static String formatEntries(final Object @Nullable [] entries, final int from, final int to) {
        if (entries == null || from >= to) {
            return "[]";
        }
        final StringBuilder sb = new StringBuilder("[");
        for (int i = from; i < to; i += 2) {
            if (i > from) {
                sb.append(", ");
            }
            sb.append('{').append(entries[i]).append(": ").append(ArrayUtil.toString(entries[i + 1])).append('}');
        }
        return sb.append(']').toString();
    }

    @Override
    public String toString() {
        return "PacketWrapper{" +
            "type=" + packetType +
            ", id=" + id +
            ", values=" + formatEntries(writeEntries, 0, writeSize) +
            ", readable=" + formatEntries(readEntries, readHead, readTail) +
            '}';
    }

    private static final class PacketValuesSummary {
        private final Object[] entries;
        private @Nullable String s;

        private PacketValuesSummary(final Object[] entries) {
            this.entries = entries;
        }

        @Override
        public String toString() {
            if (this.s == null) {
                this.s = Via.getManager().isDebug()
                    ? formatEntries(entries, 0, entries.length)
                    : summarize();
            }
            return this.s;
        }

        private String summarize() {
            final int maxLength = Math.max(0, Via.getConfig().maxErrorLength());
            final StringBuilder builder = new StringBuilder("[");
            for (int i = 0; i < entries.length; i += 2) {
                if (builder.length() > 1) {
                    builder.append(", ");
                }
                builder.append('{').append(entries[i]).append(": ").append(stringToLog(entries[i + 1])).append('}');
                if (builder.length() >= maxLength) {
                    builder.setLength(maxLength);
                    return builder.append("...").toString();
                }
            }
            return builder.append(']').toString();
        }

        private static String stringToLog(@Nullable final Object value) {
            if (value == null || value instanceof Number || value instanceof Boolean || value instanceof Character
                || value instanceof CharSequence || value instanceof UUID || value instanceof Enum<?>) {
                return String.valueOf(value);
            } else if (value instanceof Item item) {
                return "Item{id=" + item.identifier() + ", amount=" + item.amount() + "}";
            }
            return "<" + value.getClass().getSimpleName() + ">";
        }
    }

    public static final class PacketValue<T> {
        private final Type<T> type;
        private T value;

        private PacketValue(final Type<T> type, @Nullable final T value) {
            this.type = type;
            this.value = value;
        }

        public Type<T> type() {
            return type;
        }

        public @Nullable Object value() {
            return value;
        }

        public void write(final ByteBuf buffer) throws Exception {
            type.write(buffer, value);
        }

        public void setValue(@Nullable final T value) {
            this.value = value;
        }

        @Override
        public boolean equals(final Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            final PacketValue<?> that = (PacketValue<?>) o;
            if (!type.equals(that.type)) return false;
            return Objects.equals(value, that.value);
        }

        @Override
        public int hashCode() {
            int result = type.hashCode();
            result = 31 * result + (value != null ? value.hashCode() : 0);
            return result;
        }

        @Override
        public String toString() {
            return "{" + type + ": " + ArrayUtil.toString(value) + "}";
        }
    }
}
