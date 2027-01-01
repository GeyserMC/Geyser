/*
 * Copyright (c) 2026 GeyserMC. http://geysermc.org
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 *
 * @author GeyserMC
 * @link https://github.com/GeyserMC/Geyser
 */

package org.geysermc.geyser.translator.protocol.java.entity;

import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.MoveEntityDeltaPacket;
import org.geysermc.geyser.entity.VanillaEntities;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.type.living.animal.farm.PigEntity;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.EntityCache;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundMoveEntityPosPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundMoveEntityPosRotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundMoveEntityRotPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundRotateHeadPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockSession;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * A mob's rotation and head rotation go out in the same movement packet as its position, once per tick.
 */
public class JavaEntityRotationMergeTest {
    private static final int PIG_ID = 2;

    @Test
    void walkingMobSendsOnePacketPerTick() {
        withPig((context, pig, queued) -> {
            // What a server sends for one tick of a walking mob
            context.translate(new JavaMoveEntityPosRotTranslator(),
                new ClientboundMoveEntityPosRotPacket(PIG_ID, true, 0, null, 0.1, 0, 0, 90, 0));
            context.translate(new JavaRotateHeadTranslator(), new ClientboundRotateHeadPacket(PIG_ID, 90));
            pig.tick();

            List<MoveEntityDeltaPacket> moves = moves(context, queued);
            assertEquals(1, moves.size());
            MoveEntityDeltaPacket move = moves.get(0);
            assertTrue(move.getFlags().contains(MoveEntityDeltaPacket.Flag.HAS_X));
            assertTrue(move.getFlags().contains(MoveEntityDeltaPacket.Flag.HAS_YAW));
            assertTrue(move.getFlags().contains(MoveEntityDeltaPacket.Flag.HAS_HEAD_YAW));
            assertEquals(90, move.getHeadYaw());
        });
    }

    @Test
    void headRotationOfStandingMobIsSentNextTick() {
        withPig((context, pig, queued) -> {
            context.translate(new JavaRotateHeadTranslator(), new ClientboundRotateHeadPacket(PIG_ID, 45));
            assertEquals(0, moves(context, queued).size());

            pig.tick();
            List<MoveEntityDeltaPacket> moves = moves(context, queued);
            assertEquals(1, moves.size());
            MoveEntityDeltaPacket move = moves.get(0);
            assertTrue(move.getFlags().contains(MoveEntityDeltaPacket.Flag.HAS_HEAD_YAW));
            assertFalse(move.getFlags().contains(MoveEntityDeltaPacket.Flag.HAS_X));
            // Nothing to interpolate, so the client may smooth the turn
            assertFalse(move.getFlags().contains(MoveEntityDeltaPacket.Flag.TELEPORTING));
            assertEquals(45, move.getHeadYaw());

            pig.tick();
            assertEquals(0, moves(context, queued).size());
        });
    }

    @Test
    void bodyRotationOfStandingMobIsSentNextTick() {
        withPig((context, pig, queued) -> {
            context.translate(new JavaMoveEntityRotTranslator(), new ClientboundMoveEntityRotPacket(PIG_ID, 30, 10, true));
            context.translate(new JavaRotateHeadTranslator(), new ClientboundRotateHeadPacket(PIG_ID, 30));
            pig.tick();

            List<MoveEntityDeltaPacket> moves = moves(context, queued);
            assertEquals(1, moves.size());
            MoveEntityDeltaPacket move = moves.get(0);
            assertTrue(move.getFlags().contains(MoveEntityDeltaPacket.Flag.HAS_YAW));
            assertTrue(move.getFlags().contains(MoveEntityDeltaPacket.Flag.HAS_PITCH));
            assertTrue(move.getFlags().contains(MoveEntityDeltaPacket.Flag.HAS_HEAD_YAW));
        });
    }

    @Test
    void rotationIsKeptWhenTwoMovesArriveBeforeTheTick() {
        withPig((context, pig, queued) -> {
            // Packets of two server ticks can arrive together; the second one carries the rotation set by the first
            context.translate(new JavaMoveEntityPosRotTranslator(),
                new ClientboundMoveEntityPosRotPacket(PIG_ID, true, 0, null, 0.1, 0, 0, 90, 0));
            context.translate(new JavaMoveEntityPosTranslator(),
                new ClientboundMoveEntityPosPacket(PIG_ID, true, 0, null, 0.1, 0, 0));
            pig.tick();

            List<MoveEntityDeltaPacket> moves = moves(context, queued);
            assertEquals(1, moves.size());
            assertTrue(moves.get(0).getFlags().contains(MoveEntityDeltaPacket.Flag.HAS_YAW));
            assertEquals(90, moves.get(0).getYaw());
        });
    }

    @Test
    void rotationIsSentAtOnceWhileTheClientControlsAVehicle() {
        withPig((context, pig, queued) -> {
            when(context.session().isInClientPredictedVehicle()).thenReturn(true);
            context.translate(new JavaRotateHeadTranslator(), new ClientboundRotateHeadPacket(PIG_ID, 45));

            List<MoveEntityDeltaPacket> moves = moves(context, queued);
            assertEquals(1, moves.size());
            assertTrue(moves.get(0).getFlags().contains(MoveEntityDeltaPacket.Flag.HAS_HEAD_YAW));
        });
    }

    private interface PigTest {
        void run(GeyserMockContext context, PigEntity pig, List<BedrockPacket> queued);
    }

    private static void withPig(PigTest test) {
        mockSession(context -> {
            GeyserSession session = context.session();
            List<BedrockPacket> queued = new ArrayList<>();
            when(session.getQueuedImmediatelyPackets()).thenReturn(queued);
            when(session.getPlayerEntity().position()).thenReturn(Vector3f.ZERO);

            EntitySpawnContext spawnContext = EntitySpawnContext.DUMMY_CONTEXT.apply(session, UUID.randomUUID(), VanillaEntities.PIG);
            spawnContext.geyserId((long) PIG_ID);
            spawnContext.javaId(PIG_ID);
            PigEntity pig = new PigEntity(spawnContext);
            context.mockOrSpy(EntityCache.class).spawnEntity(pig);
            drain(context, queued::add);
            queued.clear();

            test.run(context, pig, queued);
        });
    }

    /**
     * @return the movement packets sent or queued since the last call, which are then forgotten
     */
    private static List<MoveEntityDeltaPacket> moves(GeyserMockContext context, List<BedrockPacket> queued) {
        List<BedrockPacket> all = new ArrayList<>();
        drain(context, all::add);
        all.addAll(queued);
        queued.clear();
        List<MoveEntityDeltaPacket> moves = new ArrayList<>();
        for (BedrockPacket packet : all) {
            if (packet instanceof MoveEntityDeltaPacket move) {
                moves.add(move);
            }
        }
        return moves;
    }

    private static void drain(GeyserMockContext context, Consumer<BedrockPacket> sink) {
        BedrockPacket packet;
        while ((packet = context.nextPacket()) != null) {
            sink.accept(packet);
        }
    }
}
