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

import org.cloudburstmc.math.vector.Vector3d;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.PredictionType;
import org.cloudburstmc.protocol.bedrock.packet.CorrectPlayerMovePredictionPacket;
import org.geysermc.geyser.entity.VanillaEntities;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.type.living.animal.horse.HorseEntity;
import org.geysermc.geyser.entity.type.player.SessionPlayerEntity;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundMoveEntityPosPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundMoveVehiclePacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundTeleportEntityPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundMoveVehiclePacket;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.UUID;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockSession;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class JavaTeleportEntityTranslatorTest {
    @ParameterizedTest
    @ValueSource(ints = {1, 64, 65, 80})
    void staleVehicleInputCannotUndoTeleport(int distance) {
        mockSession(context -> {
            var session = context.session();
            var player = new SessionPlayerEntity(session);
            when(session.getPlayerEntity()).thenReturn(player);
            when(session.isInClientPredictedVehicle()).thenReturn(true);
            var spawn = EntitySpawnContext.DUMMY_CONTEXT.apply(session, UUID.randomUUID(), VanillaEntities.HORSE);
            spawn.geyserId(2L);
            spawn.javaId(2);
            var horse = new HorseEntity(spawn);
            session.getEntityCache().spawnEntity(horse);
            horse.setPassengers(List.of(player));
            player.setVehicle(horse);

            Vector3f origin = horse.position();
            Vector3d target = origin.toDouble().add(distance, 0, 0);
            context.translate(new JavaTeleportEntityTranslator(), new ClientboundTeleportEntityPacket(
                    2, target, Vector3d.ZERO, 0, 0, List.of(), true));

            var correction = context.packets().stream().filter(CorrectPlayerMovePredictionPacket.class::isInstance)
                    .map(CorrectPlayerMovePredictionPacket.class::cast).findFirst().orElseThrow();
            assertEquals(PredictionType.VEHICLE, correction.getPredictionType());
            assertEquals(target.toFloat().up(horse.getOffset()), correction.getPosition());
            assertFalse(player.acceptVehiclePosition(origin));
            assertFalse(player.acceptVehiclePosition(origin));

            verify(session, distance > 64 ? times(1) : never()).sendDownstreamGamePacket(
                    new ServerboundMoveVehiclePacket(target, 0, 0, true));

            context.translate(new JavaMoveEntityPosTranslator(), new ClientboundMoveEntityPosPacket(
                    2, true, 0, false, null, 2, 0, 0));
            assertEquals(target.toFloat(), horse.position());
            assertTrue(player.acceptVehiclePosition(target.toFloat()));
            assertTrue(player.acceptVehiclePosition(target.toFloat().add(2, 0, 0)));

            context.translate(new JavaMoveVehicleTranslator(), new ClientboundMoveVehiclePacket(origin.toDouble(), 90, 0));
            assertEquals(origin, horse.position());
            verify(session).sendDownstreamGamePacket(new ServerboundMoveVehiclePacket(origin.toDouble(), 90, 0, false));
            assertFalse(player.acceptVehiclePosition(target.toFloat()));
            assertTrue(player.acceptVehiclePosition(origin));
        });
    }
}
