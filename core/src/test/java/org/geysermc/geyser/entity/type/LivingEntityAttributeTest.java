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

package org.geysermc.geyser.entity.type;

import org.cloudburstmc.protocol.bedrock.data.AttributeData;
import org.geysermc.geyser.entity.attribute.GeyserAttributeType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.Attribute;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

/**
 * Java sends both movement speed and flying speed for a living entity, and Bedrock only has one movement
 * attribute. Flying speed must never overwrite the walking speed with it.
 */
class LivingEntityAttributeTest {

    @Test
    void flyingSpeedIsNotSentAsBedrockMovement() {
        mockContext(() -> {
            LivingEntity entity = mock(LivingEntity.class, CALLS_REAL_METHODS);
            List<AttributeData> attributes = new ArrayList<>();

            entity.updateAttribute(new Attribute(AttributeType.Builtin.FLYING_SPEED, 0.4), attributes);

            assertTrue(attributes.isEmpty(), "Flying speed must not be sent as a Bedrock attribute, got: " + attributes);
        });
    }

    @Test
    void movementSpeedIsStillSentAsBedrockMovement() {
        mockContext(() -> {
            LivingEntity entity = mock(LivingEntity.class, CALLS_REAL_METHODS);
            List<AttributeData> attributes = new ArrayList<>();

            entity.updateAttribute(new Attribute(AttributeType.Builtin.MOVEMENT_SPEED, 0.1), attributes);

            assertEquals(1, attributes.size());
            assertEquals("minecraft:movement", attributes.getFirst().getName());
            assertEquals(0.1f, attributes.getFirst().getValue());
        });
    }

    @Test
    void onlyMovementSpeedDrivesBedrockMovement() {
        List<GeyserAttributeType> movement = Arrays.stream(GeyserAttributeType.values())
            .filter(type -> "minecraft:movement".equals(type.getBedrockIdentifier()))
            .toList();

        assertEquals(List.of(GeyserAttributeType.MOVEMENT_SPEED), movement);
    }
}
