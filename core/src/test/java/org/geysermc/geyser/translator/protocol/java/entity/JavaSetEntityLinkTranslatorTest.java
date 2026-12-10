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

import org.geysermc.geyser.entity.VanillaEntities;
import org.geysermc.geyser.entity.VanillaEntityType;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.entity.type.LeashKnotEntity;
import org.geysermc.geyser.entity.type.living.animal.farm.PigEntity;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.geysermc.geyser.session.cache.EntityCache;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundSetEntityLinkPacket;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.function.Function;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContextScoreboard.mockContextScoreboard;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class JavaSetEntityLinkTranslatorTest {
    @Test
    void holderSpawnedAfterLink() {
        mockContextScoreboard(context -> {
            PigEntity pig = spawn(context, VanillaEntities.PIG, 2, PigEntity::new);

            context.translate(new JavaSetEntityLinkTranslator(), new ClientboundSetEntityLinkPacket(2, 3));
            assertEquals(-1L, pig.leashHolderBedrockId());

            LeashKnotEntity knot = spawn(context, VanillaEntities.LEASH_KNOT, 3, LeashKnotEntity::new);
            assertEquals(knot.geyserId(), pig.leashHolderBedrockId());

            drain(context);
        });
    }

    @Test
    void unleashBeforeHolderSpawns() {
        mockContextScoreboard(context -> {
            PigEntity pig = spawn(context, VanillaEntities.PIG, 2, PigEntity::new);

            context.translate(new JavaSetEntityLinkTranslator(), new ClientboundSetEntityLinkPacket(2, 3));
            context.translate(new JavaSetEntityLinkTranslator(), new ClientboundSetEntityLinkPacket(2, 0));

            spawn(context, VanillaEntities.LEASH_KNOT, 3, LeashKnotEntity::new);
            assertEquals(-1L, pig.leashHolderBedrockId());

            drain(context);
        });
    }

    @Test
    void twoMobsWaitForOneHolder() {
        mockContextScoreboard(context -> {
            PigEntity pig = spawn(context, VanillaEntities.PIG, 2, PigEntity::new);
            PigEntity otherPig = spawn(context, VanillaEntities.PIG, 4, PigEntity::new);

            context.translate(new JavaSetEntityLinkTranslator(), new ClientboundSetEntityLinkPacket(2, 3));
            context.translate(new JavaSetEntityLinkTranslator(), new ClientboundSetEntityLinkPacket(4, 3));

            LeashKnotEntity knot = spawn(context, VanillaEntities.LEASH_KNOT, 3, LeashKnotEntity::new);
            assertEquals(knot.geyserId(), pig.leashHolderBedrockId());
            assertEquals(knot.geyserId(), otherPig.leashHolderBedrockId());

            drain(context);
        });
    }

    @Test
    void leashedMobRemovedBeforeHolderSpawns() {
        mockContextScoreboard(context -> {
            PigEntity pig = spawn(context, VanillaEntities.PIG, 2, PigEntity::new);
            context.translate(new JavaSetEntityLinkTranslator(), new ClientboundSetEntityLinkPacket(2, 3));
            context.mockOrSpy(EntityCache.class).removeEntity(pig);

            // A new mob with the same Java id must not pick up the old link
            PigEntity newPig = spawn(context, VanillaEntities.PIG, 2, PigEntity::new);
            spawn(context, VanillaEntities.LEASH_KNOT, 3, LeashKnotEntity::new);
            assertEquals(-1L, newPig.leashHolderBedrockId());

            drain(context);
        });
    }

    private static <T extends Entity> T spawn(GeyserMockContext context, VanillaEntityType<T> type, int id,
                                              Function<EntitySpawnContext, T> constructor) {
        EntitySpawnContext spawnContext = EntitySpawnContext.DUMMY_CONTEXT.apply(context.session(), UUID.randomUUID(), type);
        spawnContext.geyserId((long) id);
        spawnContext.javaId(id);
        T entity = constructor.apply(spawnContext);
        context.mockOrSpy(EntityCache.class).spawnEntity(entity);
        return entity;
    }

    private static void drain(GeyserMockContext context) {
        while (context.nextPacket() != null) {
            // Spawn and metadata packets aren't under test
        }
    }
}
