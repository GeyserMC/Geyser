/*
 * Copyright (c) 2019-2026 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.entity.type.living.monster;

import org.geysermc.geyser.entity.properties.type.BooleanProperty;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.impl.IdentifierImpl;

public class FrostbiteEntity extends ZombieEntity {
    /**
     * Picks the ranged arm animation on the Bedrock client. Java doesn't sync it: the server only
     * shows a throw as an ice ball spawning with the frostbite as its owner, followed by a swing.
     */
    public static final BooleanProperty IS_RANGED_MODE_PROPERTY = new BooleanProperty(
        IdentifierImpl.parse("is_ranged_mode"),
        false
    );

    private boolean rangedAttackPending;

    public FrostbiteEntity(EntitySpawnContext context) {
        super(context);
    }

    /**
     * Called when an ice ball owned by this frostbite spawns; the swing that follows is a throw.
     */
    public void markRangedAttack() {
        rangedAttackPending = true;
    }

    @Override
    public boolean useArmSwingAttack() {
        // Runs right before the attack event is sent, so the client sees the mode before the animation starts
        IS_RANGED_MODE_PROPERTY.apply(propertyManager, rangedAttackPending);
        updateBedrockEntityProperties();
        rangedAttackPending = false;
        return true;
    }
}
