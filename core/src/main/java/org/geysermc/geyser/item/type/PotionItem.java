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

package org.geysermc.geyser.item.type;

import net.kyori.adventure.text.Component;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.api.bedrock.client.ClientCapability;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.item.Potion;
import org.geysermc.geyser.item.TooltipOptions;
import org.geysermc.geyser.registry.type.ItemMapping;
import org.geysermc.geyser.registry.type.ItemMappings;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.item.BedrockItemBuilder;
import org.geysermc.geyser.translator.item.CustomItemTranslator;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.PotionContents;

import java.util.Locale;

public class PotionItem extends Item {
    public PotionItem(String javaIdentifier, Builder builder) {
        super(javaIdentifier, builder);
    }

    @Override
    public ItemData.Builder translateToBedrock(GeyserSession session, int count, DataComponents components, ItemMapping mapping, ItemMappings mappings) {
        if (components == null) return super.translateToBedrock(session, count, components, mapping, mappings);
        PotionContents potionContents = components.get(DataComponentTypes.POTION_CONTENTS);
        if (potionContents != null) {
            ItemDefinition customItemDefinition = CustomItemTranslator.getCustomItem(session, count, components, mapping);
            if (customItemDefinition == null) {
                Potion potion = Potion.getByJavaId(potionContents.getPotionId());
                if (potion != null) {
                    return ItemData.builder()
                            .definition(mapping.getBedrockDefinition())
                            .damage(potion.getBedrockId())
                            .count(Math.min(count, BEDROCK_MAX_STACK_SIZE));
                }
                GeyserImpl.getInstance().getLogger().debug("Unknown Java potion: " + potionContents.getPotionId());
            } else {
                return ItemData.builder()
                        .definition(customItemDefinition)
                        .count(Math.min(count, BEDROCK_MAX_STACK_SIZE));
            }
        }
        return super.translateToBedrock(session, count, components, mapping, mappings);
    }

    @Override
    public void translateComponentsToBedrock(@NonNull GeyserSession session, @NonNull DataComponents components, @NonNull TooltipOptions tooltip, @NonNull BedrockItemBuilder builder) {
        super.translateComponentsToBedrock(session, components, tooltip, builder);

        translatePotionColor(session, components, builder);
    }

    @Override
    public @NonNull GeyserItemStack translateToJava(GeyserSession session, @NonNull ItemData itemData, @NonNull ItemMapping mapping, @NonNull ItemMappings mappings) {
        Potion potion = Potion.getByBedrockId(itemData.getDamage());
        GeyserItemStack itemStack = super.translateToJava(session, itemData, mapping, mappings);
        if (potion != null) {
            itemStack.getOrCreateComponents().put(DataComponentTypes.POTION_CONTENTS, potion.toComponent());
        }
        return itemStack;
    }

    @Override
    public boolean ignoreDamage() {
        return true;
    }

    @Override
    public @Nullable Component javaName(@NonNull GeyserSession session, @NonNull DataComponents components) {
        return potionName(session, this, components);
    }

    /**
     * Java names a potion-like item after its potion_contents, and only without one after its item_name
     * (<a href="https://mcsrc.dev/2/26.3/net/minecraft/world/item/PotionItem">PotionItem#getName</a>): its custom
     * potion name, else the potion's own name when the Bedrock client's name for it would be wrong. That's when it has
     * custom effects shown (Geyser lists them below the name), or no potion at all ("Uncraftable ...").
     */
    static @Nullable Component potionName(GeyserSession session, Item item, DataComponents components) {
        // Without potion_contents in the patch, the item's own (empty) potion_contents applies
        PotionContents contents = components.contains(DataComponentTypes.POTION_CONTENTS)
            ? components.get(DataComponentTypes.POTION_CONTENTS)
            : item.getComponent(session.getComponentCache(), DataComponentTypes.POTION_CONTENTS);
        if (contents == null) {
            return components.get(DataComponentTypes.ITEM_NAME);
        }
        String customPotionName = contents.getCustomName();
        if (customPotionName != null) {
            return Component.translatable(item.translationKey() + ".effect." + customPotionName);
        }

        boolean customEffectsShown = !contents.getCustomEffects().isEmpty()
            && TooltipOptions.fromComponents(components).showInTooltip(DataComponentTypes.POTION_CONTENTS);
        if (!customEffectsShown && contents.getPotionId() != -1) {
            return null;
        }
        String potionName;
        Potion potion = Potion.getByJavaId(contents.getPotionId());
        if (potion != null) {
            potionName = potion.name().toLowerCase(Locale.ROOT);
            // The translation is shared by the potion's variants: "long_leaping" uses "leaping"
            if (potionName.startsWith("strong_")) {
                potionName = potionName.substring(7);
            } else if (potionName.startsWith("long_")) {
                potionName = potionName.substring(5);
            }
        } else {
            potionName = "empty";
        }
        return Component.translatable(item.translationKey() + ".effect." + potionName);
    }

    /**
     * Adds a custom potion color for clients that support it.
     *
     * @param session the session that receives the item
     * @param components the components of the item
     * @param builder the builder of the Bedrock item
     */
    static void translatePotionColor(GeyserSession session, DataComponents components, BedrockItemBuilder builder) {
        PotionContents contents = components.get(DataComponentTypes.POTION_CONTENTS);
        if (contents != null && contents.getCustomColor() != -1 && session.client().supports(ClientCapability.POTION_COLORS)) {
            builder.putCompound("geyser", NbtMap.builder().putInt("potion_color", contents.getCustomColor() & 0xFFFFFF).build());
        }
    }
}
