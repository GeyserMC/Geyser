/*
 * Copyright (c) 2024-2026 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.scoreboard.network.util;

import org.cloudburstmc.protocol.bedrock.packet.AddEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.AddPlayerPacket;
import org.geysermc.geyser.entity.VanillaEntities;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.type.living.ArmorStandEntity;
import org.geysermc.geyser.entity.type.player.PlayerEntity;
import org.geysermc.geyser.session.cache.EntityCache;

import java.util.UUID;
import java.util.function.Consumer;

import static org.geysermc.geyser.scoreboard.network.util.AssertUtils.assertNextPacketType;
import static org.geysermc.geyser.scoreboard.network.util.AssertUtils.assertNoNextPacket;
import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockSession;
import static org.mockito.Mockito.spy;

public class GeyserMockContextScoreboard {
    public static void mockContextScoreboard(Consumer<GeyserMockContext> geyserContext) {
        mockSession(context -> {
            geyserContext.accept(context);

            assertNoNextPacket(context);
        });
    }

    public static PlayerEntity spawnPlayerSilently(GeyserMockContext context, String username, long geyserId) {
        var player = spawnPlayer(context, username, geyserId);
        assertNextPacketType(context, AddPlayerPacket.class);
        return player;
    }

    public static ArmorStandEntity spawnArmorStand(GeyserMockContext context, long geyserId) {
        var entitySpawnContext = EntitySpawnContext.DUMMY_CONTEXT.apply(context.session(), UUID.randomUUID(), VanillaEntities.ARMOR_STAND);
        entitySpawnContext.geyserId(geyserId);
        entitySpawnContext.javaId((int) geyserId);
        var armorStand = spy(new ArmorStandEntity(entitySpawnContext));

        var entityCache = context.mockOrSpy(EntityCache.class);
        entityCache.spawnEntity(armorStand);

        assertNextPacketType(context, AddEntityPacket.class);
        return armorStand;
    }

    public static PlayerEntity spawnPlayer(GeyserMockContext context, String username, long geyserId) {
        EntitySpawnContext entitySpawnContext = EntitySpawnContext.DUMMY_CONTEXT.apply(context.session(), UUID.randomUUID(), VanillaEntities.PLAYER);
        entitySpawnContext.geyserId(geyserId);
        entitySpawnContext.javaId((int) geyserId);
        var playerEntity = spy(new PlayerEntity(entitySpawnContext, username, null));

        var entityCache = context.mockOrSpy(EntityCache.class);
        entityCache.addPlayerEntity(playerEntity);
        // called when the player spawns
        entityCache.spawnEntity(playerEntity);

        return playerEntity;
    }
}
