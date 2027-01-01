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

package org.geysermc.geyser.level.physics;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.function.DoublePredicate;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CollisionManagerTrimTest {
    /**
     * The swimming height, as Java and Geyser use it
     */
    private static final double SWIM_HEIGHT = 0.6f;
    private static final double CEILING = 65.0;

    /**
     * A ceiling at y=65 above a swimming player, checked the way Java checks it: any overlap counts
     */
    private static DoublePredicate ceilingAbove(double y) {
        return distance -> y + distance + SWIM_HEIGHT > CEILING;
    }

    @Test
    public void headTouchingCeilingStaysBelowIt() {
        inGeyser(() -> {
            // Geyser pushes the box down until its top touches the ceiling
            double y = CEILING - SWIM_HEIGHT;
            assertFalse(y + SWIM_HEIGHT > CEILING);

            // Rounding to five decimals alone would give 64.4, whose top is 2.4e-8 into the ceiling
            assertTrue(64.4 + SWIM_HEIGHT > CEILING);

            double trimmed = CollisionManager.trimY(y, ceilingAbove(y));
            assertEquals(64.39999, trimmed);
            assertFalse(trimmed + SWIM_HEIGHT > CEILING);
        });
    }

    @Test
    public void roundsUpWhenNothingIsAbove() {
        inGeyser(() -> {
            double y = CEILING - SWIM_HEIGHT;
            assertEquals(64.4, CollisionManager.trimY(y, distance -> false));
        });
    }

    @Test
    public void roundingDownDoesNotCheckBlocks() {
        inGeyser(() -> {
            assertEquals(70.12345, CollisionManager.trimY(70.123451, distance -> {
                throw new AssertionError("only checked when rounding up");
            }));
        });
    }

    @Test
    public void exactValuesStayTheSame() {
        inGeyser(() -> {
            assertEquals(70.5, CollisionManager.trimY(70.5, distance -> true));
        });
    }

    @Test
    public void negativeCoordinatesRoundDown() {
        inGeyser(() -> {
            // -64.6 + 0.6f puts the top just past -64.0; a ceiling at -64 makes it round down
            double y = -64.0 - SWIM_HEIGHT;
            double trimmed = CollisionManager.trimY(y, distance -> y + distance + SWIM_HEIGHT > -64.0);
            assertEquals(-64.60001, trimmed);
            assertFalse(trimmed + SWIM_HEIGHT > -64.0);
        });
    }

    /**
     * Loading CollisionManager needs Geyser's registries
     */
    private static void inGeyser(Executable test) {
        mockContext(() -> {
            try {
                test.execute();
            } catch (Throwable e) {
                if (e instanceof Error error) {
                    throw error;
                }
                throw new RuntimeException(e);
            }
        });
    }
}
