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

package org.geysermc.geyser.translator.protocol.bedrock;

import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.junit.jupiter.api.Test;

import static org.geysermc.geyser.translator.protocol.bedrock.BedrockInventoryTransactionTranslator.isToolBlockedByOffhandShield;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockInventoryTransactionTranslatorTest {

    @Test
    void rotationTowardsAimsAtTheClickedPoint() {
        Vector3f eye = Vector3f.from(0.3f, 65.62f, -0.8f);
        // Points on the top, side and bottom of blocks around the player
        assertAimsAt(eye, Vector3i.from(2, 63, 3), Vector3f.from(0.25f, 1, 0.75f));
        assertAimsAt(eye, Vector3i.from(-4, 65, 0), Vector3f.from(1, 0.5f, 0.2f));
        assertAimsAt(eye, Vector3i.from(1, 68, -2), Vector3f.from(0.6f, 0, 0.4f));
    }

    private static void assertAimsAt(Vector3f eye, Vector3i block, Vector3f click) {
        Vector2f rotation = BedrockInventoryTransactionTranslator.rotationTowards(eye, block, click.getX(), click.getY(), click.getZ());
        double pitch = Math.toRadians(rotation.getX());
        double yaw = Math.toRadians(rotation.getY());
        // Java's view vector, from Entity#calculateViewVector
        Vector3f direction = Vector3f.from(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        Vector3f target = block.toFloat().add(click.getX(), click.getY(), click.getZ());
        Vector3f expected = target.sub(eye).normalize();
        assertEquals(expected.getX(), direction.getX(), 0.01);
        assertEquals(expected.getY(), direction.getY(), 0.01);
        assertEquals(expected.getZ(), direction.getZ(), 0.01);
    }

    @Test
    void toolWithShieldWhileStanding() {
        assertTrue(isToolBlockedByOffhandShield(false, false, true, true, false));
    }

    @Test
    void sneakingAlreadyWorks() {
        assertFalse(isToolBlockedByOffhandShield(true, false, true, true, false));
    }

    @Test
    void notWhileRiding() {
        assertFalse(isToolBlockedByOffhandShield(false, true, true, true, false));
    }

    @Test
    void onlyToolsThatTransformBlocks() {
        assertFalse(isToolBlockedByOffhandShield(false, false, false, true, false));
    }

    @Test
    void onlyWithAShieldInTheOffhand() {
        assertFalse(isToolBlockedByOffhandShield(false, false, true, false, false));
    }

    @Test
    void interactiveBlocksKeepTheirInteraction() {
        assertFalse(isToolBlockedByOffhandShield(false, false, true, true, true));
    }
}
