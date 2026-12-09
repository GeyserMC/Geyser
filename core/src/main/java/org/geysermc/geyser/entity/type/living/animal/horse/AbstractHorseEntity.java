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

package org.geysermc.geyser.entity.type.living.animal.horse;

import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.AttributeData;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType;
import org.cloudburstmc.protocol.bedrock.packet.EntityEventPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateAttributesPacket;
import org.geysermc.geyser.entity.attribute.GeyserAttributeType;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.type.living.animal.AnimalEntity;
import org.geysermc.geyser.entity.vehicle.ClientVehicle;
import org.geysermc.geyser.entity.vehicle.HorseVehicleComponent;
import org.geysermc.geyser.entity.vehicle.VehicleComponent;
import org.geysermc.geyser.input.InputLocksFlag;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.session.cache.tags.ItemTag;
import org.geysermc.geyser.session.cache.tags.Tag;
import org.geysermc.geyser.util.InteractionResult;
import org.geysermc.geyser.util.InteractiveTag;
import org.geysermc.mcprotocollib.protocol.data.game.entity.EquipmentSlot;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.Attribute;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.ByteEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.Equippable;

public class AbstractHorseEntity extends AnimalEntity implements ClientVehicle {

    private final HorseVehicleComponent vehicleComponent = new HorseVehicleComponent(this);

    public AbstractHorseEntity(EntitySpawnContext context) {
        super(context);

        // Specifies the size of the entity's inventory. Required to place slots in the entity.
        metadata.put(EntityDataTypes.CONTAINER_SIZE, getContainerBaseSize());

        setFlag(EntityFlag.WASD_CONTROLLED, true);
    }

    protected int getContainerBaseSize() {
        return 2;
    }

    @Override
    public void spawnEntity() {
        super.spawnEntity();

        // Add horse jump strength attribute to allow donkeys and mules to jump, if they don't send the attribute themselves.
        // Confirmed broken without this code by making a new donkey in vanilla 1.17.1
        // The spawn packet does have an attributes section, but adding the jump strength property there causes the
        // donkey to jump very high.
        UpdateAttributesPacket attributesPacket = new UpdateAttributesPacket();
        attributesPacket.setRuntimeEntityId(geyserId);
        attributesPacket.getAttributes().add(GeyserAttributeType.HORSE_JUMP_STRENGTH.getAttribute(0.5f, 2));
        session.sendUpstreamPacket(attributesPacket);
    }

    @Override
    public void updateSaddled(boolean saddled) {
        // Shows the jump meter
        setFlag(EntityFlag.CAN_POWER_JUMP, saddled);
        super.updateSaddled(saddled);

        if (this.passengers.contains(session.getPlayerEntity())) {
            // We want to allow player to press jump again if pressing jump doesn't dismount the entity.
            this.session.setLockInput(InputLocksFlag.JUMP, this.doesJumpDismount());
            this.session.updateInputLocks();
        }
    }

    @Override
    protected AttributeData calculateAttribute(Attribute javaAttribute, GeyserAttributeType type) {
        AttributeData attributeData = super.calculateAttribute(javaAttribute, type);
        if (javaAttribute.getType() == AttributeType.Builtin.JUMP_STRENGTH) {
            vehicleComponent.setHorseJumpStrength(attributeData.getValue());
        }
        return attributeData;
    }

    @Override
    public boolean doesJumpDismount() {
        return !this.getFlag(EntityFlag.SADDLED);
    }

    public void setHorseFlags(ByteEntityMetadata entityMetadata) {
        byte xd = entityMetadata.getPrimitiveValue();
        boolean tamed = (xd & 0x02) == 0x02;
        setFlag(EntityFlag.TAMED, tamed);
        setFlag(EntityFlag.EATING, (xd & 0x10) == 0x10);
        setFlag(EntityFlag.STANDING, (xd & 0x20) == 0x20);

        // HorseFlags
        // Bred 0x10
        // Eating 0x20
        // Open mouth 0x80
        int horseFlags = 0x0;
        horseFlags = (xd & 0x40) == 0x40 ? horseFlags | 0x80 : horseFlags;

        // Only set eating when we don't have mouth open so a player interaction doesn't trigger the eating animation
        horseFlags = (xd & 0x10) == 0x10 && (xd & 0x40) != 0x40 ? horseFlags | 0x20 : horseFlags;

        // Set the flags into the horse flags
        metadata.put(EntityDataTypes.HORSE_FLAGS, horseFlags);

        // Send the eating particles
        // We use the wheat metadata as static particles since Java
        // doesn't send over what item was used to feed the horse
        if ((xd & 0x40) == 0x40) {
            EntityEventPacket entityEventPacket = new EntityEventPacket();
            entityEventPacket.setRuntimeEntityId(geyserId);
            entityEventPacket.setType(EntityEventType.EATING_ITEM);
            entityEventPacket.setData(session.getItemMappings().getStoredItems().wheat().getBedrockDefinition().getRuntimeId() << 16);
            session.sendUpstreamPacket(entityEventPacket);
        }

        // Set container type if tamed
        metadata.put(EntityDataTypes.CONTAINER_TYPE, tamed ? (byte) ContainerType.HORSE.getId() : (byte) 0);
    }

    @Override
    @Nullable
    protected Tag<Item> getFoodTag() {
        return ItemTag.HORSE_FOOD;
    }

    @NonNull
    @Override
    protected InteractiveTag testMobInteraction(@NonNull Hand hand, @NonNull GeyserItemStack itemInHand) {
        return testHorseInteraction(hand, itemInHand);
    }

    @NonNull
    protected final InteractiveTag testHorseInteraction(@NonNull Hand hand, @NonNull GeyserItemStack itemInHand) {
        if (canUseHeldItem() && !itemInHand.isEmpty()) {
            if (canEat(itemInHand)) {
                return InteractiveTag.FEED;
            }

            if (!getFlag(EntityFlag.TAMED)) {
                // Horse will become mad
                return InteractiveTag.NONE;
            }

            if (testForChest(itemInHand)) {
                return InteractiveTag.ATTACHCHEST;
            }
        }
        return testAbstractHorseInteraction(hand, itemInHand);
    }

    @NonNull
    @Override
    protected InteractionResult mobInteract(@NonNull Hand hand, @NonNull GeyserItemStack itemInHand) {
        return mobHorseInteract(hand, itemInHand);
    }

    /**
     * MojMap Horse#mobInteract and AbstractChestedHorse#mobInteract
     */
    @NonNull
    protected final InteractionResult mobHorseInteract(@NonNull Hand hand, @NonNull GeyserItemStack itemInHand) {
        if (canUseHeldItem() && !itemInHand.isEmpty()) {
            if (canEat(itemInHand)) {
                if (isBaby() && !session.isPredictingInteraction()) {
                    playEntityEvent(EntityEventType.BABY_ANIMAL_FEED);
                }
                // Eating only happens on the server
                return InteractionResult.CONSUME;
            }

            if (!getFlag(EntityFlag.TAMED)) {
                // Horse will become mad
                return InteractionResult.SUCCESS;
            }

            if (testForChest(itemInHand)) {
                // Attaches the chest
                return InteractionResult.SUCCESS;
            }
        }
        return abstractHorseInteract(hand, itemInHand);
    }

    /**
     * Whether the held item is checked before the interactions every horse has: not while ridden, not when sneaking
     * to open a tamed adult's inventory, and not for a baby while holding a golden dandelion in either hand. Zombie and
     * skeleton horses don't check the golden dandelion, and are the only horses that can't be age locked.
     */
    private boolean canUseHeldItem() {
        boolean isBaby = isBaby();
        boolean opensInventory = !isBaby && getFlag(EntityFlag.TAMED) && session.isSneaking();
        return passengers.isEmpty() && !opensInventory && !(isBaby && canBeAgeLocked() && isHoldingGoldenDandelion());
    }

    /**
     * MojMap AbstractHorse#mobInteract
     */
    protected final InteractionResult abstractHorseInteract(@NonNull Hand hand, @NonNull GeyserItemStack itemInHand) {
        if (!passengers.isEmpty() || isBaby()) {
            return super.mobInteract(hand, itemInHand);
        }
        // Opens the inventory of a tamed horse when sneaking, otherwise equips the held saddle or body armor, or mounts
        return InteractionResult.SUCCESS;
    }

    protected final InteractiveTag testAbstractHorseInteraction(@NonNull Hand hand, @NonNull GeyserItemStack itemInHand) {
        if (!passengers.isEmpty() || isBaby()) {
            return super.testMobInteraction(hand, itemInHand);
        }
        if (getFlag(EntityFlag.TAMED) && session.isSneaking()) {
            return InteractiveTag.OPENCONTAINER;
        }

        Equippable equippable = itemInHand.getComponent(DataComponentTypes.EQUIPPABLE);
        if (equippable != null && isEquippableInSlot(itemInHand, equippable.slot()) && getItemInSlot(equippable.slot()).isEmpty()) {
            if (equippable.slot() == EquipmentSlot.SADDLE && equippable.equipOnInteract()) {
                return InteractiveTag.SADDLE;
            } else if (equippable.slot() == EquipmentSlot.BODY) {
                return this instanceof LlamaEntity ? InteractiveTag.EQUIPCARPET : InteractiveTag.EQUIPHORSEARMOR;
            }
        }
        return InteractiveTag.MOUNT;
    }

    protected boolean testForChest(@NonNull GeyserItemStack itemInHand) {
        return false;
    }

    @Override
    protected boolean canUseSlot(EquipmentSlot slot) {
        if (slot != EquipmentSlot.SADDLE) {
            return super.canUseSlot(slot);
        } else {
            return isAlive() && !isBaby() && getFlag(EntityFlag.TAMED);
        }
    }

    @Override
    public VehicleComponent<?> getVehicleComponent() {
        return this.vehicleComponent;
    }

    @Override
    public Vector3f getRiddenInput(Vector2f input) {
        input = input.mul(0.5f, input.getY() < 0 ? 0.25f : 1.0f);
        return Vector3f.from(input.getX(), 0.0, input.getY());
    }

    @Override
    public float getVehicleSpeed() {
        return vehicleComponent.getMoveSpeed();
    }

    @Override
    public boolean canSimulateMovement() {
        return getFlag(EntityFlag.SADDLED) && !passengers.isEmpty() && passengers.getFirst() == session.getPlayerEntity() && !session.isInClientPredictedVehicle();
    }
}
