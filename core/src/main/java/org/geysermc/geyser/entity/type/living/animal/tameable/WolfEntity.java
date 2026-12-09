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

package org.geysermc.geyser.entity.type.living.animal.tameable;

import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.cloudburstmc.protocol.bedrock.packet.UpdateAttributesPacket;
import org.geysermc.geyser.entity.properties.type.StringEnumProperty;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.type.living.animal.VariantIntHolder;
import org.geysermc.geyser.impl.IdentifierImpl;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.item.enchantment.EnchantmentComponent;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.registry.java.JavaRegistries;
import org.geysermc.geyser.registry.java.JavaRegistryKey;
import org.geysermc.geyser.session.cache.tags.ItemTag;
import org.geysermc.geyser.session.cache.tags.Tag;
import org.geysermc.geyser.util.InteractionResult;
import org.geysermc.geyser.util.InteractiveTag;
import org.geysermc.geyser.util.ItemUtils;
import org.geysermc.mcprotocollib.protocol.data.game.entity.EquipmentSlot;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.ByteEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.IntEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.LongEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.HolderSet;

import java.util.Collections;
import java.util.List;

public class WolfEntity extends TameableEntity implements VariantIntHolder {

    public static final StringEnumProperty SOUND_VARIANT = new StringEnumProperty(
        IdentifierImpl.parse("sound_variant"),
        List.of(
            "default",
            "big",
            "cute",
            "grumpy",
            "mad",
            "puglin",
            "sad"
        ),
        null
    );

    private byte collarColor = 14; // Red - default
    private HolderSet repairableItems = null;
    private boolean isCurseOfBinding = false;

    public WolfEntity(EntitySpawnContext context) {
        super(context);
    }

    @Override
    public void setTameableFlags(ByteEntityMetadata entityMetadata) {
        super.setTameableFlags(entityMetadata);
        // Reset wolf color
        if (getFlag(EntityFlag.ANGRY)) {
            metadata.put(EntityDataTypes.COLOR, (byte) 0);
        } else if (getFlag(EntityFlag.TAMED)) {
            updateCollarColor();

            // This fixes tail angle when taming
            UpdateAttributesPacket packet = new UpdateAttributesPacket();
            packet.setRuntimeEntityId(geyserId);
            packet.setAttributes(Collections.singletonList(createHealthAttribute()));
            session.sendUpstreamPacket(packet);
        }
    }

    public void setCollarColor(IntEntityMetadata entityMetadata) {
        collarColor = (byte) entityMetadata.getPrimitiveValue();
        if (!getFlag(EntityFlag.ANGRY) && getFlag(EntityFlag.TAMED)) {
            updateCollarColor();
        }
    }

    private void updateCollarColor() {
        metadata.put(EntityDataTypes.COLOR, collarColor);
        if (ownerBedrockId == 0) {
            // If a color is set and there is no owner entity ID, set one.
            // Otherwise, the entire wolf is set to that color: https://user-images.githubusercontent.com/9083212/99209989-92691200-2792-11eb-911d-9a315c955be9.png
            metadata.put(EntityDataTypes.OWNER_EID, session.getPlayerEntity().geyserId());
        }
    }

    // 1.16+
    public void setWolfAngerTime(LongEntityMetadata entityMetadata) {
        long time = entityMetadata.getPrimitiveValue();
        boolean angry = time > 0 && time - session.getGameTicks() > 0;
        setFlag(EntityFlag.ANGRY, angry);
        metadata.put(EntityDataTypes.COLOR, angry ? (byte) 0 : collarColor);
    }

    @Override
    public JavaRegistryKey<BuiltInVariant> variantRegistry() {
        return JavaRegistries.WOLF_VARIANT;
    }

    @Override
    public void setBedrockVariantId(int bedrockId) {
        metadata.put(EntityDataTypes.VARIANT, bedrockId);
    }

    @Override
    @Nullable
    protected Tag<Item> getFoodTag() {
        return ItemTag.WOLF_FOOD;
    }

    @Override
    public void setBody(GeyserItemStack stack) {
        super.setBody(stack);
        isCurseOfBinding = ItemUtils.hasEffect(session.javaRegistries(), stack, EnchantmentComponent.PREVENT_ARMOR_CHANGE);
        repairableItems = stack.getComponent(DataComponentTypes.REPAIRABLE);
    }

    @Override
    public boolean canBeLeashed() {
        return !getFlag(EntityFlag.ANGRY);
    }

    @Override
    protected boolean canPlayerShearEquipment() {
        return isOwnedBy();
    }

    @NonNull
    @Override
    protected InteractiveTag testMobInteraction(@NonNull Hand hand, @NonNull GeyserItemStack itemInHand) {
        if (!getFlag(EntityFlag.TAMED)) {
            if (itemInHand.is(Items.BONE) && !getFlag(EntityFlag.ANGRY)) {
                return InteractiveTag.TAME;
            }
            return super.testMobInteraction(hand, itemInHand);
        }
        if (canEat(itemInHand) && health < maxHealth) {
            return InteractiveTag.FEED;
        }

        boolean owned = isOwnedBy();
        if (owned && itemInHand.is(session, ItemTag.WOLF_COLLAR_DYES)) {
            return isNewCollarColor(itemInHand) ? InteractiveTag.DYE : super.testMobInteraction(hand, itemInHand);
        }
        if (owned) {
            GeyserItemStack body = getItemInSlot(EquipmentSlot.BODY);
            if (itemInHand.is(Items.SHEARS) && !body.isEmpty()
                    && (!isCurseOfBinding || session.getGameMode().equals(GameMode.CREATIVE))) {
                return InteractiveTag.REMOVEWOLFARMOR;
            }
            if (isEquippableInSlot(itemInHand, EquipmentSlot.BODY) && body.isEmpty() && !isBaby()) {
                return InteractiveTag.EQUIPWOLFARMOR;
            }
            if (canRepairArmor(itemInHand)) {
                return InteractiveTag.REPAIRWOLFARMOR;
            }
        }

        InteractiveTag tag = super.testMobInteraction(hand, itemInHand);
        if (tag == InteractiveTag.NONE && owned) {
            return getFlag(EntityFlag.SITTING) ? InteractiveTag.STAND : InteractiveTag.SIT;
        }
        return tag;
    }

    @NonNull
    @Override
    protected InteractionResult mobInteract(@NonNull Hand hand, @NonNull GeyserItemStack itemInHand) {
        // Taming with a bone only happens on the server
        if (getFlag(EntityFlag.TAMED)) {
            if (canEat(itemInHand) && health < maxHealth) {
                return InteractionResult.SUCCESS;
            }

            boolean owned = isOwnedBy();
            if (!owned || !itemInHand.is(session, ItemTag.WOLF_COLLAR_DYES)) {
                if (owned && isEquippableInSlot(itemInHand, EquipmentSlot.BODY) && getItemInSlot(EquipmentSlot.BODY).isEmpty() && !isBaby()) {
                    return InteractionResult.SUCCESS;
                }
                if (owned && canRepairArmor(itemInHand)) {
                    return InteractionResult.SUCCESS;
                }

                InteractionResult result = super.mobInteract(hand, itemInHand);
                // Toggles sitting
                return !result.consumesAction() && owned ? InteractionResult.SUCCESS : result;
            }

            if (isNewCollarColor(itemInHand)) {
                return InteractionResult.SUCCESS;
            }
        }
        return super.mobInteract(hand, itemInHand);
    }

    private boolean isNewCollarColor(GeyserItemStack itemInHand) {
        Integer dye = itemInHand.getComponent(DataComponentTypes.DYE);
        return dye != null && dye != collarColor;
    }

    private boolean canRepairArmor(GeyserItemStack itemInHand) {
        GeyserItemStack body = getItemInSlot(EquipmentSlot.BODY);
        return getFlag(EntityFlag.SITTING) && !body.isEmpty() && body.isDamaged()
            && repairableItems != null && itemInHand.is(session, repairableItems);
    }

    // Ordered by bedrock id
    public enum BuiltInVariant implements BuiltIn {
        PALE,
        ASHEN,
        BLACK,
        CHESTNUT,
        RUSTY,
        SNOWY,
        SPOTTED,
        STRIPED,
        WOODS
    }
}
