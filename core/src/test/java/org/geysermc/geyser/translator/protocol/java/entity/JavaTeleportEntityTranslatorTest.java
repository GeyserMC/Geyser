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
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundTeleportEntityPacket;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.UUID;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockSession;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

public class JavaTeleportEntityTranslatorTest {
    @ParameterizedTest
    @ValueSource(ints = {1, 80})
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

            // A tracking delta based on the old position must not replace the teleport target.
            horse.setPosition(target.toFloat().add(2, 0, 0));
            assertFalse(player.acceptVehiclePosition(horse.position()));
            assertTrue(player.acceptVehiclePosition(target.toFloat()));
            assertTrue(player.acceptVehiclePosition(target.toFloat().add(2, 0, 0)));
        });
    }
}
