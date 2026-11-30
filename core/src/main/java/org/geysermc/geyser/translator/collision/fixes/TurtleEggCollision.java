/*
 * Copyright (c) 2019-2025 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.translator.collision.fixes;

import lombok.EqualsAndHashCode;
import org.geysermc.geyser.level.block.property.Properties;
import org.geysermc.geyser.level.block.type.BlockState;
import org.geysermc.geyser.level.physics.BoundingBox;
import org.geysermc.geyser.level.physics.Direction;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.collision.BlockCollision;
import org.geysermc.geyser.translator.collision.CollisionRemapper;

@EqualsAndHashCode(callSuper = true)
@CollisionRemapper(regex = "^turtle_egg$", usesParams = true, passDefaultBoxes = true)
public class TurtleEggCollision extends BlockCollision {
    private final boolean multipleEggs;

    public TurtleEggCollision(BlockState state, BoundingBox[] boxes) {
        super(boxes);
        this.multipleEggs = state.getValue(Properties.EGGS) > 1;
    }

    @Override
    protected void correctPosition(GeyserSession session, int x, int y, int z, BoundingBox blockCollision, BoundingBox playerCollision, double ulpX, double ulpZ) {
        // Bedrock's box is always 0.2..0.8 on X/Z.
        if (!this.multipleEggs) {
            // Java's single egg box is 0.1875..0.75, so Bedrock's is 0.0125 narrower on the north and west sides only.
            blockCollision.pushOutOfBoundingBox(playerCollision, Direction.NORTH, 0.0125 + ulpZ);
            blockCollision.pushOutOfBoundingBox(playerCollision, Direction.WEST, 0.0125 + ulpX);
            return;
        }

        // Java's multiple eggs box is 0.0625..0.9375, so push the player out by the 0.1375 difference.
        blockCollision.pushOutOfBoundingBox(playerCollision, Direction.NORTH, 0.1375 + ulpZ);
        blockCollision.pushOutOfBoundingBox(playerCollision, Direction.SOUTH, 0.1375 + ulpZ);
        blockCollision.pushOutOfBoundingBox(playerCollision, Direction.EAST, 0.1375 + ulpX);
        blockCollision.pushOutOfBoundingBox(playerCollision, Direction.WEST, 0.1375 + ulpX);
    }

    @Override
    public double pushUpForTeleport() {
        // Java's box is 0.4375 tall but Bedrock's is 0.45 regardless of egg count,
        // so a player teleported onto the eggs would otherwise end up inside the block on Bedrock.
        return 0.0125;
    }
}
