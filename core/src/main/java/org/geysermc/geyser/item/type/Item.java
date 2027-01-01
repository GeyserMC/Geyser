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

import it.unimi.dsi.fastutil.ints.IntList;
import lombok.Getter;
import lombok.experimental.Accessors;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.item.BedrockEnchantment;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.item.TooltipOptions;
import org.geysermc.geyser.item.components.resolvable.ResolvableComponent;
import org.geysermc.geyser.item.components.resolvable.ResolvableComponentGetter;
import org.geysermc.geyser.item.enchantment.Enchantment;
import org.geysermc.geyser.level.block.type.Block;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.registry.type.ItemMapping;
import org.geysermc.geyser.registry.type.ItemMappings;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.registry.java.JavaRegistries;
import org.geysermc.geyser.session.cache.tags.EnchantmentTag;
import org.geysermc.geyser.session.cache.tags.Tag;
import org.geysermc.geyser.translator.item.BedrockItemBuilder;
import org.geysermc.geyser.translator.item.ItemTranslator;
import org.geysermc.geyser.util.EnvironmentUtils;
import org.geysermc.geyser.util.MinecraftKey;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentType;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.HolderSet;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.ItemEnchantments;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.TooltipDisplay;
import org.jetbrains.annotations.UnmodifiableView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class Item {
    public static final int BEDROCK_MAX_STACK_SIZE = 64;
    private static final Map<Block, Item> BLOCK_TO_ITEM = new HashMap<>();
    /** Java's lore style, for what a lore line doesn't set itself */
    private static final Style LORE_STYLE = Style.style(NamedTextColor.DARK_PURPLE, TextDecoration.ITALIC);
    protected final Key javaIdentifier;
    private int javaId = -1;
    private final int attackDamage;
    private DataComponents baseComponents; // unmodifiable
    @Getter
    @Accessors(fluent = true)
    private List<ResolvableComponent<?>> resolvableComponents; // unmodifiable
    private List<? extends DataComponentType<?>> resolvableComponentTypes; // unmodifiable

    public Item(String javaIdentifier, Builder builder) {
        this.javaIdentifier = MinecraftKey.key(javaIdentifier);
        this.attackDamage = builder.attackDamage;
        if (builder.components != null) {
            this.baseComponents = builder.components;
        }
        if (builder.resolvableComponents != null) {
            loadResolvableComponents(builder.resolvableComponents);
        }
    }

    private void loadResolvableComponents(List<ResolvableComponent<?>> resolvableComponents) {
        if (this.resolvableComponents != null) {
            throw new IllegalStateException("resolvableComponents was already initialised");
        } else if (resolvableComponents == null) {
            GeyserImpl.getInstance().getLogger().warning("Tried to load null resolvableComponents. If this is a testing environment, you can ignore this message.");
            return;
        }

        this.resolvableComponents = resolvableComponents;
        resolvableComponentTypes = resolvableComponents.stream()
            .map(ResolvableComponent::type)
            .toList();
    }

    /**
     * This method exists to "unofficially support" extensions getting an item's identifier. They cannot target {@link Item#javaKey()},
     * as we relocate the {@link Key} class.
     *
     * @return the {@link Item#javaKey()} as {@link Identifier}
     */
    public Identifier javaIdentifier() {
        return MinecraftKey.keyToIdentifier(javaIdentifier);
    }

    public Key javaKey() {
        return javaIdentifier;
    }

    public int javaId() {
        return javaId;
    }

    public int defaultMaxDamage() {
        return baseComponents.getOrDefault(DataComponentTypes.MAX_DAMAGE, 0);
    }

    public int defaultAttackDamage() {
        return attackDamage;
    }

    public int defaultMaxStackSize() {
        return baseComponents.getOrDefault(DataComponentTypes.MAX_STACK_SIZE, 1);
    }

    public boolean is(GeyserSession session, Tag<Item> tag) {
        return session.javaRegistries().is(tag, javaId);
    }

    public boolean is(GeyserSession session, HolderSet set) {
        return session.javaRegistries().is(JavaRegistries.ITEM, set, javaId);
    }

    /**
     * Returns an unmodifiable {@link DataComponents} view containing known data components.
     * Optionally, additional components can be provided to replace (or add to)
     * the items' base components.
     * To add data components, use {@link GeyserItemStack#getOrCreateComponents()}.
     */
    @NonNull
    @UnmodifiableView
    public DataComponents gatherComponents(@NonNull ResolvableComponentGetter resolvableGetter, @Nullable DataComponents others) {
        // Start with the base components that always exist
        DataComponents base = baseComponents.clone();
        // Add resolvable base components when possible
        if (!resolvableComponents.isEmpty()) {
            DataComponents resolvedComponents = resolvableGetter.getResolvedComponents(this);
            // Can be null if for some reason components weren't resolved - usually when outside a session context
            if (resolvedComponents != null) {
                base.getDataComponents().putAll(resolvedComponents.getDataComponents());
            } else {
                GeyserImpl.getInstance().getLogger().debug("Unable to resolve components for item because resolvableGetter didn't have any for it");
            }
        }
        if (others != null) {
            // Add all additional components; these can override base components!
            // e.g. custom stack size
            base.getDataComponents().putAll(others.getDataComponents());
        }

        // https://github.com/GeyserMC/Geyser/issues/6342
        // 26.3 -> 26.4 ViaVersion sets split_lines to false for every item, which causes issues with crafting
        // Currently untranslated
        TooltipDisplay display = base.get(DataComponentTypes.TOOLTIP_DISPLAY);
        if (display != null && !display.splitLines()) {
            base.put(DataComponentTypes.TOOLTIP_DISPLAY, new TooltipDisplay(true, display.hideTooltip(), display.hiddenComponents()));
        }

        // Return an unmodifiable map of the merged components
        return new DataComponents(Collections.unmodifiableMap(base.getDataComponents()));
    }

    /**
     * Returns this items value (or null) for a specific {@link DataComponentType}.
     * Prefer using {@link GeyserItemStack#getComponent(DataComponentType)}
     * to also query additional components that would override the default ones.
     */
    @Nullable
    public <T> T getComponent(@NonNull ResolvableComponentGetter resolvableGetter, @NonNull DataComponentType<T> type) {
        if (resolvableComponentTypes.contains(type)) {
            DataComponents resolvedComponents = resolvableGetter.getResolvedComponents(this);
            // Can be null - same as above method
            if (resolvedComponents == null) {
                GeyserImpl.getInstance().getLogger().debug("Unable to resolve component " + type + " for item because resolvableGetter didn't have any for it");
            } else {
                return resolvedComponents.get(type);
            }
        }
        return baseComponents.get(type);
    }

    public String translationKey() {
        return "item." + javaIdentifier.namespace() + "." + javaIdentifier.value();
    }

    /**
     * <a href="https://mcsrc.dev/2/26.3/net/minecraft/world/item/Item">Item#getName(ItemStack)</a>: the name the item
     * has without a custom name, by default its item_name. Null means the mapping's own name is right
     * (see {@link ItemTranslator#getHoverName}).
     *
     * @param components the components sent by the server, without the item's base components
     */
    public @Nullable Component javaName(@NonNull GeyserSession session, @NonNull DataComponents components) {
        return components.get(DataComponentTypes.ITEM_NAME);
    }

    /* Translation methods to Bedrock and back */

    public ItemData.Builder translateToBedrock(GeyserSession session, int count, DataComponents components, ItemMapping mapping, ItemMappings mappings) {
        if (this == Items.AIR || count <= 0) {
            // Return, essentially, air
            return ItemData.builder();
        }

        return ItemData.builder()
                .definition(mapping.getBedrockDefinition())
                .damage(mapping.getBedrockData())
                .count(Math.min(count, BEDROCK_MAX_STACK_SIZE));
    }

    public @NonNull GeyserItemStack translateToJava(GeyserSession session, @NonNull ItemData itemData, @NonNull ItemMapping mapping, @NonNull ItemMappings mappings) {
        return GeyserItemStack.of(session, javaId, itemData.getCount());
    }

    public ItemMapping toBedrockDefinition(DataComponents components, ItemMappings mappings) {
        return mappings.getMapping(javaId);
    }

    /**
     * Takes components from Java Edition and map them into Bedrock.
     */
    public void translateComponentsToBedrock(GeyserSession session, @NonNull DataComponents components, @NonNull TooltipOptions tooltip, @NonNull BedrockItemBuilder builder) {
        if (session == null) {
            return;
        }

        List<Component> loreComponents = components.get(DataComponentTypes.LORE);
        if (loreComponents != null && tooltip.showInTooltip(DataComponentTypes.LORE)) {
            List<String> lore = builder.getOrCreateLore();
            for (Component loreComponent : loreComponents) {
                // Java's lore style: dark purple and italic, unless the line says otherwise
                lore.add(ItemTranslator.convertLoreLine(session, loreComponent.applyFallbackStyle(LORE_STYLE)));
            }
        }

        Integer damage = components.get(DataComponentTypes.DAMAGE);
        if (damage != null) {
            builder.setDamage(damage);
        }

        List<NbtMap> enchantNbtList = translateEnchantments(session, components.get(DataComponentTypes.ENCHANTMENTS),
            tooltip.showInTooltip(DataComponentTypes.ENCHANTMENTS), builder);
        if (!enchantNbtList.isEmpty()) {
            builder.putList("ench", NbtType.COMPOUND, enchantNbtList);
        }

        Integer repairCost = components.get(DataComponentTypes.REPAIR_COST);
        // Java sets repair cost to 0 on all items via default components, that trips up Bedrock crafting.
        // See https://github.com/GeyserMC/Geyser/issues/5220 for more details
        if (repairCost != null && repairCost != 0) {
            builder.putInt("RepairCost", repairCost);
        }

        // If the tag exists, it's unbreakable; the value is just weather to show the tooltip. As of Java 1.21
        if (components.getDataComponents().containsKey(DataComponentTypes.UNBREAKABLE)) {
            builder.putByte("Unbreakable", (byte) 1);
        }

        translateDyedColor(components, builder);

        // Prevents the client from trying to stack items with untranslated components
        // Relies on correct hash code implementation, and some luck
        // However, we should only set a hash when the components differ from the default ones,
        // otherwise Bedrock can't stack these when crafting items since it's predicted recipe output
        // does not contain the GeyserHash. See https://github.com/GeyserMC/Geyser/issues/5220 for more details
        if (!baseComponents.equals(components)) {
            builder.putInt("GeyserHash", components.hashCode()); // TODO: don't rely on this
        }
    }

    /**
     * Takes NBT from Bedrock Edition and converts any value that Java parses differently. <br>
     * Do note that this method is, these days, only called in three places (as of 2023/~1.19):
     * <ul>
     *     <li>Extra recipe loading</li>
     *     <li>Creative menu</li>
     *     <li>Stonecutters</li>
     * </ul>
     * Therefore, if translation cannot be achieved for a certain item, it is not necessarily bad.
     */
    public void translateNbtToJava(GeyserSession session, @NonNull NbtMap bedrockTag, @NonNull DataComponents components, ItemMapping mapping) {
        // TODO see if any items from the creative menu need this
//        CompoundTag displayTag = tag.get("display");
//        if (displayTag != null) {
//            if (displayTag.contains("Name")) {
//                StringTag nameTag = displayTag.get("Name");
//                displayTag.put(new StringTag("Name", MessageTranslator.convertToJavaMessage(nameTag.getValue())));
//            }
//
//            if (displayTag.contains("Lore")) {
//                ListTag loreTag = displayTag.get("Lore");
//                List<Tag> lore = new ArrayList<>();
//                for (Tag subTag : loreTag.getValue()) {
//                    if (!(subTag instanceof StringTag)) continue;
//                    lore.add(new StringTag("", MessageTranslator.convertToJavaMessage(((StringTag) subTag).getValue())));
//                }
//                displayTag.put(new ListTag("Lore", lore));
//            }
//        }
    }

    /**
     * Adds the tooltip lines of the enchantments Bedrock doesn't have to the lore, in Java's order: before the lore,
     * the enchantments of the {@code tooltip_order} tag first, in its order, then the others
     * (<a href="https://mcsrc.dev/2/26.3/net/minecraft/world/item/enchantment/ItemEnchantments">ItemEnchantments#addToTooltip</a>).
     *
     * @param shown whether the tooltip shows the enchantments; the glint stays either way
     * @return the enchantments Bedrock has, which the client lists itself
     */
    protected final List<NbtMap> translateEnchantments(GeyserSession session, @Nullable ItemEnchantments enchantments,
                                                       boolean shown, BedrockItemBuilder builder) {
        if (enchantments == null || enchantments.getEnchantments().isEmpty()) {
            return List.of();
        }
        Map<Integer, Integer> levels = enchantments.getEnchantments();
        List<NbtMap> bedrockEnchantments = new ArrayList<>(levels.size());
        List<String> javaOnlyLines = null;
        if (levels.size() == 1) {
            // Nothing to order
            Map.Entry<Integer, Integer> enchantment = levels.entrySet().iterator().next();
            javaOnlyLines = remapEnchantment(session, enchantment.getKey(), enchantment.getValue(), shown, builder, bedrockEnchantments, null);
        } else {
            IntList tooltipOrder = session.javaRegistries().rawTag(EnchantmentTag.TOOLTIP_ORDER);
            for (int i = 0; i < tooltipOrder.size(); i++) {
                int enchantId = tooltipOrder.getInt(i);
                Integer level = levels.get(enchantId);
                if (level != null && level > 0) {
                    javaOnlyLines = remapEnchantment(session, enchantId, level, shown, builder, bedrockEnchantments, javaOnlyLines);
                }
            }
            for (Map.Entry<Integer, Integer> enchantment : levels.entrySet()) {
                if (!tooltipOrder.contains(enchantment.getKey().intValue())) {
                    javaOnlyLines = remapEnchantment(session, enchantment.getKey(), enchantment.getValue(), shown, builder, bedrockEnchantments, javaOnlyLines);
                }
            }
        }
        if (javaOnlyLines != null) {
            builder.getOrCreateLore().addAll(0, javaOnlyLines);
        }
        return bedrockEnchantments;
    }

    /**
     * @return the tooltip lines of the enchantments Bedrock doesn't have, created when the first is added
     */
    private @Nullable List<String> remapEnchantment(GeyserSession session, int enchantId, int level, boolean shown, BedrockItemBuilder builder,
                                                    List<NbtMap> bedrockEnchantments, @Nullable List<String> javaOnlyLines) {
        Optional<Enchantment> enchantment = JavaRegistries.ENCHANTMENT.get(session.javaRegistries(), enchantId);
        if (enchantment.isEmpty()) {
            GeyserImpl.getInstance().getLogger().debug("Unknown Java enchantment while NBT item translating: " + enchantId);
            return javaOnlyLines;
        }

        BedrockEnchantment bedrockEnchantment = enchantment.get().bedrockEnchantment();
        if (bedrockEnchantment == null) {
            builder.addEnchantmentGlint();
            if (shown) {
                if (javaOnlyLines == null) {
                    javaOnlyLines = new ArrayList<>();
                }
                javaOnlyLines.add(ItemTranslator.convertLoreLine(session, enchantmentName(session, enchantId, enchantment.get(), level)));
            }
            return javaOnlyLines;
        }

        bedrockEnchantments.add(NbtMap.builder()
                .putShort("id", (short) bedrockEnchantment.ordinal())
                .putShort("lvl", (short) level)
                .build());
        return javaOnlyLines;
    }

    /**
     * " " and the level, as appended to an enchantment's name, for the levels vanilla enchantments use
     */
    private static final Component[] LEVEL_SUFFIXES = new Component[11];

    static {
        for (int level = 1; level < LEVEL_SUFFIXES.length; level++) {
            LEVEL_SUFFIXES[level] = levelSuffix(level);
        }
    }

    /**
     * Java's {@code Enchantment#getFullname}: gray (curses red), with the level unless both it and the max level are 1.
     */
    private static Component enchantmentName(GeyserSession session, int enchantId, Enchantment enchantment, int level) {
        Component description = Objects.requireNonNullElse(enchantment.description(), Component.empty());
        Component name = description.colorIfAbsent(session.javaRegistries().is(EnchantmentTag.CURSE, enchantId) ? NamedTextColor.RED : NamedTextColor.GRAY);
        if (level != 1 || enchantment.maxLevel() != 1) {
            name = name.append(level > 0 && level < LEVEL_SUFFIXES.length ? LEVEL_SUFFIXES[level] : levelSuffix(level));
        }
        return name;
    }

    private static Component levelSuffix(int level) {
        return Component.text(" ").append(Component.translatable("enchantment.level." + level));
    }

    protected final void translateDyedColor(DataComponents components, BedrockItemBuilder builder) {
        Integer dyedItemColor = components.get(DataComponentTypes.DYED_COLOR);
        if (dyedItemColor != null) {
            builder.putInt("customColor", dyedItemColor);
        }
    }

    /**
     * Override if the Bedrock equivalent of an item uses damage for extra data, and should not be tracked
     * when translating an item.
     */
    public boolean ignoreDamage() {
        return false;
    }

    /* Translation methods end */

    public GeyserItemStack newItemStack(GeyserSession session, int count, DataComponents components) {
        return GeyserItemStack.of(session, this.javaId, count, components);
    }

    public void setJavaId(int javaId) { // TODO like this?
        if (this.javaId != -1) {
            throw new RuntimeException("Item ID has already been set!");
        }
        this.javaId = javaId;
        if (this.baseComponents == null) {
            this.baseComponents = Registries.DEFAULT_DATA_COMPONENTS.get(javaId);
            // During unit tests, DEFAULT_DATA_COMPONENTS isn't loaded
            if (this.baseComponents == null && !EnvironmentUtils.IS_UNIT_TESTING) {
                throw new AssertionError("Item was loaded before default item data components were loaded!");
            }
        }
        if (this.resolvableComponents == null) {
            loadResolvableComponents(Registries.RESOLVABLE_DEFAULT_DATA_COMPONENTS.get(javaId));
        }
    }

    @Override
    public String toString() {
        return "Item{" +
                "javaIdentifier='" + javaIdentifier + '\'' +
                ", javaId=" + javaId +
                '}';
    }

    /**
     * @return the block associated with this item, or air if nothing
     */
    @NonNull
    public static Item byBlock(Block block) {
        return BLOCK_TO_ITEM.getOrDefault(block, Items.AIR);
    }

    protected static void registerBlock(Block block, Item item) {
        BLOCK_TO_ITEM.put(block, item);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private DataComponents components;
        private List<ResolvableComponent<?>> resolvableComponents;
        private int attackDamage;

        public Builder attackDamage(double attackDamage) {
            // Bedrock edition does not support attack damage being a double
            this.attackDamage = (int) attackDamage;
            return this;
        }

        public Builder components(DataComponents components) {
            this.components = components;
            return this;
        }

        public Builder resolvableComponents(List<ResolvableComponent<?>> resolvableComponents) {
            this.resolvableComponents = resolvableComponents;
            return this;
        }

        private Builder() {
        }
    }
}
