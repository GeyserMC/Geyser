/*
 * Copyright (c) 2019-2024 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.translator.item;

import it.unimi.dsi.fastutil.ints.IntList;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.cloudburstmc.protocol.bedrock.data.definitions.BlockDefinition;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.geysermc.geyser.api.block.custom.CustomBlockData;
import org.geysermc.geyser.entity.attribute.GeyserAttributeType;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.item.Potion;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.item.TooltipOptions;
import org.geysermc.geyser.item.components.Rarity;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.item.type.PlayerHeadItem;
import org.geysermc.geyser.item.type.PotionItem;
import org.geysermc.geyser.item.type.TippedArrowItem;
import org.geysermc.geyser.level.block.type.Block;
import org.geysermc.geyser.registry.BlockRegistries;
import org.geysermc.geyser.registry.java.BuiltInJavaRegistries;
import org.geysermc.geyser.registry.type.CustomSkull;
import org.geysermc.geyser.registry.type.ItemMapping;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.skin.SkinManager;
import org.geysermc.geyser.text.ChatColor;
import org.geysermc.geyser.translator.text.MessageTranslator;
import org.geysermc.geyser.util.InventoryUtils;
import org.geysermc.geyser.util.MinecraftKey;
import org.geysermc.mcprotocollib.auth.GameProfile;
import org.geysermc.mcprotocollib.auth.texture.Texture;
import org.geysermc.mcprotocollib.auth.texture.TextureType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.Effect;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.ModifierOperation;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.ResolvableProfile;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.AdventureModePredicate;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.HolderSet;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.ItemAttributeModifiers;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.ItemEnchantments;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.MobEffectDetails;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.MobEffectInstance;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.PotionContents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.WrittenBookContent;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class ItemTranslator {
    /**
     * What the Bedrock client puts in front of the name of every named item stack: italic, plus the colour of its own
     * item rarity, which Geyser doesn't know, so the colour is always sent.
     */
    private static final Style BEDROCK_NAME_STYLE = Style.style(TextDecoration.ITALIC);
    /**
     * What the Bedrock client puts in front of every lore line.
     */
    private static final Style BEDROCK_LORE_STYLE = Style.style(NamedTextColor.DARK_PURPLE, TextDecoration.ITALIC);
    /**
     * What the Bedrock client puts in front of every line of a shulker box's contents.
     */
    private static final Style BEDROCK_CONTENT_LINE_STYLE = Style.style(NamedTextColor.GRAY);
    /**
     * Java shows container content names unstyled; the Bedrock client appends the count right after the name.
     */
    private static final Style JAVA_CONTENT_LINE_STYLE = Style.style(NamedTextColor.WHITE);

    /**
     * The order of these slots is their display order on Java Edition clients
     */
    private static final EnumMap<ItemAttributeModifiers.EquipmentSlotGroup, String> SLOT_NAMES;
    private static final ItemAttributeModifiers.EquipmentSlotGroup[] ARMOR_SLOT_NAMES = new ItemAttributeModifiers.EquipmentSlotGroup[] {
        ItemAttributeModifiers.EquipmentSlotGroup.HEAD,
        ItemAttributeModifiers.EquipmentSlotGroup.CHEST,
        ItemAttributeModifiers.EquipmentSlotGroup.LEGS,
        ItemAttributeModifiers.EquipmentSlotGroup.FEET
    };
    private static final DecimalFormat ATTRIBUTE_FORMAT = new DecimalFormat("0.#####");
    private static final Key BASE_ATTACK_DAMAGE_ID = MinecraftKey.key("base_attack_damage");
    private static final Key BASE_ATTACK_SPEED_ID = MinecraftKey.key("base_attack_speed");

    static {
        // Maps slot groups to their respective translation names, ordered in their Java edition order in the item tooltip
        SLOT_NAMES = new EnumMap<>(ItemAttributeModifiers.EquipmentSlotGroup.class);
        SLOT_NAMES.put(ItemAttributeModifiers.EquipmentSlotGroup.ANY, "any");
        SLOT_NAMES.put(ItemAttributeModifiers.EquipmentSlotGroup.MAIN_HAND, "mainhand");
        SLOT_NAMES.put(ItemAttributeModifiers.EquipmentSlotGroup.OFF_HAND, "offhand");
        SLOT_NAMES.put(ItemAttributeModifiers.EquipmentSlotGroup.HAND, "hand");
        SLOT_NAMES.put(ItemAttributeModifiers.EquipmentSlotGroup.FEET, "feet");
        SLOT_NAMES.put(ItemAttributeModifiers.EquipmentSlotGroup.LEGS, "legs");
        SLOT_NAMES.put(ItemAttributeModifiers.EquipmentSlotGroup.CHEST, "chest");
        SLOT_NAMES.put(ItemAttributeModifiers.EquipmentSlotGroup.HEAD, "head");
        SLOT_NAMES.put(ItemAttributeModifiers.EquipmentSlotGroup.ARMOR, "armor");
        SLOT_NAMES.put(ItemAttributeModifiers.EquipmentSlotGroup.BODY, "body");
    }

    private final static List<Item> GLINT_PRESENT = List.of(Items.ENCHANTED_GOLDEN_APPLE, Items.EXPERIENCE_BOTTLE, Items.WRITTEN_BOOK,
        Items.NETHER_STAR, Items.ENCHANTED_BOOK, Items.END_CRYSTAL);

    private static final List<Effect> NEGATIVE_EFFECTS = List.of(
        Effect.SLOWNESS,
        Effect.MINING_FATIGUE,
        Effect.INSTANT_DAMAGE,
        Effect.NAUSEA,
        Effect.BLINDNESS,
        Effect.HUNGER,
        Effect.WEAKNESS,
        Effect.POISON,
        Effect.WITHER,
        Effect.LEVITATION,
        Effect.UNLUCK,
        Effect.DARKNESS,
        Effect.WIND_CHARGED,
        Effect.WEAVING,
        Effect.OOZING,
        Effect.INFESTED
    );

    private ItemTranslator() {
    }

    public static ItemStack translateToJava(GeyserSession session, ItemData data) {
        if (data == null) {
            return new ItemStack(Items.AIR_ID);
        }

        ItemMapping bedrockItem = session.getItemMappings().getMapping(data);
        Item javaItem = bedrockItem.getJavaItem();

        GeyserItemStack itemStack = javaItem.translateToJava(session, data, bedrockItem, session.getItemMappings());

        NbtMap nbt = data.getTag();
        if (nbt != null && !nbt.isEmpty()) {
            // translateToJava may have added components
            DataComponents components = itemStack.getOrCreateComponents();
            javaItem.translateNbtToJava(session, nbt, components, bedrockItem);
            if (!components.getDataComponents().isEmpty()) {
                itemStack.setComponents(components);
            }
        }
        return itemStack.getItemStack();
    }

    public static ItemData.@NonNull Builder translateToBedrock(GeyserSession session, int javaId, int count, DataComponents components) {
        ItemMapping bedrockItem = session.getItemMappings().getMapping(javaId);
        if (bedrockItem == ItemMapping.AIR) {
            session.getGeyser().getLogger().debug("ItemMapping returned air: " + javaId);
            return ItemData.builder();
        }
        return translateToBedrock(session, BuiltInJavaRegistries.ITEM.getOrThrow(javaId), bedrockItem, count, components);
    }

    @NonNull
    public static ItemData translateToBedrock(GeyserSession session, ItemStack stack) {
        if (InventoryUtils.isEmpty(stack)) {
            return ItemData.AIR;
        }

        ItemMapping bedrockItem = session.getItemMappings().getMapping(stack);
        if (bedrockItem == ItemMapping.AIR) {
            session.getGeyser().getLogger().debug("ItemMapping returned air: " + stack);
            return ItemData.AIR;
        }
        // Java item needs to be loaded separately. The mapping for tipped arrow would
        return translateToBedrock(session, BuiltInJavaRegistries.ITEM.getOrThrow(stack.getId()), bedrockItem, stack.getAmount(), stack.getDataComponentsPatch())
                .build();
    }

    @NonNull
    public static ItemData translateToBedrock(GeyserSession session, @NonNull GeyserItemStack stack) {
        if (stack.isEmpty()) {
            return ItemData.AIR;
        }

        ItemMapping bedrockItem = session.getItemMappings().getMapping(stack.getJavaId());
        if (bedrockItem == ItemMapping.AIR) {
            session.getGeyser().getLogger().debug("ItemMapping returned air: " + stack);
            return ItemData.AIR;
        }

        return translateToBedrock(session, stack.asItem(), bedrockItem, stack.getAmount(), stack.getComponents())
                .build();
    }

    public static ItemData.@NonNull Builder translateToBedrock(GeyserSession session, Item javaItem, ItemMapping bedrockItem, int count, @Nullable DataComponents customComponents) {
        BedrockItemBuilder nbtBuilder = new BedrockItemBuilder();

        // Populates default components that aren't sent over the network
        DataComponents components = javaItem.gatherComponents(session.getComponentCache(), customComponents);
        TooltipOptions tooltip = TooltipOptions.fromComponents(components);

        // Translate item-specific components
        javaItem.translateComponentsToBedrock(session, components, tooltip, nbtBuilder);

        String customName = getCustomName(session, customComponents, bedrockItem, false, false);
        if (customName != null) {
            PotionContents potionContents = components.get(DataComponentTypes.POTION_CONTENTS);
            // Make custom effect information visible when shown in tooltip
            if (potionContents != null && tooltip.showInTooltip(DataComponentTypes.POTION_CONTENTS)) {
                // Add to the name (use '\n' to wrap lines) instead of the lore
                // to make it show in HUD like the effect information of vanilla Bedrock potion
                customName += getPotionEffectInfo(potionContents,
                    components.getOrDefault(DataComponentTypes.POTION_DURATION_SCALE, 1f), 1000.0f / session.getMillisecondsPerTick(), session.locale());
            }

            nbtBuilder.setCustomName(customName);
        }

        if (customComponents != null) {
            ItemAttributeModifiers attributeModifiers = customComponents.get(DataComponentTypes.ATTRIBUTE_MODIFIERS);
            if (attributeModifiers != null && tooltip.showInTooltip(DataComponentTypes.ATTRIBUTE_MODIFIERS)) {
                // only add if attribute modifiers do not indicate to hide them
                addAttributeLore(session, attributeModifiers, nbtBuilder, session.locale());
            }
        }

        if (components.contains(DataComponentTypes.UNBREAKABLE) && tooltip.showInTooltip(DataComponentTypes.UNBREAKABLE)) {
            nbtBuilder.getOrCreateLore().add(
                MessageTranslator.convertMessage(
                    Component.text()
                        .resetStyle()
                        .color(NamedTextColor.BLUE)
                        .append(Component.translatable("item.unbreakable"))
                        .build(),
                    session.locale()
                )
            );
        }

        if (session.isAdvancedTooltips() && !TooltipOptions.hideTooltip(components)) {
            addAdvancedTooltips(components, nbtBuilder, javaItem, session.locale());
        }

        // Add enchantment override. We can't remove it - enchantments would stop showing - but we can add it.
        if (components.getOrDefault(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, false) && !GLINT_PRESENT.contains(javaItem)) {
            NbtMapBuilder nbtMapBuilder = nbtBuilder.getOrCreateNbt();
            nbtMapBuilder.putIfAbsent("ench", NbtList.EMPTY);
        }

        ItemData.Builder builder = javaItem.translateToBedrock(session, count, components, bedrockItem, session.getItemMappings());
        // Finalize the Bedrock NBT
        builder.tag(nbtBuilder.build());
        if (bedrockItem.isBlock()) {
            CustomBlockData customBlockData = BlockRegistries.CUSTOM_BLOCK_ITEM_OVERRIDES.getOrDefault(
                    bedrockItem.getJavaItem().javaKey().asString(), null);
            if (customBlockData != null) {
                translateCustomBlock(customBlockData, session, builder);
            } else {
                builder.blockDefinition(bedrockItem.getBedrockBlockDefinition());
            }
        }

        if (bedrockItem.getJavaItem().equals(Items.PLAYER_HEAD)) {
            translatePlayerHead(session, components.get(DataComponentTypes.PROFILE), builder);
        }

        translateCustomItem(session, count, components, builder, bedrockItem);

        // Translate the canDestroy and canPlaceOn Java components
        AdventureModePredicate canDestroy = components.get(DataComponentTypes.CAN_BREAK);
        AdventureModePredicate canPlaceOn = components.get(DataComponentTypes.CAN_PLACE_ON);
        String[] canBreak = getCanModify(session, canDestroy);
        String[] canPlace = getCanModify(session, canPlaceOn);
        if (canBreak != null) {
            builder.canBreak(canBreak);
        }
        if (canPlace != null) {
            builder.canPlace(canPlace);
        }

        return builder;
    }

    /**
     * Bedrock Edition does not see attribute modifiers like Java Edition does,
     * so we add them as lore instead.
     *
     * @param modifiers the attribute modifiers of the ItemStack
     * @param language the locale of the player
     */
    private static void addAttributeLore(GeyserSession session, ItemAttributeModifiers modifiers, BedrockItemBuilder builder, String language) {
        // maps each slot to the modifiers applied when in such slot
        Map<ItemAttributeModifiers.EquipmentSlotGroup, List<String>> slotsToModifiers = new HashMap<>();
        for (ItemAttributeModifiers.Entry entry : modifiers.getModifiers()) {
            // convert the modifier tag to a lore entry
            String loreEntry = attributeToLore(session, entry.getAttribute(), entry.getModifier(), entry.getDisplay(), language);
            if (loreEntry == null) {
                continue; // invalid, failed, or hidden
            }

            slotsToModifiers.computeIfAbsent(entry.getSlot(), s -> new ArrayList<>()).add(loreEntry);
        }

        // iterate through the small array, not the map, so that ordering matches Java Edition
        for (var slot : SLOT_NAMES.keySet()) {
            List<String> modifierStrings = slotsToModifiers.get(slot);
            if (modifierStrings == null || modifierStrings.isEmpty()) {
                continue;
            }

            // Declare the slot, e.g. "When in Main Hand"
            Component slotComponent = Component.text()
                    .resetStyle()
                    .color(NamedTextColor.GRAY)
                    .append(Component.newline(), Component.translatable("item.modifiers." + SLOT_NAMES.get(slot)))
                    .build();
            builder.getOrCreateLore().add(MessageTranslator.convertMessage(slotComponent, language));

            // Then list all the modifiers when used in this slot
            for (String modifier : modifierStrings) {
                builder.getOrCreateLore().add(modifier);
            }
        }
    }

    @Nullable
    private static String attributeToLore(GeyserSession session, int attribute, ItemAttributeModifiers.AttributeModifier modifier,
                                          ItemAttributeModifiers.Display display, String language) {
        if (display.getType() == ItemAttributeModifiers.DisplayType.HIDDEN) {
            return null;
        } else if (display.getType() == ItemAttributeModifiers.DisplayType.OVERRIDE) {
            return MessageTranslator.convertMessage(Objects.requireNonNull(display.getComponent())
                .colorIfAbsent(NamedTextColor.WHITE)
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE), language);
        }

        double amount = modifier.getAmount();
        if (amount == 0) {
            return null;
        }

        String name = AttributeType.Builtin.from(attribute).getIdentifier().asMinimalString();
        // the namespace does not need to be present, but if it is, the java client ignores it as of pre-1.20.5

        ModifierOperation operation = modifier.getOperation();
        boolean baseModifier = false;
        String operationTotal = switch (operation) {
            case ADD -> {
                if (name.equals("knockback_resistance")) {
                    amount *= 10;
                }

                if (modifier.getId().equals(BASE_ATTACK_DAMAGE_ID)) {
                    amount += session.getPlayerEntity().attributeOrDefault(GeyserAttributeType.ATTACK_DAMAGE);
                    baseModifier = true;
                } else if (modifier.getId().equals(BASE_ATTACK_SPEED_ID)) {
                    amount += session.getAttackSpeed();
                    baseModifier = true;
                }

                yield ATTRIBUTE_FORMAT.format(amount);
            }
            case ADD_MULTIPLIED_BASE, ADD_MULTIPLIED_TOTAL ->
                    ATTRIBUTE_FORMAT.format(amount * 100) + "%";
        };
        if (amount > 0 && !baseModifier) {
            operationTotal = "+" + operationTotal;
        }


        Component attributeComponent = Component.text()
                .resetStyle()
                .color(baseModifier ? NamedTextColor.DARK_GREEN : amount > 0 ? NamedTextColor.BLUE : NamedTextColor.RED)
                .append(Component.text(operationTotal + " "), Component.translatable("attribute.name." + name))
                .build();

        return MessageTranslator.convertMessage(attributeComponent, language);
    }

    private static String getPotionEffectInfo(PotionContents contents, float durationScale, float tickrate, String language) {
        StringBuilder finalText = new StringBuilder();
        List<MobEffectInstance> effectInstanceList = contents.getCustomEffects();
        for (MobEffectInstance effectInstance : effectInstanceList) {
            Effect effect = effectInstance.getEffect();
            MobEffectDetails details = effectInstance.getDetails();
            int amplifier = details.getAmplifier();
            int duration = details.getDuration();
            TranslatableComponent appendTranslatable = Component.translatable("effect.minecraft." + effect.name().toLowerCase(Locale.ROOT));
            if (amplifier != 0) {
                appendTranslatable = Component.translatable("potion.withAmplifier",
                    appendTranslatable,
                    Component.translatable("potion.potency." + amplifier));
            }
            if (duration > 20) {
                int seconds = (int) ((int) (duration * durationScale) / tickrate); // Match Java Edition calculation
                int minutes = seconds / 60;
                seconds %= 60;
                int hours = minutes / 60;
                minutes %= 60;
                String text = ((minutes > 9) ? "" : "0") + minutes + ":" + ((seconds > 9) ? "" : "0") + seconds;
                if (minutes >= 60) {
                    text = ((hours > 9) ? "" : "0") + hours + ":" + text;
                }
                appendTranslatable = Component.translatable("potion.withDuration",
                    appendTranslatable,
                    Component.text(text));
            } else if (duration == -1) {
                appendTranslatable = Component.translatable("potion.withDuration",
                    appendTranslatable,
                    Component.translatable("effect.duration.infinite"));
            }
            Component component = Component.text()
                .resetStyle()
                .color((NEGATIVE_EFFECTS.contains(effect)) ? NamedTextColor.RED : NamedTextColor.BLUE)
                .append(appendTranslatable)
                .build();
            // Bedrock supports wrap lines with '\n' in a single string in custom name
            finalText.append('\n').append(MessageTranslator.convertMessage(component, language));
        }
        return finalText.toString();
    }

    private static Component getPotionName(PotionContents contents, ItemMapping mapping, boolean includeDefault) {
        String customPotionName = contents.getCustomName();
        if (customPotionName != null) {
            // "custom_name" tag in "potion_contents" component
            return Component.translatable(mapping.getJavaItem().translationKey() + ".effect." + customPotionName);
        }

        if (includeDefault) {
            // Make a name when has custom effects
            // The custom effect information is displayed in the second line of the name.
            // If a name is not set, the custom effect information will not be displayed.
            String potionName;
            Potion potion = Potion.getByJavaId(contents.getPotionId());
            if (potion != null) {
                potionName = potion.name().toLowerCase(Locale.ROOT);
                // Remove the incorrect prefix
                // for example, potion "long_leaping" should use "leaping" in translatable name
                if (potionName.startsWith("strong_")) {
                    potionName = potionName.substring(7);
                } else if (potionName.startsWith("long_")) {
                    potionName = potionName.substring(5);
                }
            } else {
                potionName = "empty";
            }
            return Component.translatable(mapping.getJavaItem().translationKey() + ".effect." + potionName);
        }

        return null;
    }

    private static void addAdvancedTooltips(@Nullable DataComponents components, BedrockItemBuilder builder, Item item, String language) {
        int maxDurability = item.defaultMaxDamage();

        if (maxDurability != 0 && components != null) {
            Integer durabilityComponent = components.get(DataComponentTypes.DAMAGE);
            if (durabilityComponent != null) {
                int durability = maxDurability - durabilityComponent;
                if (durability != maxDurability) {
                    Component component = Component.text()
                            .resetStyle()
                            .color(NamedTextColor.WHITE)
                            .append(Component.translatable("item.durability",
                                    Component.text(durability),
                                    Component.text(maxDurability)))
                            .build();
                    builder.getOrCreateLore().add(MessageTranslator.convertMessage(component, language));
                }
            }
        }

        builder.getOrCreateLore().add(ChatColor.RESET + ChatColor.DARK_GRAY + item.javaKey());
        if (components != null) {
            Component component = Component.text()
                    .resetStyle()
                    .color(NamedTextColor.DARK_GRAY)
                    .append(Component.translatable("item.components",
                            Component.text(components.getDataComponents().size())))
                    .build();
            builder.getOrCreateLore().add(MessageTranslator.convertMessage(component, language));
        }
    }

    /**
     * Translates the Java NBT of canDestroy and canPlaceOn to its Bedrock counterparts.
     * In Java, this is treated as normal NBT, but in Bedrock, these arguments are extra parts of the item data itself.
     *
     * @param canModifyJava the list of items in Java
     * @return the new list of items in Bedrock
     */
    // TODO blocks by tag, maybe NBT, maybe properties
    // Blocks by tag will be easy enough, most likely, we just need to... save all block tags.
    // Probably do that with Guava interning around sessions
    private static String @Nullable [] getCanModify(GeyserSession session, @Nullable AdventureModePredicate canModifyJava) {
        if (canModifyJava == null) {
            return null;
        }
        List<AdventureModePredicate.BlockPredicate> predicates = canModifyJava.getPredicates();
        if (!predicates.isEmpty()) {
            List<String> canModifyBedrock = new ArrayList<>(); // This used to be an array, but we need to be flexible with what blocks can be supported
            for (int i = 0; i < predicates.size(); i++) {
                HolderSet holderSet = predicates.get(i).getBlocks();
                if (holderSet == null) {
                    continue;
                }
                IntList holders = holderSet.getHolders();
                if (holders == null) {
                    continue;
                }
                // Holders is an int state of Java block IDs (not block states)
                for (int blockId : holders) {
                    // Get the Bedrock identifier of the item
                    // This will unfortunately be limited - for example, beds and banners will be translated weirdly
                    Block block = BuiltInJavaRegistries.BLOCK.getOrThrow(blockId);
                    if (block == null) {
                        continue;
                    }
                    String identifier = session.getBlockMappings().getJavaToBedrockIdentifiers().get(block.javaId());
                    if (identifier == null) {
                        canModifyBedrock.add(block.javaIdentifier().value());
                    } else {
                        canModifyBedrock.add(identifier);
                    }
                }
            }
            return canModifyBedrock.toArray(new String[0]);
        }
        return null;
    }

    /**
     * Given an item stack, determine the Bedrock item definition that should be applied to Bedrock players.
     */
    @NonNull
    public static ItemDefinition getBedrockItemDefinition(GeyserSession session, @NonNull GeyserItemStack itemStack) {
        if (itemStack.isEmpty()) {
            return ItemDefinition.AIR;
        }

        ItemMapping mapping = itemStack.asItem().toBedrockDefinition(itemStack.getAllComponents(), session.getItemMappings());

        ItemDefinition itemDefinition = mapping.getBedrockDefinition();
        CustomBlockData customBlockData = BlockRegistries.CUSTOM_BLOCK_ITEM_OVERRIDES.getOrDefault(
                mapping.getJavaItem().javaKey().asString(), null);
        if (customBlockData != null) {
            itemDefinition = session.getItemMappings().getCustomBlockItemDefinitions().get(customBlockData);
        }

        if (mapping.getJavaItem().equals(Items.PLAYER_HEAD)) {
            CustomSkull customSkull = getCustomSkull(itemStack.getComponent(DataComponentTypes.PROFILE));
            if (customSkull != null) {
                itemDefinition = session.getItemMappings().getCustomBlockItemDefinitions().get(customSkull.getCustomBlockData());
            }
        }

        ItemDefinition definition = CustomItemTranslator.getCustomItem(session, itemStack.getAmount(), itemStack.getAllComponents(), mapping);
        if (definition == null) {
            // No custom item
            return itemDefinition;
        } else {
            return definition;
        }
    }

    /**
     * Java's {@code ItemStack#getRarity}: the rarity component, raised one step when the item is enchanted.
     */
    private static Rarity javaRarity(GeyserSession session, @Nullable DataComponents components, Item javaItem) {
        // A patch removes a base component with a null value
        Integer rarityId = components != null && components.contains(DataComponentTypes.RARITY)
            ? components.get(DataComponentTypes.RARITY)
            : javaItem.getComponent(session.getComponentCache(), DataComponentTypes.RARITY);
        Rarity rarity = rarityId == null ? Rarity.COMMON : Rarity.fromId(rarityId);
        ItemEnchantments enchantments = components == null ? null : components.get(DataComponentTypes.ENCHANTMENTS);
        if (enchantments != null && !enchantments.getEnchantments().isEmpty()) {
            rarity = rarity.raised();
        }
        return rarity;
    }

    /**
     * The item's name as Java shows it ({@code ItemStack#getStyledHoverName}), converted with only the codes the
     * Bedrock client doesn't already apply.
     *
     * @param customNameOnly whether to only return the custom_name component, ignoring all other names
     * @param contentLine whether this is a line in a container's content tooltip (shulker boxes): Java shows those
     *                    unstyled, and the client appends the count right after the name
     */
    public static @Nullable String getCustomName(GeyserSession session, @Nullable DataComponents components, ItemMapping mapping,
                                                 boolean customNameOnly, boolean contentLine) {
        // If the tooltip is hidden entirely, return an empty custom name
        if (components != null && TooltipOptions.hideTooltip(components)) {
            return ""; // TODO test this
        }
        if (components != null) {
            // ItemStack#getHoverName as of 1.20.5
            Component customName = components.get(DataComponentTypes.CUSTOM_NAME);
            if (customName != null) {
                if (!contentLine) {
                    customName = customName.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.TRUE);
                }
                return convertName(session, components, mapping, customName, contentLine);
            }

            if (!customNameOnly) {
                if (mapping.getJavaItem() instanceof PotionItem || mapping.getJavaItem() instanceof TippedArrowItem) {
                    PotionContents potionContents = components.get(DataComponentTypes.POTION_CONTENTS);
                    if (potionContents != null) {
                        Component potionName = getPotionName(potionContents, mapping,
                            !potionContents.getCustomEffects().isEmpty() &&
                                TooltipOptions.fromComponents(components).showInTooltip(DataComponentTypes.POTION_CONTENTS) ||
                                potionContents.getPotionId() == -1); // "Uncraftable ..."
                        if (potionName != null) {
                            return convertName(session, components, mapping, potionName, contentLine);
                        }
                    }
                }

                if (contentLine) {
                    // Fix book title display in tooltips of shulker box
                    WrittenBookContent bookContent = components.get(DataComponentTypes.WRITTEN_BOOK_CONTENT);
                    if (bookContent != null) {
                        String bookTitle = bookContent.getTitle().getRaw();
                        return convertName(session, components, mapping, Component.text(bookTitle), true);
                    }
                }

                // PlayerHeadItem#getName: the profile component's own name, never a looked-up one
                if (mapping.getJavaItem() instanceof PlayerHeadItem) {
                    ResolvableProfile profile = components.get(DataComponentTypes.PROFILE);
                    String name = profile == null ? null : profile.getProfile().getName();
                    if (name != null) {
                        return convertName(session, components, mapping,
                            Component.translatable("block.minecraft.player_head.named", Component.text(name)), contentLine);
                    }
                }

                customName = components.get(DataComponentTypes.ITEM_NAME);
                if (customName != null) {
                    return convertName(session, components, mapping, customName, contentLine);
                }
            }
        }

        if (mapping.hasTranslation()) {
            // No custom name, but we need to localize the item's name
            String translationKey = mapping.getTranslationString();
            return convertName(session, components, mapping, Component.translatable(translationKey), contentLine);
        }
        // No custom name
        return null;
    }

    /**
     * Converts a name, giving it Java's name colour unless it has its own.
     */
    private static String convertName(GeyserSession session, @Nullable DataComponents components, ItemMapping mapping,
                                      Component name, boolean contentLine) {
        if (contentLine) {
            return MessageTranslator.convertMessageAfterClientStyle(name.colorIfAbsent(NamedTextColor.WHITE), session.locale(),
                BEDROCK_CONTENT_LINE_STYLE, JAVA_CONTENT_LINE_STYLE);
        }
        Component styledName = name.colorIfAbsent(javaRarity(session, components, mapping.getJavaItem()).getColor());
        return MessageTranslator.convertMessageAfterClientStyle(styledName, session.locale(), BEDROCK_NAME_STYLE);
    }

    /**
     * Converts a lore line, with its Java style already applied, for the Bedrock client.
     */
    public static String convertLoreLine(GeyserSession session, Component line) {
        String converted = MessageTranslator.convertMessageAfterClientStyle(line, session.locale(), BEDROCK_LORE_STYLE);
        if (converted.startsWith("{")) {
            // The client shows a lore line that parses as rawtext JSON as that rawtext. A leading code equal
            // to the client's own colour stops that without changing the look.
            return ChatColor.DARK_PURPLE + converted;
        }
        return converted;
    }

    /**
     * Translates the custom model data of an item
     */
    public static void translateCustomItem(GeyserSession session, int stackSize, DataComponents components, ItemData.Builder builder, ItemMapping mapping) {
        ItemDefinition definition = CustomItemTranslator.getCustomItem(session, stackSize, components, mapping);
        if (definition != null) {
            builder.definition(definition);
            builder.blockDefinition(null);
        }
    }

    /**
     * Translates a custom block override
     */
    private static void translateCustomBlock(CustomBlockData customBlockData, GeyserSession session, ItemData.Builder builder) {
        ItemDefinition itemDefinition = session.getItemMappings().getCustomBlockItemDefinitions().get(customBlockData);
        BlockDefinition blockDefinition = session.getBlockMappings().getCustomBlockStateDefinitions().get(customBlockData.defaultBlockState());
        builder.definition(itemDefinition);
        builder.blockDefinition(blockDefinition);
    }

    private static @Nullable CustomSkull getCustomSkull(@Nullable ResolvableProfile profile) {
        if (profile == null) {
            return null;
        }

        // Ideally we'd update the item once the profile has been resolved, but this isn't really possible,
        // also see comments in PlayerHeadItem for full explanation
        GameProfile resolved = SkinManager.resolveProfile(profile).getNow(null);
        if (resolved == null) {
            return null;
        }

        Texture skinTexture = SkinManager.getTextureDataFromProfile(resolved, TextureType.SKIN);
        if (skinTexture == null) {
            return null;
        }
        return BlockRegistries.CUSTOM_SKULLS.get(skinTexture.getHash());
    }

    private static void translatePlayerHead(GeyserSession session, ResolvableProfile profile, ItemData.Builder builder) {
        CustomSkull customSkull = getCustomSkull(profile);
        if (customSkull != null) {
            CustomBlockData customBlockData = customSkull.getCustomBlockData();
            ItemDefinition itemDefinition = session.getItemMappings().getCustomBlockItemDefinitions().get(customBlockData);
            // The skull item places its block through its block placer component, it is not a block item
            builder.definition(itemDefinition);
            builder.blockDefinition(null);
        }
    }
}
