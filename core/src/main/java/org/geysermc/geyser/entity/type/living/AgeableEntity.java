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

package org.geysermc.geyser.entity.type.living;

import org.checkerframework.checker.nullness.qual.NonNull;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.util.InteractionResult;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.BooleanEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;

public class AgeableEntity extends CreatureEntity {
    /**
     * MojMap AgeableMob#ageLockParticleTimer after a golden dandelion is used
     */
    public static final int AGE_LOCK_COOLDOWN = 40;

    private boolean ageLocked;
    private int ageLockCooldown;

    public AgeableEntity(EntitySpawnContext context) {
        super(context);
    }

    @Override
    protected void initializeMetadata() {
        super.initializeMetadata();
        // Required as of 1.19.3 Java
        setScale(getAdultSize());
    }

    public void setBaby(BooleanEntityMetadata entityMetadata) {
        boolean isBaby = entityMetadata.getPrimitiveValue();
        setScale(isBaby ? getBabySize() : getAdultSize());
        setFlag(EntityFlag.BABY, isBaby);

        setBoundingBoxHeight(javaDefinition.height() * (isBaby ? getBabySize() : getAdultSize()));
        setBoundingBoxWidth(javaDefinition.width() * (isBaby ? getBabySize() : getAdultSize()));
    }

    public void setAgeLocked(BooleanEntityMetadata entityMetadata) {
        ageLocked = entityMetadata.getPrimitiveValue();
    }

    public boolean canAgeUp() {
        return isBaby() && !ageLocked;
    }

    /**
     * MojMap EntityTypeTags#CANNOT_BE_AGE_LOCKED
     */
    protected boolean canBeAgeLocked() {
        return true;
    }

    protected final boolean canUseGoldenDandelion(GeyserItemStack itemInHand) {
        return itemInHand.is(Items.GOLDEN_DANDELION) && isBaby() && ageLockCooldown == 0 && canBeAgeLocked();
    }

    /**
     * MojMap Player#isHolding, which checks both hands
     */
    protected final boolean isHoldingGoldenDandelion() {
        return session.getPlayerInventory().getItemInHand(Hand.MAIN_HAND).is(Items.GOLDEN_DANDELION)
            || session.getPlayerInventory().getItemInHand(Hand.OFF_HAND).is(Items.GOLDEN_DANDELION);
    }

    @NonNull
    @Override
    protected InteractionResult mobInteract(@NonNull Hand hand, @NonNull GeyserItemStack itemInHand) {
        if (canUseGoldenDandelion(itemInHand)) {
            if (!session.isPredictingInteraction()) {
                // The Java client blocks the next golden dandelion for 40 ticks
                ageLockCooldown = AGE_LOCK_COOLDOWN;
                session.updateInteractiveTag(this);
            }
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(hand, itemInHand);
    }

    @Override
    public void tick() {
        super.tick();
        if (ageLockCooldown > 0 && --ageLockCooldown == 0) {
            session.updateInteractiveTag(this);
        }
    }

    /**
     * The scale that should be used when this entity is not a baby.
     */
    protected float getAdultSize() {
        return 1f;
    }

    /**
     * The scale that should be used when this entity is a baby.
     */
    protected float getBabySize() {
        return 0.5f;
    }

    public boolean isBaby() {
        return getFlag(EntityFlag.BABY);
    }
}
