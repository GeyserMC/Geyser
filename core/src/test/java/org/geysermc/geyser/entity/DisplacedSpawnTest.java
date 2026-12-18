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

package org.geysermc.geyser.entity;

import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.packet.AddEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.MoveEntityAbsolutePacket;
import org.cloudburstmc.protocol.bedrock.packet.MoveEntityDeltaPacket;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.entity.type.ThrowableItemEntity;
import org.geysermc.geyser.entity.type.living.animal.farm.PigEntity;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.EntityCache;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockSession;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * Entities the Java server tracks beyond the area the Bedrock client has loaded are spawned closer to the player,
 * see {@link Entity#spawnPosition(Vector3f)}. These tests cover sending their real position afterwards.
 */
public class DisplacedSpawnTest {
    // Client render distance of 4 chunks: the client holds entities up to 64 blocks away
    private static final Vector3f FAR = Vector3f.from(200, 64, 0);

    @Test
    void stationaryEntityGetsRealPositionWhenPlayerApproaches() {
        mockSession(context -> {
            AtomicReference<Vector3f> player = renderDistance(context, Vector3f.from(0, 64, 0));

            PigEntity pig = spawn(context, VanillaEntities.PIG, 2, PigEntity::new, FAR);
            AddEntityPacket spawn = assertInstanceOf(AddEntityPacket.class, context.nextPacket());
            assertEquals(48, spawn.getPosition().getX(), 0.001);
            drain(context);

            // Still out of the loaded area: the client would discard it at its real position
            entityCache(context).correctDisplacedEntities();
            assertNull(context.nextPacket());

            player.set(Vector3f.from(180, 64, 0));
            entityCache(context).correctDisplacedEntities();
            MoveEntityAbsolutePacket move = assertInstanceOf(MoveEntityAbsolutePacket.class, context.nextPacket());
            assertEquals(pig.geyserId(), move.getRuntimeEntityId());
            assertEquals(200, move.getPosition().getX(), 0.001);
            assertEquals(0, move.getPosition().getZ(), 0.001);

            // Sent once
            entityCache(context).correctDisplacedEntities();
            assertNull(context.nextPacket());
        });
    }

    @Test
    void entityInsideLoadedAreaIsNotMoved() {
        mockSession(context -> {
            renderDistance(context, Vector3f.from(0, 64, 0));

            spawn(context, VanillaEntities.PIG, 2, PigEntity::new, Vector3f.from(30, 64, 0));
            AddEntityPacket spawn = assertInstanceOf(AddEntityPacket.class, context.nextPacket());
            assertEquals(30, spawn.getPosition().getX(), 0.001);
            drain(context);

            entityCache(context).correctDisplacedEntities();
            assertNull(context.nextPacket());
        });
    }

    @Test
    void removedEntityIsNotMoved() {
        mockSession(context -> {
            AtomicReference<Vector3f> player = renderDistance(context, Vector3f.from(0, 64, 0));

            PigEntity pig = spawn(context, VanillaEntities.PIG, 2, PigEntity::new, FAR);
            entityCache(context).removeEntity(pig);
            drain(context);

            player.set(Vector3f.from(180, 64, 0));
            entityCache(context).correctDisplacedEntities();
            assertNull(context.nextPacket());
        });
    }

    @Test
    void projectilePositionSyncSendsRealPosition() {
        mockSession(context -> {
            renderDistance(context, Vector3f.from(0, 64, 0));
            List<BedrockPacket> immediatePackets = new ArrayList<>();
            when(context.session().getQueuedImmediatelyPackets()).thenReturn(immediatePackets);

            ThrowableItemEntity snowball = spawn(context, VanillaEntities.SNOWBALL, 2, ThrowableItemEntity::new, FAR);
            AddEntityPacket spawn = assertInstanceOf(AddEntityPacket.class, context.nextPacket());
            assertEquals(48, spawn.getPosition().getX(), 0.001);

            // A position sync from the Java server, with the position it already had
            snowball.moveAbsolute(FAR, 0, 0, true, false);
            assertEquals(1, immediatePackets.size());
            MoveEntityDeltaPacket move = assertInstanceOf(MoveEntityDeltaPacket.class, immediatePackets.getFirst());
            assertTrue(move.getFlags().contains(MoveEntityDeltaPacket.Flag.HAS_X));
            assertEquals(200, move.getX(), 0.001);
        });
    }

    /**
     * Server render distance 8, client render distance 4, player spawned at the given position.
     */
    private static AtomicReference<Vector3f> renderDistance(GeyserMockContext context, Vector3f position) {
        GeyserSession session = context.session();
        when(session.getServerRenderDistance()).thenReturn(8);
        when(session.getClientRenderDistance()).thenReturn(4);
        when(session.isSpawned()).thenReturn(true);
        AtomicReference<Vector3f> player = new AtomicReference<>(position);
        when(session.getPlayerEntity().position()).thenAnswer(invocation -> player.get());
        return player;
    }

    private static void drain(GeyserMockContext context) {
        while (context.nextPacket() != null) {
            // Packets sent alongside the spawn
        }
    }

    private static EntityCache entityCache(GeyserMockContext context) {
        return context.mockOrSpy(EntityCache.class);
    }

    private static <T extends Entity> T spawn(GeyserMockContext context, VanillaEntityType<T> type, int id,
                                              Function<EntitySpawnContext, T> constructor, Vector3f position) {
        EntitySpawnContext spawnContext = EntitySpawnContext.DUMMY_CONTEXT.apply(context.session(), UUID.randomUUID(), type);
        spawnContext.geyserId((long) id);
        spawnContext.javaId(id);
        spawnContext.position(position);
        T entity = constructor.apply(spawnContext);
        entityCache(context).spawnEntity(entity);
        return entity;
    }
}
