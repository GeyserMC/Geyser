/*
 * Copyright (c) 2019-2022 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.level.physics;

import net.kyori.adventure.text.Component;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.packet.SetEntityMotionPacket;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.geysermc.geyser.translator.protocol.java.entity.player.JavaPlayerInfoUpdateTranslator;
import org.geysermc.geyser.translator.protocol.java.scoreboard.JavaSetPlayerTeamTranslator;
import org.geysermc.mcprotocollib.protocol.data.game.PlayerListEntry;
import org.geysermc.mcprotocollib.protocol.data.game.PlayerListEntryAction;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;
import org.geysermc.mcprotocollib.protocol.data.game.scoreboard.CollisionRule;
import org.geysermc.mcprotocollib.protocol.data.game.scoreboard.NameTagVisibility;
import org.geysermc.mcprotocollib.protocol.data.game.scoreboard.TeamColor;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundPlayerInfoUpdatePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.scoreboard.ClientboundSetPlayerTeamPacket;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.EnumSet;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockSession;
import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContextScoreboard.spawnPlayerSilently;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.when;

class PlayerPushTest {
    private static void setUpPlayer(GeyserMockContext context) {
        var session = context.session();
        when(session.isSpawned()).thenReturn(true);
        when(session.getGameMode()).thenReturn(GameMode.SURVIVAL);
        var player = session.getPlayerEntity();
        when(player.isAlive()).thenReturn(true);
        when(player.position()).thenReturn(Vector3f.ZERO);
        when(player.getMotion()).thenReturn(Vector3f.ZERO);
        var collisions = context.mock(CollisionManager.class);
        when(session.getCollisionManager()).thenReturn(collisions);
        when(collisions.getPlayerBoundingBox()).thenReturn(new BoundingBox(0, 0.9, 0, 0.6, 1.8, 0.6));
    }

    @Test
    void overlappingPlayerPushesStationaryBedrockPlayer() {
        mockSession(context -> {
            setUpPlayer(context);
            var other = spawnPlayerSilently(context, "Java", 2);
            other.setPosition(Vector3f.from(0.25f, 0, 0));
            context.session().getEntityCache().tickEntities(true);

            var motion = assertInstanceOf(SetEntityMotionPacket.class, context.nextPacket());
            assertEquals(1L, motion.getRuntimeEntityId());
            assertEquals(Vector3f.from(-0.025f, 0, 0), motion.getMotion());
            assertEquals(0, context.packetCount());
        });
    }

    @Test
    void combinesPushesWithoutReplacingExistingMotion() {
        mockSession(context -> {
            setUpPlayer(context);
            when(context.session().getPlayerEntity().getMotion()).thenReturn(Vector3f.from(0.1f, 0.4f, 0));
            spawnPlayerSilently(context, "East", 2).setPosition(Vector3f.from(0.25f, 0, 0));
            spawnPlayerSilently(context, "North", 3).setPosition(Vector3f.from(0, 0, -0.25f));

            context.session().getEntityCache().tickEntities(true);

            var packet = assertInstanceOf(SetEntityMotionPacket.class, context.nextPacket());
            assertEquals(Vector3f.from(0.075f, 0.4f, 0.025f), packet.getMotion());
            assertEquals(0, context.packetCount());
        });
    }

    @Test
    void ignoresNonOverlappingPlayersAndCoincidentCenters() {
        mockSession(context -> {
            setUpPlayer(context);
            var other = spawnPlayerSilently(context, "Java", 2);
            var cache = context.session().getEntityCache();
            other.setPosition(Vector3f.from(0.61f, 0, 0));
            cache.tickEntities(true);
            other.setPosition(Vector3f.from(0.25f, 2, 0));
            cache.tickEntities(true);
            other.setPosition(Vector3f.from(0.005f, 0, 0));
            cache.tickEntities(true);
            assertEquals(0, context.packetCount());
        });
    }

    @Test
    void skipsFrozenTicksClimbingAndSpectators() {
        mockSession(context -> {
            setUpPlayer(context);
            var other = spawnPlayerSilently(context, "Java", 2);
            other.setPosition(Vector3f.from(0.25f, 0, 0));
            var session = context.session();
            var cache = session.getEntityCache();
            cache.tickEntities(false);
            when(session.getPlayerEntity().isOnClimbableBlock()).thenReturn(true);
            cache.tickEntities(true);
            when(session.getPlayerEntity().isOnClimbableBlock()).thenReturn(false);
            when(session.getGameMode()).thenReturn(GameMode.SPECTATOR);
            cache.tickEntities(true);
            when(session.getGameMode()).thenReturn(GameMode.SURVIVAL);

            var entry = new PlayerListEntry(other.uuid());
            var update = new ClientboundPlayerInfoUpdatePacket(EnumSet.of(PlayerListEntryAction.UPDATE_GAME_MODE), new PlayerListEntry[]{entry});
            entry.setGameMode(GameMode.SPECTATOR);
            context.translate(new JavaPlayerInfoUpdateTranslator(), update);
            cache.tickEntities(true);
            assertEquals(0, context.packetCount());

            entry.setGameMode(GameMode.SURVIVAL);
            context.translate(new JavaPlayerInfoUpdateTranslator(), update);
            cache.tickEntities(true);
            assertInstanceOf(SetEntityMotionPacket.class, context.nextPacket());
        });
    }

    @Test
    void oppositePushesCancel() {
        mockSession(context -> {
            setUpPlayer(context);
            spawnPlayerSilently(context, "East", 2).setPosition(Vector3f.from(0.25f, 0, 0));
            spawnPlayerSilently(context, "West", 3).setPosition(Vector3f.from(-0.25f, 0, 0));
            context.session().getEntityCache().tickEntities(true);
            assertEquals(0, context.packetCount());
        });
    }

    @ParameterizedTest
    @CsvSource({
        "NEVER, false, false",
        "PUSH_OWN_TEAM, true, false",
        "PUSH_OWN_TEAM, false, true",
        "PUSH_OTHER_TEAMS, true, true",
        "PUSH_OTHER_TEAMS, false, false"
    })
    void respectsRemoteTeamRule(CollisionRule rule, boolean sameTeam, boolean shouldPush) {
        mockSession(context -> {
            setUpPlayer(context);
            var empty = Component.empty();
            String[] players = sameTeam ? new String[]{"Java", "Tim203"} : new String[]{"Java"};
            context.translate(new JavaSetPlayerTeamTranslator(), new ClientboundSetPlayerTeamPacket("team",
                empty, empty, empty, false, false, NameTagVisibility.ALWAYS, rule, TeamColor.WHITE, players));
            spawnPlayerSilently(context, "Java", 2).setPosition(Vector3f.from(0.25f, 0, 0));
            context.session().getEntityCache().tickEntities(true);
            assertEquals(shouldPush, context.nextPacket() instanceof SetEntityMotionPacket);
        });
    }

    @Test
    void respectsTeamCollisionUpdates() {
        mockSession(context -> {
            setUpPlayer(context);
            var translator = new JavaSetPlayerTeamTranslator();
            var empty = Component.empty();
            context.translate(translator, new ClientboundSetPlayerTeamPacket("team", empty, empty, empty,
                false, false, NameTagVisibility.ALWAYS, CollisionRule.NEVER, TeamColor.WHITE, new String[]{"Tim203"}));
            spawnPlayerSilently(context, "Java", 2).setPosition(Vector3f.from(0.25f, 0, 0));
            var cache = context.session().getEntityCache();
            cache.tickEntities(true);
            assertEquals(0, context.packetCount());

            context.translate(translator, new ClientboundSetPlayerTeamPacket("team", empty, empty, empty,
                false, false, NameTagVisibility.ALWAYS, CollisionRule.ALWAYS, TeamColor.WHITE));
            cache.tickEntities(true);
            assertInstanceOf(SetEntityMotionPacket.class, context.nextPacket());
        });
    }
}
