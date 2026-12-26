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
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import java.io.IOException;
import java.nio.channels.ClosedChannelException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.checkerframework.checker.nullness.qual.Nullable;

public class PacketWrapperImpl implements PacketWrapper {
    private static final Object[] EMPTY_VALUES = new Object[0];
    private static final int INITIAL_CAPACITY = 16; // 8 values

    /**
     * Types and their values with alternating placement.
     * <p>
     * [0, writeIndex) is what's already written, [readIndex, end) what's left to be read (from a previous passthrough)
     */
    private Object[] typedValues = EMPTY_VALUES;
    private int writeIndex;
    private int readIndex;
    private int end;

    private final ByteBuf inputBuffer;
    private final UserConnection userConnection;
    private boolean send = true;
    /**
     * Only non-null if specifically set and gotten before packet transformation
     */
    private PacketType packetType;
    /**
     * Makes passthrough act as a read, and write no-ops. Only use this if really necessary for avoiding large amounts of code duplication.
     */
    private boolean allActionsRead;
    private int id;
    private List<FollowUpPacket> followUpPackets;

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

    @Override
    public <T> T get(Type<T> type, int index) throws InformativeException {
        final int typeIndex = writtenIndex(type, index);
        if (typeIndex == -1) {
            throw createInformativeException(new ArrayIndexOutOfBoundsException("Could not find type " + type.getTypeName() + " at " + index), type, index);
        }
        //noinspection unchecked
        return (T) typedValues[typeIndex + 1];
    }

    @Override
    public boolean is(Type type, int index) {
        return writtenIndex(type, index) != -1;
    }

    @Override
    public boolean isReadable(Type type, int index) {
        int currentIndex = 0;
        for (int i = readIndex; i < end; i += 2) {
            if (((Type<?>) typedValues[i]).getBaseClass() != type.getBaseClass()) {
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
        final int typeIndex = writtenIndex(type, index);
        if (typeIndex == -1) {
            throw createInformativeException(new ArrayIndexOutOfBoundsException("Could not find type " + type.getTypeName() + " at " + index), type, index);
        }
        typedValues[typeIndex + 1] = value;
    }

    private int writtenIndex(final Type<?> type, final int index) {
        int currentIndex = 0;
        for (int i = 0; i < writeIndex; i += 2) {
            if (typedValues[i] != type) {
                continue;
            }
            if (currentIndex == index) {
                return i;
            }
            currentIndex++;
        }
        return -1;
    }

    @Override
    public <T> T read(Type<T> type) {
        if (readIndex == end) {
            return readFromBuffer(type);
        }

        final int index = readIndex;
        readIndex += 2;
        checkReadType(type, typedValues[index]);
        //noinspection unchecked
        return (T) typedValues[index + 1];
    }

    private <T> T readFromBuffer(Type<T> type) {
        Preconditions.checkNotNull(inputBuffer, "This packet does not have an input buffer.");
        try {
            return type.read(inputBuffer);
        } catch (Exception e) {
            throw createInformativeException(e, type, (writeIndex >> 1) + 1);
        }
    }

    private void checkReadType(final Type<?> type, final Object storedType) {
        if (storedType == type) {
            return;
        }

        final Type<?> readType = (Type<?>) storedType;
        if (type.getBaseClass() != readType.getBaseClass() || type.getOutputClass() != readType.getOutputClass()) {
            throw createInformativeException(new IOException("Unable to read type " + type.getTypeName() + ", found " + readType.getTypeName()), type, (end - readIndex) >> 1);
        }
    }

    @Override
    public <T> void write(Type<T> type, T value) {
        addValue(type, value);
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
        if (readIndex == end) {
            T value = readFromBuffer(type);
            addValue(type, value);
            return value;
        }

        final int index = readIndex;
        readIndex += 2;
        final Object readType = typedValues[index];
        checkReadType(type, readType);
        //noinspection unchecked
        final T value = (T) typedValues[index + 1];
        if (!allActionsRead) {
            // Usually already in the right place
            if (writeIndex != index) {
                typedValues[writeIndex] = readType;
                typedValues[writeIndex + 1] = value;
            }
            writeIndex += 2;
        }
        return value;
    }

    private void addValue(final Type<?> type, @Nullable final Object value) {
        if (allActionsRead) {
            return;
        }

        if (writeIndex == readIndex) {
            // Move the unread values to the end to make room for this and further writes
            if (end == typedValues.length) {
                typedValues = Arrays.copyOf(typedValues, Math.max(INITIAL_CAPACITY, end << 1));
            }
            moveUnread(typedValues.length - (end - readIndex));
        }
        typedValues[writeIndex] = type;
        typedValues[writeIndex + 1] = value;
        writeIndex += 2;
    }

    private void moveUnread(final int newReadIndex) {
        final int length = end - readIndex;
        if (length != 0 && newReadIndex != readIndex) {
            System.arraycopy(typedValues, readIndex, typedValues, newReadIndex, length);
        }
        readIndex = newReadIndex;
        end = newReadIndex + length;
    }

    private void moveUnreadToWritten() {
        moveUnread(writeIndex);
        writeIndex = readIndex = end;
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
        moveUnreadToWritten();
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
        return writeIndex == 0 && readIndex == end;
    }

    public void writeProcessedValues(ByteBuf buffer) throws InformativeException {
        if (id != -1) {
            Types.VAR_INT.writePrimitive(buffer, id);
        }
        moveUnreadToWritten();

        for (int i = 0; i < writeIndex; i += 2) {
            //noinspection unchecked
            final Type<Object> type = (Type<Object>) typedValues[i];
            try {
                type.write(buffer, typedValues[i + 1]);
            } catch (final Exception e) {
                throw createInformativeException(e, type, i >> 1);
            }
        }
    }

    private InformativeException createInformativeException(final Exception cause, final Type<?> type, final int index) {
        final ProtocolInfo protocolInfo = this.user().getProtocolInfo();
        return new InformativeException(cause)
            .set("Packet Type", this.packetType)
            .set("Client Protocol", protocolInfo.protocolVersion().getName())
            .set("Server Protocol", protocolInfo.serverProtocolVersion().getName())
            .set("Index", index)
            .set("Type", type.getTypeName())
            .set("Data", new PacketValuesSummary(typedValues, writeIndex))
            .set("Packet ID", this.id);
    }

    @Override
    public void clearInputBuffer() {
        if (inputBuffer != null) {
            inputBuffer.skipBytes(inputBuffer.readableBytes()); // Keep the writer index, the buffer may be shared
        }
        end = readIndex; // :(
    }

    @Override
    public void clearPacket() {
        clearInputBuffer();
        writeIndex = readIndex = end = 0;
    }

    @Override
    public void send(Class<? extends Protocol> protocol, boolean skipCurrentPipeline) throws InformativeException {
        send0(protocol, skipCurrentPipeline, true);
    }

    @Override
    public void scheduleSend(Class<? extends Protocol> protocol, boolean skipCurrentPipeline) throws InformativeException {
        send0(protocol, skipCurrentPipeline, false);
    }

    @Override
    public void sendAfter(final PacketWrapper packet, final Class<? extends Protocol> protocol) {
        Preconditions.checkArgument(packet != this, "Cannot send a packet after itself");
        final PacketWrapperImpl impl = (PacketWrapperImpl) packet;
        if (impl.followUpPackets == null) {
            impl.followUpPackets = new ArrayList<>(2);
        }

        // Later protocols only know about the packet itself, so theirs go before the ones added by previous protocols
        int index = 0;
        while (index < impl.followUpPackets.size() && impl.followUpPackets.get(index).protocol() == protocol) {
            index++;
        }
        impl.followUpPackets.add(index, new FollowUpPacket(this, protocol));
    }

    @Override
    public boolean hasFollowUpPackets() {
        return followUpPackets != null;
    }

    /**
     * Sends the packets added via {@link #sendAfter(PacketWrapper, Class)}, to be called once this packet has been sent.
     */
    public void sendFollowUpPackets() throws InformativeException {
        if (followUpPackets == null) {
            return;
        }

        final List<FollowUpPacket> packets = followUpPackets;
        followUpPackets = null;

        for (final FollowUpPacket followUp : packets) {
            final PacketWrapper packet = followUp.packet();
            if (packet.getPacketType() != null && packet.getPacketType().direction() == Direction.SERVERBOUND) {
                packet.sendToServer(followUp.protocol());
            } else {
                packet.send(followUp.protocol());
            }
        }
    }

    private void sendFollowUpPackets(final boolean currentThread) throws InformativeException {
        if (currentThread) {
            sendFollowUpPackets();
        } else if (followUpPackets != null) {
            user().getChannel().eventLoop().execute(this::sendFollowUpPackets);
        }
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
        if (isChannelClosed()) {
            return;
        }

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
        sendFollowUpPackets();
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
            if (isChannelClosed()) {
                return user().getChannel().newFailedFuture(new ClosedChannelException());
            }

            final ByteBuf output;
            try {
                output = constructPacket(protocolClass, true, Direction.CLIENTBOUND);
            } catch (final CancelException e) {
                sendFollowUpPackets();
                return user().getChannel().newFailedFuture(new RuntimeException("Cancelled packet"));
            }
            final ChannelFuture future = user().sendRawPacketFuture(output);
            sendFollowUpPackets();
            return future;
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
            final ChannelFuture future = user().sendRawPacketFuture(output.retain());
            sendFollowUpPackets();
            return future;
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
            sendFollowUpPackets(currentThread);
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

    private boolean isChannelClosed() {
        final Channel channel = user().getChannel();
        return channel != null && !channel.isOpen();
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
        if (writeIndex == 0) {
            return;
        }

        // Everything written becomes readable for the next protocol, followed by what has not been read
        moveUnread(writeIndex);
        writeIndex = readIndex = 0;
    }

    @Override
    public void rewindReader(final int values) {
        if (allActionsRead) {
            return;
        }

        Preconditions.checkArgument(values <= writeIndex >> 1, "Tried resetting more values than there are readable values");
        if (values <= 0) {
            return;
        }

        // The last written values become the first unread ones
        moveUnread(writeIndex);
        writeIndex -= values << 1;
        readIndex = writeIndex;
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
            sendFollowUpPackets(currentThread);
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

        if (currentThread) {
            sendToServerNow(protocol, skipCurrentPipeline);
        } else {
            user().getChannel().eventLoop().execute(() -> sendToServerNow(protocol, skipCurrentPipeline));
        }
    }

    private void sendToServerNow(final Class<? extends Protocol> protocol, final boolean skipCurrentPipeline) throws InformativeException {
        if (isChannelClosed()) {
            return;
        }

        try {
            final ByteBuf output = constructPacket(protocol, skipCurrentPipeline, Direction.SERVERBOUND);
            user().sendRawPacketToServer(output);
        } catch (InformativeException e) {
            throw e;
        } catch (CancelException ignored) {
        } catch (Exception e) {
            if (!PipelineUtil.containsCause(e, CancelException.class)) {
                throw new InformativeException(e);
            }
        }
        sendFollowUpPackets();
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

    @Override
    public String toString() {
        return "PacketWrapper{" +
            "type=" + packetType +
            ", id=" + id +
            ", values=" + toString(typedValues, 0, writeIndex) +
            ", readable=" + toString(typedValues, readIndex, end) +
            '}';
    }

    private static String toString(final Object[] typedValues, final int from, final int to) {
        final StringBuilder builder = new StringBuilder("[");
        for (int i = from; i < to; i += 2) {
            if (i != from) {
                builder.append(", ");
            }
            builder.append('{').append(typedValues[i]).append(": ").append(ArrayUtil.toString(typedValues[i + 1])).append('}');
        }
        return builder.append(']').toString();
    }

    private record FollowUpPacket(PacketWrapper packet, Class<? extends Protocol> protocol) {
    }

    private static final class PacketValuesSummary {
        private final Object[] typedValues;
        private final int length;
        private String s;

        private PacketValuesSummary(final Object[] typedValues, final int length) {
            this.typedValues = typedValues;
            this.length = length;
        }

        @Override
        public String toString() {
            if (this.s == null) {
                this.s = Via.getManager().isDebug() ? PacketWrapperImpl.toString(this.typedValues, 0, this.length) : summarize();
            }
            return this.s;
        }

        private String summarize() {
            final int maxLength = Math.max(0, Via.getConfig().maxErrorLength());
            final StringBuilder builder = new StringBuilder("[");
            for (int i = 0; i < this.length; i += 2) {
                if (builder.length() > 1) {
                    builder.append(", ");
                }
                builder.append('{').append(this.typedValues[i]).append(": ").append(stringToLog(this.typedValues[i + 1])).append('}');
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
}
