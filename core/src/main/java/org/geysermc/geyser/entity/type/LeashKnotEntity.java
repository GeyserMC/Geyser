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

package org.geysermc.geyser.entity.type;

import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.util.InteractionResult;
import org.geysermc.geyser.util.InteractiveTag;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;

public class LeashKnotEntity extends Entity {

    public LeashKnotEntity(EntitySpawnContext context) {
        // Position is incorrect by default
        super(context.position(context.position().add(0.5f, 0.25f, 0.5f)));
    }

    @Override
    protected InteractiveTag testInteraction(Hand hand) {
        InteractiveTag tag = super.testInteraction(hand);
        if (tag != InteractiveTag.NONE) {
            return tag;
        }

        // Java ties the player's leashed mobs to the knot first; if there are none, it gives the knot's mobs to the
        // player unless they are sneaking (MojMap LeashFenceKnotEntity#interact)
        long playerId = session.getPlayerEntity().geyserId();
        for (Entity entity : session.getEntityCache().getEntitiesUnsafe().values()) {
            if (entity instanceof Leashable leashable && leashable.leashHolderBedrockId() == playerId) {
                return InteractiveTag.NONE;
            }
        }
        return !session.isSneaking() && hasLeashesToDrop() ? InteractiveTag.RETRIEVE : InteractiveTag.NONE;
    }

    @Override
    public InteractionResult interact(Hand hand) {
        // The Java client leaves everything to the server
        return InteractionResult.SUCCESS;
    }
}
