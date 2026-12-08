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
package com.viaversion.viaversion.common.protocol;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.viaversion.api.Via;
import com.viaversion.viaversion.api.data.FullMappings;
import com.viaversion.viaversion.api.data.entity.EntityTracker;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.minecraft.RegistryEntry;
import com.viaversion.viaversion.api.minecraft.SoundEvent;
import com.viaversion.viaversion.api.minecraft.Vector3d;
import com.viaversion.viaversion.api.minecraft.chunks.ChunkSection;
import com.viaversion.viaversion.api.minecraft.chunks.DataPalette;
import com.viaversion.viaversion.api.minecraft.chunks.DataPaletteImpl;
import com.viaversion.viaversion.api.minecraft.chunks.PaletteType;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataContainer;
import com.viaversion.viaversion.api.minecraft.data.StructuredDataKey;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.minecraft.item.data.Equippable;
import com.viaversion.viaversion.api.minecraft.item.data.TooltipDisplay;
import com.viaversion.viaversion.api.minecraft.item.data.consumable.Consumable1_21_2;
import com.viaversion.viaversion.api.minecraft.item.data.consumable.ConsumeEffect;
import com.viaversion.viaversion.api.protocol.ProtocolPathEntry;
import com.viaversion.viaversion.api.protocol.packet.Direction;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.protocol.version.ProtocolVersion;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.chunk.ChunkBiomesType1_21_5;
import com.viaversion.viaversion.api.type.types.chunk.ChunkBiomesType26_4;
import com.viaversion.viaversion.api.type.types.chunk.PaletteType1_21_5;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.common.PlatformTestBase;
import com.viaversion.viaversion.connection.UserConnectionImpl;
import com.viaversion.viaversion.exception.CancelException;
import com.viaversion.viaversion.protocol.ProtocolPipelineImpl;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import com.viaversion.viaversion.protocols.base.ClientboundLoginPackets;
import com.viaversion.viaversion.protocols.base.ServerboundLoginPackets;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundConfigurationPackets26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;
import com.viaversion.viaversion.protocols.v26_3to26_4.Protocol26_3To26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundConfigurationPackets26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.BlockPacketRewriter26_4;
import com.viaversion.viaversion.protocols.v26_3to26_4.rewriter.CommandRewriter26_4;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

final class Protocol26_4Test extends PlatformTestBase {

    private static Protocol26_3To26_4 protocol() {
        return Via.getManager().getProtocolManager().getProtocol(Protocol26_3To26_4.class);
    }

    private static RecordingUserConnection createConnection() {
        final RecordingUserConnection connection = new RecordingUserConnection();
        connection.getProtocolInfo().setProtocolVersion(ProtocolVersion.v26_4);
        connection.getProtocolInfo().setServerProtocolVersion(ProtocolVersion.v26_3);
        final ProtocolPipelineImpl pipeline = new ProtocolPipelineImpl(connection);
        pipeline.add(protocol());
        return connection;
    }

    private static ByteBuf transformPacket(
        final RecordingUserConnection connection,
        final Direction direction,
        final State state,
        final int packetId,
        final ByteBuf payload
    ) {
        final PacketWrapperImpl wrapper = new PacketWrapperImpl(packetId, payload, connection);
        try {
            protocol().transform(direction, state, wrapper);
        } catch (final CancelException e) {
            return null;
        }
        if (wrapper.isCancelled()) {
            return null;
        }
        final ByteBuf out = Unpooled.buffer();
        wrapper.writeToBuffer(out);
        return out;
    }

    @Test
    void testBootstrapAndMappings() {
        Assertions.assertEquals(778, ProtocolVersion.v26_4.getVersion());
        Assertions.assertEquals("26.4", ProtocolVersion.v26_4.getName());

        final List<ProtocolPathEntry> path = Via.getManager().getProtocolManager().getProtocolPath(ProtocolVersion.v26_4, ProtocolVersion.v26_3);
        Assertions.assertNotNull(path);
        Assertions.assertEquals(1, path.size());
        Assertions.assertSame(protocol(), path.get(0).protocol());

        Assertions.assertEquals(57, EntityTypes26_4.FROSTBITE.getId());
        Assertions.assertEquals(70, EntityTypes26_4.ICE_BALL.getId());

        Assertions.assertEquals(138, Protocol26_3To26_4.MAPPINGS.blockSoundSetRegistry().size());
        Assertions.assertNotNull(Protocol26_3To26_4.MAPPINGS.blockSoundSetRegistry().getCompoundTag("stone"));
        final CompoundTag fire = Protocol26_3To26_4.MAPPINGS.blockSoundSetRegistry().getCompoundTag("fire");
        Assertions.assertNotNull(fire);
        Assertions.assertNotNull(fire.getCompoundTag("break_sound"));

        Assertions.assertEquals(1119, Protocol26_3To26_4.MAPPINGS.intentionallyEmptySoundId());
        Assertions.assertEquals(0, Protocol26_3To26_4.MAPPINGS.getNewFluidId(0));
        Assertions.assertEquals(1, Protocol26_3To26_4.MAPPINGS.getNewFluidId(1)); // flowing_water -> water
        Assertions.assertEquals(1, Protocol26_3To26_4.MAPPINGS.getNewFluidId(2)); // water -> water
        Assertions.assertEquals(2, Protocol26_3To26_4.MAPPINGS.getNewFluidId(3)); // flowing_lava -> lava
        Assertions.assertEquals(2, Protocol26_3To26_4.MAPPINGS.getNewFluidId(4)); // lava -> lava
    }

    @Test
    void testBiomeUpscalingSingleIndirectAndDirect() {
        // 1. Single-value palette (bits == 0)
        final DataPaletteImpl single = new DataPaletteImpl(ChunkSection.BIOME_SIZE, 1);
        single.addId(42);
        final DataPalette upscaledSingle = BlockPacketRewriter26_4.upscaleBiomePalette(single);
        Assertions.assertEquals(1, upscaledSingle.size());
        Assertions.assertEquals(42, upscaledSingle.idByIndex(0));

        final ChunkBiomesType26_4 biomesType26_4 = new ChunkBiomesType26_4(1, 7);
        final ByteBuf singleBuf = Unpooled.buffer();
        biomesType26_4.write(singleBuf, new DataPalette[]{upscaledSingle});
        final DataPalette[] readSingle = biomesType26_4.read(singleBuf);
        Assertions.assertEquals(1, readSingle[0].size());
        Assertions.assertEquals(42, readSingle[0].idByIndex(0));

        // 2. Indirect 4x4x4 palette (5 distinct biomes -> 3-bit indirect in 26.3, 3-bit indirect in 26.4)
        final DataPaletteImpl indirect = new DataPaletteImpl(ChunkSection.BIOME_SIZE, 5);
        for (int qy = 0; qy < 4; qy++) {
            for (int qz = 0; qz < 4; qz++) {
                for (int qx = 0; qx < 4; qx++) {
                    indirect.setIdAt(qx, qy, qz, 10 + ((qx + qy * 2 + qz * 3) % 5));
                }
            }
        }
        final ChunkBiomesType1_21_5 biomesType26_3 = new ChunkBiomesType1_21_5(1, 7);
        final ByteBuf buf26_3 = Unpooled.buffer();
        biomesType26_3.write(buf26_3, new DataPalette[]{indirect});
        final DataPalette deserialized26_3 = biomesType26_3.read(buf26_3)[0];

        final DataPalette upscaledIndirect = BlockPacketRewriter26_4.upscaleBiomePalette(deserialized26_3);
        final ByteBuf buf26_4 = Unpooled.buffer();
        biomesType26_4.write(buf26_4, new DataPalette[]{upscaledIndirect});
        final DataPalette roundTripped = biomesType26_4.read(buf26_4)[0];

        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    final int expected = indirect.idAt(x >> 2, y >> 2, z >> 2);
                    Assertions.assertEquals(expected, roundTripped.idAt(x, y, z));
                }
            }
        }

        // 3. Direct/global 4x4x4 palette (12 distinct biomes > 8 -> global in 26.3, 4-bit indirect in 26.4)
        final DataPaletteImpl direct = new DataPaletteImpl(ChunkSection.BIOME_SIZE, 12);
        for (int i = 0; i < ChunkSection.BIOME_SIZE; i++) {
            direct.setIdAt(i, i % 12);
        }
        final ByteBuf directBuf26_3 = Unpooled.buffer();
        biomesType26_3.write(directBuf26_3, new DataPalette[]{direct});
        final DataPalette readDirect26_3 = biomesType26_3.read(directBuf26_3)[0];

        final DataPalette upscaledDirect = BlockPacketRewriter26_4.upscaleBiomePalette(readDirect26_3);
        final ByteBuf directBuf26_4 = Unpooled.buffer();
        biomesType26_4.write(directBuf26_4, new DataPalette[]{upscaledDirect});
        final DataPalette readDirect26_4 = biomesType26_4.read(directBuf26_4)[0];
        for (int y = 0; y < 16; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    final int qIndex = ((y >> 2) << 2 | (z >> 2)) << 2 | (x >> 2);
                    Assertions.assertEquals(qIndex % 12, readDirect26_4.idAt(x, y, z));
                }
            }
        }
    }

    @Test
    void testBiomePaletteIndirectWhenBitsEqualsGlobalPaletteBits() {
        // Regression test: in 26.4 vanilla has 68 biomes -> globalPaletteBits = ceilLog2(68) = 7 <= 8 (highest indirect bits).
        // A 7-bit indirect biome palette MUST be serialized/deserialized as indirect (with palette header), NOT global.
        final PaletteType1_21_5 biomePaletteType = new PaletteType1_21_5(PaletteType.BIOMES, ChunkSection.SIZE, 8, 7);
        final DataPaletteImpl palette = new DataPaletteImpl(ChunkSection.SIZE, 68);
        for (int i = 0; i < ChunkSection.SIZE; i++) {
            palette.setIdAt(i, i % 68);
        }

        final ByteBuf buf = Unpooled.buffer();
        biomePaletteType.write(buf, palette);
        Assertions.assertEquals(biomePaletteType.serializedSize(palette), buf.readableBytes());
        Assertions.assertEquals(7, buf.getByte(0)); // 7-bit indirect palette

        final DataPalette read = biomePaletteType.read(buf);
        Assertions.assertEquals(0, buf.readableBytes());
        for (int i = 0; i < ChunkSection.SIZE; i++) {
            Assertions.assertEquals(i % 68, read.idAt(i));
        }

        // And with > 256 distinct biomes (e.g. 260, globalPaletteBits = 9 > 8), it MUST use global palette
        final PaletteType1_21_5 largeBiomePaletteType = new PaletteType1_21_5(PaletteType.BIOMES, ChunkSection.SIZE, 8, 9);
        final DataPaletteImpl largePalette = new DataPaletteImpl(ChunkSection.SIZE, 260);
        for (int i = 0; i < ChunkSection.SIZE; i++) {
            largePalette.setIdAt(i, i % 260);
        }

        final ByteBuf largeBuf = Unpooled.buffer();
        largeBiomePaletteType.write(largeBuf, largePalette);
        Assertions.assertEquals(largeBiomePaletteType.serializedSize(largePalette), largeBuf.readableBytes());
        Assertions.assertEquals(9, largeBuf.getByte(0)); // global palette

        final DataPalette readLarge = largeBiomePaletteType.read(largeBuf);
        Assertions.assertEquals(0, largeBuf.readableBytes());
        for (int i = 0; i < ChunkSection.SIZE; i++) {
            Assertions.assertEquals(i % 260, readLarge.idAt(i));
        }
    }

    @Test
    void testCommandsPacketRewrite() {
        final RecordingUserConnection connection = createConnection();
        final FullMappings argMappings = Protocol26_3To26_4.MAPPINGS.getArgumentTypeMappings();

        final ByteBuf in = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(in, 9); // 9 nodes

        // Node 0: root
        in.writeByte(0);
        Types.VAR_INT_ARRAY_PRIMITIVE.write(in, new int[]{1});

        // Node 1: literal "test"
        in.writeByte(1);
        Types.VAR_INT_ARRAY_PRIMITIVE.write(in, new int[]{2, 3, 4, 5, 6, 7, 8});
        Types.STRING.write(in, "test");

        // Node 2: brigadier:string(0 = word) with suggestion minecraft:available_sounds
        in.writeByte(2 | 0x10);
        Types.VAR_INT_ARRAY_PRIMITIVE.write(in, new int[0]);
        Types.STRING.write(in, "wordArg");
        Types.VAR_INT.writePrimitive(in, argMappings.id("brigadier:string"));
        Types.VAR_INT.writePrimitive(in, 0);
        Types.STRING.write(in, "minecraft:available_sounds");

        // Node 3: brigadier:string(1 = quoted_string)
        in.writeByte(2);
        Types.VAR_INT_ARRAY_PRIMITIVE.write(in, new int[0]);
        Types.STRING.write(in, "quotedArg");
        Types.VAR_INT.writePrimitive(in, argMappings.id("brigadier:string"));
        Types.VAR_INT.writePrimitive(in, 1);

        // Node 4: brigadier:string(2 = greedy_string) with custom suggestion -> ask_server (0)
        in.writeByte(2 | 0x10);
        Types.VAR_INT_ARRAY_PRIMITIVE.write(in, new int[0]);
        Types.STRING.write(in, "greedyArg");
        Types.VAR_INT.writePrimitive(in, argMappings.id("brigadier:string"));
        Types.VAR_INT.writePrimitive(in, 2);
        Types.STRING.write(in, "custom:my_suggestions");

        // Node 5: minecraft:time(min = 10)
        in.writeByte(2);
        Types.VAR_INT_ARRAY_PRIMITIVE.write(in, new int[0]);
        Types.STRING.write(in, "timeArg");
        Types.VAR_INT.writePrimitive(in, argMappings.id("minecraft:time"));
        in.writeInt(10);

        // Node 6: minecraft:vec3 (0 bytes in 26.3 -> boolean true in 26.4)
        in.writeByte(2);
        Types.VAR_INT_ARRAY_PRIMITIVE.write(in, new int[0]);
        Types.STRING.write(in, "posArg");
        Types.VAR_INT.writePrimitive(in, argMappings.id("minecraft:vec3"));

        // Node 7: minecraft:loot_predicate (0 bytes in 26.3 -> VarInt 3 in 26.4)
        in.writeByte(2);
        Types.VAR_INT_ARRAY_PRIMITIVE.write(in, new int[0]);
        Types.STRING.write(in, "predArg");
        Types.VAR_INT.writePrimitive(in, argMappings.id("minecraft:loot_predicate"));

        // Node 8: minecraft:resource_key -> minecraft:resource
        in.writeByte(2);
        Types.VAR_INT_ARRAY_PRIMITIVE.write(in, new int[0]);
        Types.STRING.write(in, "resArg");
        Types.VAR_INT.writePrimitive(in, argMappings.id("minecraft:resource_key"));
        Types.STRING.write(in, "minecraft:item");

        Types.VAR_INT.writePrimitive(in, 0); // rootIndex

        final ByteBuf out = transformPacket(connection, Direction.CLIENTBOUND, State.PLAY, ClientboundPackets26_3.COMMANDS.getId(), in);
        Assertions.assertNotNull(out);
        Assertions.assertEquals(ClientboundPackets26_4.COMMANDS.getId(), Types.VAR_INT.readPrimitive(out));
        Assertions.assertEquals(9, Types.VAR_INT.readPrimitive(out));

        // Node 0: root
        Assertions.assertEquals(0, out.readByte());
        Assertions.assertArrayEquals(new int[]{1}, Types.VAR_INT_ARRAY_PRIMITIVE.read(out));

        // Node 1: literal
        Assertions.assertEquals(1, out.readByte());
        Types.VAR_INT_ARRAY_PRIMITIVE.read(out);
        Assertions.assertEquals("test", Types.STRING.read(out));

        // Node 2: word + available_sounds (1)
        Assertions.assertEquals(2 | 0x10, out.readByte());
        Types.VAR_INT_ARRAY_PRIMITIVE.read(out);
        Assertions.assertEquals("wordArg", Types.STRING.read(out));
        Assertions.assertEquals(argMappings.mappedId("minecraft:word"), Types.VAR_INT.readPrimitive(out));
        Assertions.assertEquals(CommandRewriter26_4.SUGGESTION_AVAILABLE_SOUNDS, Types.VAR_INT.readPrimitive(out));

        // Node 3: quoted_string
        Assertions.assertEquals(2, out.readByte());
        Types.VAR_INT_ARRAY_PRIMITIVE.read(out);
        Assertions.assertEquals("quotedArg", Types.STRING.read(out));
        Assertions.assertEquals(argMappings.mappedId("minecraft:quoted_string"), Types.VAR_INT.readPrimitive(out));

        // Node 4: greedy_string + fallback ask_server (0)
        Assertions.assertEquals(2 | 0x10, out.readByte());
        Types.VAR_INT_ARRAY_PRIMITIVE.read(out);
        Assertions.assertEquals("greedyArg", Types.STRING.read(out));
        Assertions.assertEquals(argMappings.mappedId("minecraft:greedy_string"), Types.VAR_INT.readPrimitive(out));
        Assertions.assertEquals(CommandRewriter26_4.SUGGESTION_ASK_SERVER, Types.VAR_INT.readPrimitive(out));

        // Node 5: time -> flags=1, min=10
        Assertions.assertEquals(2, out.readByte());
        Types.VAR_INT_ARRAY_PRIMITIVE.read(out);
        Assertions.assertEquals("timeArg", Types.STRING.read(out));
        Assertions.assertEquals(argMappings.mappedId("minecraft:time"), Types.VAR_INT.readPrimitive(out));
        Assertions.assertEquals(1, out.readByte());
        Assertions.assertEquals(10, out.readInt());

        // Node 6: vec3 -> centerCorrect=true
        Assertions.assertEquals(2, out.readByte());
        Types.VAR_INT_ARRAY_PRIMITIVE.read(out);
        Assertions.assertEquals("posArg", Types.STRING.read(out));
        Assertions.assertEquals(argMappings.mappedId("minecraft:vec3"), Types.VAR_INT.readPrimitive(out));
        Assertions.assertTrue(out.readBoolean());

        // Node 7: loot_predicate -> contextKeySetId=3
        Assertions.assertEquals(2, out.readByte());
        Types.VAR_INT_ARRAY_PRIMITIVE.read(out);
        Assertions.assertEquals("predArg", Types.STRING.read(out));
        Assertions.assertEquals(argMappings.mappedId("minecraft:loot_predicate"), Types.VAR_INT.readPrimitive(out));
        Assertions.assertEquals(3, Types.VAR_INT.readPrimitive(out));

        // Node 8: resource
        Assertions.assertEquals(2, out.readByte());
        Types.VAR_INT_ARRAY_PRIMITIVE.read(out);
        Assertions.assertEquals("resArg", Types.STRING.read(out));
        Assertions.assertEquals(argMappings.mappedId("minecraft:resource"), Types.VAR_INT.readPrimitive(out));
        Assertions.assertEquals("minecraft:item", Types.STRING.read(out));

        Assertions.assertEquals(0, Types.VAR_INT.readPrimitive(out));
        Assertions.assertEquals(0, out.readableBytes());
    }

    @Test
    void testExplodeKnockbackAndAddEntityMotion() {
        final RecordingUserConnection connection = createConnection();
        final EntityTracker tracker = protocol().getEntityRewriter().tracker(connection);
        tracker.setClientEntityId(77);

        final int explodeSound26_3 = Protocol26_3To26_4.MAPPINGS.getFullSoundMappings().id("entity.generic.explode");
        final int explodeSound26_4 = Protocol26_3To26_4.MAPPINGS.getFullSoundMappings().mappedId("entity.generic.explode");
        final int currentDownId = Protocol26_3To26_4.MAPPINGS.currentDownParticleId();
        final int explosionParticle26_3 = Protocol26_3To26_4.MAPPINGS.getParticleMappings().id("explosion");

        final ByteBuf in = Unpooled.buffer();
        in.writeDouble(1.0);
        in.writeDouble(2.0);
        in.writeDouble(3.0);
        in.writeFloat(4.0F);
        in.writeInt(5);
        in.writeBoolean(true); // hasKnockback
        in.writeDouble(0.5);
        in.writeDouble(1.0);
        in.writeDouble(-0.25);
        VersionedTypes.V26_3.particle().write(in, new Particle(explosionParticle26_3));
        Types.SOUND_EVENT.write(in, Holder.of(explodeSound26_3));
        Types.VAR_INT.writePrimitive(in, 1); // 1 block particle
        VersionedTypes.V26_3.particle().write(in, new Particle(currentDownId));
        in.writeFloat(1.0F);
        in.writeFloat(0.2F);
        Types.VAR_INT.writePrimitive(in, 3);
        in.writeBoolean(true); // playSound

        final ByteBuf out = transformPacket(connection, Direction.CLIENTBOUND, State.PLAY, ClientboundPackets26_3.EXPLODE.getId(), in);
        Assertions.assertNotNull(out);
        Assertions.assertEquals(ClientboundPackets26_4.EXPLODE.getId(), Types.VAR_INT.readPrimitive(out));
        Assertions.assertEquals(1.0, out.readDouble());
        Assertions.assertEquals(2.0, out.readDouble());
        Assertions.assertEquals(3.0, out.readDouble());
        Assertions.assertEquals(4.0F, out.readFloat());
        Assertions.assertEquals(5, out.readInt());
        Assertions.assertTrue(out.readBoolean()); // Optional<Particle> present
        final Particle outExplosionParticle = VersionedTypes.V26_4.particle().read(out);
        Assertions.assertEquals(Protocol26_3To26_4.MAPPINGS.getNewParticleId(explosionParticle26_3), outExplosionParticle.id());
        Assertions.assertTrue(out.readBoolean()); // Optional<SoundEvent> present
        final Holder<SoundEvent> outSound = Types.SOUND_EVENT.read(out);
        Assertions.assertTrue(outSound.hasId());
        Assertions.assertEquals(explodeSound26_4, outSound.id());
        Assertions.assertEquals(1, Types.VAR_INT.readPrimitive(out));
        final Particle outBlockParticle = VersionedTypes.V26_4.particle().read(out);
        Assertions.assertEquals(Protocol26_3To26_4.MAPPINGS.getNewParticleId(currentDownId), outBlockParticle.id());
        Assertions.assertEquals(1, outBlockParticle.getArguments().size());
        Assertions.assertEquals(0.5F, outBlockParticle.<Float>getArgument(0).getValue());
        Assertions.assertEquals(1.0F, out.readFloat());
        Assertions.assertEquals(0.2F, out.readFloat());
        Assertions.assertEquals(3, Types.VAR_INT.readPrimitive(out));
        Assertions.assertEquals(0, out.readableBytes());

        // Verify ADD_ENTITY_MOTION was scheduled for local player
        connection.flushScheduled();
        Assertions.assertEquals(1, connection.sentClientbound.size());
        final ByteBuf motionBuf = connection.sentClientbound.get(0);
        Assertions.assertEquals(ClientboundPackets26_4.ADD_ENTITY_MOTION.getId(), Types.VAR_INT.readPrimitive(motionBuf));
        Assertions.assertEquals(77, Types.VAR_INT.readPrimitive(motionBuf));
        final Vector3d impulse = Types.LOW_PRECISION_VECTOR.read(motionBuf);
        Assertions.assertEquals(0.5, impulse.x(), 0.01);
        Assertions.assertEquals(1.0, impulse.y(), 0.01);
        Assertions.assertEquals(-0.25, impulse.z(), 0.01);
        Assertions.assertEquals(0, motionBuf.readableBytes());
    }

    @Test
    void testExplodeSilentDropsSoundAndNoMotion() {
        final RecordingUserConnection connection = createConnection();
        protocol().getEntityRewriter().tracker(connection).setClientEntityId(77);

        final int explosionParticle26_3 = Protocol26_3To26_4.MAPPINGS.getParticleMappings().id("explosion");
        final ByteBuf in = Unpooled.buffer();
        in.writeDouble(0.0);
        in.writeDouble(0.0);
        in.writeDouble(0.0);
        in.writeFloat(1.0F);
        in.writeInt(0);
        in.writeBoolean(false); // no knockback
        VersionedTypes.V26_3.particle().write(in, new Particle(explosionParticle26_3));
        Types.SOUND_EVENT.write(in, Holder.of(Protocol26_3To26_4.MAPPINGS.intentionallyEmptySoundId()));
        Types.VAR_INT.writePrimitive(in, 0);
        in.writeBoolean(true); // playSound = true, but sound is intentionally_empty -> absent!

        final ByteBuf out = transformPacket(connection, Direction.CLIENTBOUND, State.PLAY, ClientboundPackets26_3.EXPLODE.getId(), in);
        Assertions.assertNotNull(out);
        Assertions.assertEquals(ClientboundPackets26_4.EXPLODE.getId(), Types.VAR_INT.readPrimitive(out));
        out.skipBytes(Double.BYTES * 3 + Float.BYTES + Integer.BYTES);
        Assertions.assertTrue(out.readBoolean());
        VersionedTypes.V26_4.particle().read(out);
        Assertions.assertFalse(out.readBoolean()); // sound omitted!
        Assertions.assertEquals(0, Types.VAR_INT.readPrimitive(out));
        Assertions.assertEquals(0, out.readableBytes());
        Assertions.assertTrue(connection.sentClientbound.isEmpty());

        // Direct minecraft:intentionally_empty holder with playSound=true must also be omitted (hasSound=false)
        final ByteBuf directEmptyIn = Unpooled.buffer();
        directEmptyIn.writeDouble(0.0);
        directEmptyIn.writeDouble(0.0);
        directEmptyIn.writeDouble(0.0);
        directEmptyIn.writeFloat(1.0F);
        directEmptyIn.writeInt(0);
        directEmptyIn.writeBoolean(false);
        VersionedTypes.V26_3.particle().write(directEmptyIn, new Particle(explosionParticle26_3));
        Types.SOUND_EVENT.write(directEmptyIn, Holder.of(new SoundEvent("minecraft:intentionally_empty", null)));
        Types.VAR_INT.writePrimitive(directEmptyIn, 0);
        directEmptyIn.writeBoolean(true);

        final ByteBuf directEmptyOut = transformPacket(connection, Direction.CLIENTBOUND, State.PLAY, ClientboundPackets26_3.EXPLODE.getId(), directEmptyIn);
        Assertions.assertNotNull(directEmptyOut);
        Assertions.assertEquals(ClientboundPackets26_4.EXPLODE.getId(), Types.VAR_INT.readPrimitive(directEmptyOut));
        directEmptyOut.skipBytes(Double.BYTES * 3 + Float.BYTES + Integer.BYTES);
        Assertions.assertTrue(directEmptyOut.readBoolean());
        VersionedTypes.V26_4.particle().read(directEmptyOut);
        Assertions.assertFalse(directEmptyOut.readBoolean()); // direct intentionally_empty omitted
        Assertions.assertEquals(0, Types.VAR_INT.readPrimitive(directEmptyOut));
        Assertions.assertEquals(0, directEmptyOut.readableBytes());

        // Custom direct sound holder passes through unchanged
        final ByteBuf customSoundIn = Unpooled.buffer();
        customSoundIn.writeDouble(0.0);
        customSoundIn.writeDouble(0.0);
        customSoundIn.writeDouble(0.0);
        customSoundIn.writeFloat(1.0F);
        customSoundIn.writeInt(0);
        customSoundIn.writeBoolean(false);
        VersionedTypes.V26_3.particle().write(customSoundIn, new Particle(explosionParticle26_3));
        Types.SOUND_EVENT.write(customSoundIn, Holder.of(new SoundEvent("custom:boom", 16.0F)));
        Types.VAR_INT.writePrimitive(customSoundIn, 0);
        customSoundIn.writeBoolean(true);

        final ByteBuf customSoundOut = transformPacket(connection, Direction.CLIENTBOUND, State.PLAY, ClientboundPackets26_3.EXPLODE.getId(), customSoundIn);
        Assertions.assertNotNull(customSoundOut);
        Assertions.assertEquals(ClientboundPackets26_4.EXPLODE.getId(), Types.VAR_INT.readPrimitive(customSoundOut));
        customSoundOut.skipBytes(Double.BYTES * 3 + Float.BYTES + Integer.BYTES);
        Assertions.assertTrue(customSoundOut.readBoolean());
        VersionedTypes.V26_4.particle().read(customSoundOut);
        Assertions.assertTrue(customSoundOut.readBoolean());
        final Holder<SoundEvent> customOutSound = Types.SOUND_EVENT.read(customSoundOut);
        Assertions.assertTrue(customOutSound.isDirect());
        Assertions.assertEquals("custom:boom", customOutSound.value().identifier());
        Assertions.assertEquals(16.0F, customOutSound.value().fixedRange());
        Assertions.assertEquals(0, Types.VAR_INT.readPrimitive(customSoundOut));
        Assertions.assertEquals(0, customSoundOut.readableBytes());
    }

    @Test
    void testSteppedPositionSyncAndMoveEntity() {
        final RecordingUserConnection connection = createConnection();

        // ENTITY_POSITION_SYNC (Stepped)
        final ByteBuf syncIn = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(syncIn, 12);
        Types.VAR_INT.writePrimitive(syncIn, 1); // Stepped
        Types.VAR_INT.writePrimitive(syncIn, 2); // 2 steps
        syncIn.writeDouble(1.0);
        syncIn.writeDouble(2.0);
        syncIn.writeDouble(3.0);
        Types.VAR_INT.writePrimitive(syncIn, 1);
        syncIn.writeDouble(4.0);
        syncIn.writeDouble(5.0);
        syncIn.writeDouble(6.0);
        Types.VAR_INT.writePrimitive(syncIn, 2);
        syncIn.writeFloat(90.0F); // yRot
        syncIn.writeFloat(-15.0F); // xRot
        syncIn.writeBoolean(true); // onGround

        final ByteBuf syncOut = transformPacket(connection, Direction.CLIENTBOUND, State.PLAY, ClientboundPackets26_3.ENTITY_POSITION_SYNC.getId(), syncIn);
        Assertions.assertNotNull(syncOut);
        Assertions.assertEquals(ClientboundPackets26_4.ENTITY_POSITION_SYNC.getId(), Types.VAR_INT.readPrimitive(syncOut));
        Assertions.assertEquals(12, Types.VAR_INT.readPrimitive(syncOut));
        Assertions.assertEquals(1, Types.VAR_INT.readPrimitive(syncOut));
        Assertions.assertEquals(2, Types.VAR_INT.readPrimitive(syncOut));
        for (int i = 0; i < 2; i++) {
            syncOut.readDouble();
            syncOut.readDouble();
            syncOut.readDouble();
            Types.VAR_INT.readPrimitive(syncOut);
        }
        Assertions.assertFalse(syncOut.readBoolean()); // startImmediately AFTER steps
        Assertions.assertEquals(90.0F, syncOut.readFloat());
        Assertions.assertEquals(-15.0F, syncOut.readFloat());
        Assertions.assertEquals(90.0F, syncOut.readFloat()); // yHeadRot = yRot
        Assertions.assertTrue(syncOut.readBoolean());
        Assertions.assertEquals(0, syncOut.readableBytes());

        // MOVE_ENTITY_POS_ROT (Stepped: properties = (1 << 1) | 1 = 3 -> stepCount=1, onGround=true)
        final ByteBuf moveIn = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(moveIn, 15);
        Types.VAR_INT.writePrimitive(moveIn, 3);
        Types.VAR_INT.writePrimitive(moveIn, 2); // ticks
        moveIn.writeShort(10);
        moveIn.writeShort(20);
        moveIn.writeShort(30);
        moveIn.writeByte(64);
        moveIn.writeByte(-32);

        final ByteBuf moveOut = transformPacket(connection, Direction.CLIENTBOUND, State.PLAY, ClientboundPackets26_3.MOVE_ENTITY_POS_ROT.getId(), moveIn);
        Assertions.assertNotNull(moveOut);
        Assertions.assertEquals(ClientboundPackets26_4.MOVE_ENTITY_POS_ROT.getId(), Types.VAR_INT.readPrimitive(moveOut));
        Assertions.assertEquals(15, Types.VAR_INT.readPrimitive(moveOut));
        Assertions.assertEquals(3, Types.VAR_INT.readPrimitive(moveOut));
        Assertions.assertFalse(moveOut.readBoolean()); // startImmediately BEFORE steps
        Assertions.assertEquals(2, Types.VAR_INT.readPrimitive(moveOut));
        Assertions.assertEquals(10, moveOut.readShort());
        Assertions.assertEquals(20, moveOut.readShort());
        Assertions.assertEquals(30, moveOut.readShort());
        Assertions.assertEquals(64, moveOut.readByte());
        Assertions.assertEquals(-32, moveOut.readByte());
        Assertions.assertEquals(0, moveOut.readableBytes());
    }

    @Test
    void testDataComponentsCodecsAndRewriting() {
        final RecordingUserConnection connection = createConnection();

        // TooltipDisplay wire roundtrip with splitLines = false
        final IntLinkedOpenHashSet hidden = new IntLinkedOpenHashSet();
        hidden.add(46);
        final TooltipDisplay tooltip = new TooltipDisplay(false, true, hidden);
        final ByteBuf tooltipBuf = Unpooled.buffer();
        TooltipDisplay.TYPE26_4.write(tooltipBuf, tooltip);
        Assertions.assertFalse(tooltipBuf.getBoolean(0)); // splitLines written first
        final TooltipDisplay readTooltip = TooltipDisplay.TYPE26_4.read(tooltipBuf);
        Assertions.assertEquals(tooltip, readTooltip);

        // Consumable & Equippable upgrade/downgrade with intentionally_empty <-> null
        final StructuredItem item = new StructuredItem(1, 1);
        final StructuredDataContainer container = item.dataContainer();
        container.setIdLookup(protocol(), false);
        container.set(StructuredDataKey.TOOLTIP_DISPLAY, new TooltipDisplay(true, new IntLinkedOpenHashSet()));
        container.set(StructuredDataKey.CONSUMABLE26_3, new Consumable1_21_2(
            1.6F, 1, Holder.of(Protocol26_3To26_4.MAPPINGS.intentionallyEmptySoundId()), true, new ConsumeEffect<?>[0]
        ));
        container.set(StructuredDataKey.EQUIPPABLE1_21_6, new Equippable(
            2, Holder.of(Protocol26_3To26_4.MAPPINGS.intentionallyEmptySoundId()), null, null, null, true, true, true, false, true,
            Holder.of(Protocol26_3To26_4.MAPPINGS.intentionallyEmptySoundId())
        ));

        protocol().getItemRewriter().handleItemToClient(connection, item);
        final TooltipDisplay upgradedTooltip = container.get(StructuredDataKey.TOOLTIP_DISPLAY26_4);
        Assertions.assertNotNull(upgradedTooltip);
        Assertions.assertTrue(upgradedTooltip.splitLines());
        Assertions.assertTrue(upgradedTooltip.hideTooltip());

        final Consumable1_21_2 upgradedConsumable = container.get(StructuredDataKey.CONSUMABLE26_4);
        Assertions.assertNotNull(upgradedConsumable);
        Assertions.assertNull(upgradedConsumable.sound());

        final Equippable upgradedEquippable = container.get(StructuredDataKey.EQUIPPABLE26_4);
        Assertions.assertNotNull(upgradedEquippable);
        Assertions.assertNull(upgradedEquippable.soundEvent());
        Assertions.assertNull(upgradedEquippable.shearingSound());

        // Wire round-trip via V26_4 item type
        final ByteBuf itemBuf = Unpooled.buffer();
        VersionedTypes.V26_4.item().write(itemBuf, item);
        final StructuredItem readItem = (StructuredItem) VersionedTypes.V26_4.item().read(itemBuf);
        Assertions.assertEquals(0, itemBuf.readableBytes());

        // Downgrade back to 26.3 (serverbound)
        protocol().getItemRewriter().handleItemToServer(connection, readItem);
        final Consumable1_21_2 downgradedConsumable = readItem.dataContainer().get(StructuredDataKey.CONSUMABLE26_3);
        Assertions.assertNotNull(downgradedConsumable);
        Assertions.assertNotNull(downgradedConsumable.sound());
        Assertions.assertEquals(Protocol26_3To26_4.MAPPINGS.intentionallyEmptySoundId(), downgradedConsumable.sound().id());

        final Equippable downgradedEquippable = readItem.dataContainer().get(StructuredDataKey.EQUIPPABLE1_21_6);
        Assertions.assertNotNull(downgradedEquippable);
        Assertions.assertEquals(Protocol26_3To26_4.MAPPINGS.intentionallyEmptySoundId(), downgradedEquippable.soundEvent().id());
        Assertions.assertEquals(Protocol26_3To26_4.MAPPINGS.intentionallyEmptySoundId(), downgradedEquippable.shearingSound().id());
    }

    @Test
    void testLoginFinishedTransferPlayerActionDebugAndEntityData() {
        final RecordingUserConnection connection = createConnection();

        // LOGIN_FINISHED appends byte 0
        final UUID playerUuid = UUID.randomUUID();
        final UUID sessionId = UUID.randomUUID();
        final ByteBuf loginIn = Unpooled.buffer();
        Types.UUID.write(loginIn, playerUuid);
        Types.STRING.write(loginIn, "Steve");
        Types.VAR_INT.writePrimitive(loginIn, 0); // 0 properties
        Types.UUID.write(loginIn, sessionId);
        final ByteBuf loginOut = transformPacket(connection, Direction.CLIENTBOUND, State.LOGIN, ClientboundLoginPackets.LOGIN_FINISHED.getId(), loginIn);
        Assertions.assertNotNull(loginOut);
        Assertions.assertEquals(ClientboundLoginPackets.LOGIN_FINISHED.getId(), Types.VAR_INT.readPrimitive(loginOut));
        Assertions.assertEquals(playerUuid, Types.UUID.read(loginOut));
        Assertions.assertEquals("Steve", Types.STRING.read(loginOut));
        Assertions.assertEquals(0, Types.VAR_INT.readPrimitive(loginOut));
        Assertions.assertEquals(sessionId, Types.UUID.read(loginOut));
        Assertions.assertEquals((byte) 0, loginOut.readByte());
        Assertions.assertEquals(0, loginOut.readableBytes());

        // OPTIONS_APPLIED (serverbound login 0x05) is cancelled for 26.3 servers
        Assertions.assertNull(transformPacket(connection, Direction.SERVERBOUND, State.LOGIN, ServerboundLoginPackets.OPTIONS_APPLIED.getId(), Unpooled.buffer()));

        // TRANSFER (Configuration) appends VarInt 0
        final ByteBuf transferIn = Unpooled.buffer();
        Types.STRING.write(transferIn, "example.com");
        Types.VAR_INT.writePrimitive(transferIn, 25565);
        final ByteBuf transferOut = transformPacket(connection, Direction.CLIENTBOUND, State.CONFIGURATION, ClientboundConfigurationPackets26_3.TRANSFER.getId(), transferIn);
        Assertions.assertNotNull(transferOut);
        Assertions.assertEquals(ClientboundConfigurationPackets26_4.TRANSFER.getId(), Types.VAR_INT.readPrimitive(transferOut));
        Assertions.assertEquals("example.com", Types.STRING.read(transferOut));
        Assertions.assertEquals(25565, Types.VAR_INT.readPrimitive(transferOut));
        Assertions.assertEquals(0, Types.VAR_INT.readPrimitive(transferOut));
        Assertions.assertEquals(0, transferOut.readableBytes());

        // SERVERBOUND PLAYER_ACTION: 7 (CANCEL_USE_ITEM) cancelled, 8 -> 7, 9 -> 8
        final ByteBuf cancelAction = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(cancelAction, 7);
        cancelAction.writeLong(0L);
        cancelAction.writeByte(0);
        Types.VAR_INT.writePrimitive(cancelAction, 1);
        Assertions.assertNull(transformPacket(connection, Direction.SERVERBOUND, State.PLAY, ServerboundPackets26_3.PLAYER_ACTION.getId(), cancelAction));

        final ByteBuf swapAction = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(swapAction, 8);
        swapAction.writeLong(0L);
        swapAction.writeByte(0);
        Types.VAR_INT.writePrimitive(swapAction, 2);
        final ByteBuf swapOut = transformPacket(connection, Direction.SERVERBOUND, State.PLAY, ServerboundPackets26_3.PLAYER_ACTION.getId(), swapAction);
        Assertions.assertNotNull(swapOut);
        Assertions.assertEquals(ServerboundPackets26_3.PLAYER_ACTION.getId(), Types.VAR_INT.readPrimitive(swapOut));
        Assertions.assertEquals(7, Types.VAR_INT.readPrimitive(swapOut));

        // DEBUG_ENTITY_VALUE (ENTITY_PATHS = 5) appends VarInt 0
        final ByteBuf debugIn = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(debugIn, 10);
        Types.VAR_INT.writePrimitive(debugIn, 5);
        debugIn.writeBoolean(true);
        debugIn.writeBytes(new byte[]{1, 2, 3, 4}); // dummy path bytes
        final ByteBuf debugOut = transformPacket(connection, Direction.CLIENTBOUND, State.PLAY, ClientboundPackets26_3.DEBUG_ENTITY_VALUE.getId(), debugIn);
        Assertions.assertNotNull(debugOut);
        Assertions.assertEquals(ClientboundPackets26_4.DEBUG_ENTITY_VALUE.getId(), Types.VAR_INT.readPrimitive(debugOut));
        Assertions.assertEquals(10, Types.VAR_INT.readPrimitive(debugOut));
        Assertions.assertEquals(5, Types.VAR_INT.readPrimitive(debugOut));
        Assertions.assertTrue(debugOut.readBoolean());
        Assertions.assertEquals(1, debugOut.readByte());
        Assertions.assertEquals(2, debugOut.readByte());
        Assertions.assertEquals(3, debugOut.readByte());
        Assertions.assertEquals(4, debugOut.readByte());
        Assertions.assertEquals(0, Types.VAR_INT.readPrimitive(debugOut));
        Assertions.assertEquals(0, debugOut.readableBytes());

        // ZombieVillager entity data index 19..21 -> 20..22
        protocol().getEntityRewriter().tracker(connection).addEntity(500, EntityTypes26_4.ZOMBIE_VILLAGER);
        final List<EntityData> data = new ArrayList<>();
        data.add(new EntityData(18, VersionedTypes.V26_3.entityDataTypes().booleanType, false));
        data.add(new EntityData(19, VersionedTypes.V26_3.entityDataTypes().booleanType, true));
        data.add(new EntityData(21, VersionedTypes.V26_3.entityDataTypes().booleanType, true));
        protocol().getEntityRewriter().handleEntityData(500, data, connection);
        Assertions.assertEquals(18, data.get(0).id());
        Assertions.assertEquals(20, data.get(1).id());
        Assertions.assertEquals(22, data.get(2).id());

        // RegistryDataRewriter strips intentionally_empty from animal sound variants & block_transformer
        final CompoundTag cowVariant = new CompoundTag();
        cowVariant.putString("ambient_sound", "minecraft:intentionally_empty");
        cowVariant.putString("hurt_sound", "minecraft:entity.cow.hurt");
        final RegistryEntry[] cowResult = protocol().getRegistryDataRewriter().handle(connection, "minecraft:cow_sound_variant", new RegistryEntry[]{new RegistryEntry("test", cowVariant)});
        final CompoundTag outCow = (CompoundTag) cowResult[0].tag();
        Assertions.assertFalse(outCow.contains("ambient_sound"));
        Assertions.assertEquals("minecraft:entity.cow.hurt", outCow.getString("hurt_sound"));

        final ListTag<CompoundTag> transformerList = new ListTag<>(CompoundTag.class);
        final CompoundTag transformEntry = new CompoundTag();
        transformEntry.putString("sound", "minecraft:intentionally_empty");
        transformerList.add(transformEntry);
        protocol().getRegistryDataRewriter().handle(connection, "minecraft:block_transformer", new RegistryEntry[]{new RegistryEntry("test", transformerList)});
        Assertions.assertFalse(transformEntry.contains("sound"));
    }

    @Test
    void testCommonPlayerSpawnInfoAndFluidTags() {
        final RecordingUserConnection connection = createConnection();
        // Register dimension_type so LOGIN can look up dimension height/name
        final CompoundTag overworld = new CompoundTag();
        overworld.putInt("min_y", -64);
        overworld.putInt("height", 384);
        protocol().getRegistryDataRewriter().handle(connection, "minecraft:dimension_type", new RegistryEntry[]{new RegistryEntry("overworld", overworld)});

        // LOGIN (26.3) -> (26.4): drops seed (long) and isDebug (boolean)
        final ByteBuf loginIn = Unpooled.buffer();
        loginIn.writeInt(42); // entityId
        loginIn.writeBoolean(false); // hardcore
        Types.STRING_ARRAY.write(loginIn, new String[]{"minecraft:overworld"});
        Types.VAR_INT.writePrimitive(loginIn, 20); // maxPlayers
        Types.VAR_INT.writePrimitive(loginIn, 10); // viewDistance
        Types.VAR_INT.writePrimitive(loginIn, 10); // simulationDistance
        loginIn.writeBoolean(false); // reducedDebugInfo
        loginIn.writeBoolean(true); // showDeathScreen
        loginIn.writeBoolean(false); // limitedCrafting
        Types.VAR_INT.writePrimitive(loginIn, 0); // dimensionType
        Types.STRING.write(loginIn, "minecraft:overworld"); // dimension
        loginIn.writeLong(123456789L); // seed (REMOVED in 26.4)
        Types.VAR_INT.writePrimitive(loginIn, 1); // gameType = CREATIVE
        Types.OPTIONAL_VAR_INT.write(loginIn, 0); // previousGameType = SURVIVAL
        loginIn.writeBoolean(true); // isDebug (REMOVED in 26.4)
        loginIn.writeBoolean(true); // isFlat
        loginIn.writeBoolean(false); // no lastDeathLocation
        Types.VAR_INT.writePrimitive(loginIn, 5); // portalCooldown
        Types.VAR_INT.writePrimitive(loginIn, 63); // seaLevel
        loginIn.writeBoolean(false); // enforcesSecureChat

        final ByteBuf loginOut = transformPacket(connection, Direction.CLIENTBOUND, State.PLAY, ClientboundPackets26_3.LOGIN.getId(), loginIn);
        Assertions.assertNotNull(loginOut);
        Assertions.assertEquals(ClientboundPackets26_4.LOGIN.getId(), Types.VAR_INT.readPrimitive(loginOut));
        Assertions.assertEquals(42, loginOut.readInt());
        Assertions.assertFalse(loginOut.readBoolean());
        Assertions.assertArrayEquals(new String[]{"minecraft:overworld"}, Types.STRING_ARRAY.read(loginOut));
        Assertions.assertEquals(20, Types.VAR_INT.readPrimitive(loginOut));
        Assertions.assertEquals(10, Types.VAR_INT.readPrimitive(loginOut));
        Assertions.assertEquals(10, Types.VAR_INT.readPrimitive(loginOut));
        Assertions.assertFalse(loginOut.readBoolean());
        Assertions.assertTrue(loginOut.readBoolean());
        Assertions.assertFalse(loginOut.readBoolean());
        Assertions.assertEquals(0, Types.VAR_INT.readPrimitive(loginOut));
        Assertions.assertEquals("minecraft:overworld", Types.STRING.read(loginOut));
        Assertions.assertEquals(1, Types.VAR_INT.readPrimitive(loginOut)); // gameType immediately after dimension
        Assertions.assertEquals(0, Types.OPTIONAL_VAR_INT.read(loginOut));
        Assertions.assertTrue(loginOut.readBoolean()); // isFlat immediately after previousGameType
        Assertions.assertFalse(loginOut.readBoolean()); // no lastDeathLocation
        Assertions.assertEquals(5, Types.VAR_INT.readPrimitive(loginOut));
        Assertions.assertEquals(63, Types.VAR_INT.readPrimitive(loginOut));
        Assertions.assertFalse(loginOut.readBoolean());
        Assertions.assertEquals(0, loginOut.readableBytes());
        Assertions.assertEquals(42, protocol().getEntityRewriter().tracker(connection).clientEntityId());
        Assertions.assertTrue(protocol().getEntityRewriter().tracker(connection).canInstaBuild());

        // UPDATE_TAGS: fluid tag remaps flowing_water(1) + water(2) -> deduplicated [1], plus injects fluid.swimmable
        final ByteBuf tagsIn = Unpooled.buffer();
        Types.VAR_INT.writePrimitive(tagsIn, 1); // 1 registry
        Types.STRING.write(tagsIn, "minecraft:fluid");
        Types.VAR_INT.writePrimitive(tagsIn, 2); // water, lava
        Types.STRING.write(tagsIn, "minecraft:water");
        Types.VAR_INT_ARRAY_PRIMITIVE.write(tagsIn, new int[]{1, 2});
        Types.STRING.write(tagsIn, "minecraft:lava");
        Types.VAR_INT_ARRAY_PRIMITIVE.write(tagsIn, new int[]{3, 4});

        final ByteBuf tagsOut = transformPacket(connection, Direction.CLIENTBOUND, State.CONFIGURATION, ClientboundConfigurationPackets26_3.UPDATE_TAGS.getId(), tagsIn);
        Assertions.assertNotNull(tagsOut);
        Assertions.assertEquals(ClientboundConfigurationPackets26_4.UPDATE_TAGS.getId(), Types.VAR_INT.readPrimitive(tagsOut));
        final int regCount = Types.VAR_INT.readPrimitive(tagsOut);
        Assertions.assertTrue(regCount >= 1);
        Assertions.assertEquals("minecraft:fluid", Types.STRING.read(tagsOut));
        final int fluidTagCount = Types.VAR_INT.readPrimitive(tagsOut);
        Assertions.assertEquals(3, fluidTagCount); // water, lava, swimmable
        Assertions.assertEquals("minecraft:water", Types.STRING.read(tagsOut));
        Assertions.assertArrayEquals(new int[]{1}, Types.VAR_INT_ARRAY_PRIMITIVE.read(tagsOut));
        Assertions.assertEquals("minecraft:lava", Types.STRING.read(tagsOut));
        Assertions.assertArrayEquals(new int[]{2}, Types.VAR_INT_ARRAY_PRIMITIVE.read(tagsOut));
        Assertions.assertEquals("swimmable", Types.STRING.read(tagsOut));
        Assertions.assertArrayEquals(new int[]{1}, Types.VAR_INT_ARRAY_PRIMITIVE.read(tagsOut));
    }

    private static final class RecordingUserConnection extends UserConnectionImpl {

        private final EmbeddedChannel embeddedChannel;
        private final List<ByteBuf> sentClientbound = new ArrayList<>();

        private RecordingUserConnection() {
            this(new EmbeddedChannel(new ChannelInboundHandlerAdapter()));
        }

        private RecordingUserConnection(final EmbeddedChannel channel) {
            super(channel);
            this.embeddedChannel = channel;
        }

        private void flushScheduled() {
            embeddedChannel.runPendingTasks();
        }

        @Override
        public void sendRawPacket(final ByteBuf packet) {
            sentClientbound.add(packet);
        }

        @Override
        public void scheduleSendRawPacket(final ByteBuf packet) {
            sentClientbound.add(packet);
        }
    }
}
