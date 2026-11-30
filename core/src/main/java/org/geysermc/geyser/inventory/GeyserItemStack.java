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

package org.geysermc.geyser.inventory;

import lombok.AccessLevel;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.inventory.item.DyeColor;
import org.geysermc.geyser.inventory.item.Potion;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.item.components.resolvable.ResolvableComponentGetter;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.level.block.Blocks;
import org.geysermc.geyser.level.block.type.Block;
import org.geysermc.geyser.registry.java.BuiltInJavaRegistries;
import org.geysermc.geyser.registry.type.ItemMapping;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.BundleCache;
import org.geysermc.geyser.registry.java.JavaRegistries;
import org.geysermc.geyser.session.cache.tags.GeyserHolderSet;
import org.geysermc.geyser.session.cache.tags.Tag;
import org.geysermc.geyser.translator.item.ItemTranslator;
import org.geysermc.geyser.util.ColorUtils;
import org.geysermc.mcprotocollib.protocol.data.game.Holder;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentType;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.HolderSet;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.CompositeSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.DyedSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.EmptySlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.ItemSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.ItemStackSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.OnlyWithComponentSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.SlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.TagSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.WithAnyPotionSlotDisplay;

import java.util.HashMap;
import java.util.List;
import java.util.function.Supplier;

@Data
public class GeyserItemStack {
    /**
     * Shared by every session, so it must never change. Changes made to it are dropped.
     */
    public static final GeyserItemStack EMPTY = new GeyserItemStack(null, Items.AIR_ID, 0, null) { // session can be null because air is a vanilla item
        @Override
        public @NonNull DataComponents getOrCreateComponents() {
            dropChange();
            return new DataComponents(new HashMap<>());
        }

        @Override
        public void setAmount(int amount) {
            dropChange();
        }

        @Override
        public void add(int add) {
            dropChange();
        }

        @Override
        public void sub(int sub) {
            dropChange();
        }

        @Override
        public void setComponents(DataComponents components) {
            dropChange();
        }

        @Override
        public void setNetId(int netId) {
            dropChange();
        }

        @Override
        public void setBundleData(BundleCache.BundleData bundleData) {
            dropChange();
        }

        private void dropChange() {
            GeyserImpl geyser = GeyserImpl.getInstance();
            if (geyser != null && geyser.getLogger().isDebug()) {
                geyser.getLogger().debug("Ignoring a change to GeyserItemStack.EMPTY");
                Thread.dumpStack();
            }
        }
    };

    private final ResolvableComponentGetter resolvableComponentGetter;
    private final int javaId;
    private int amount;
    private DataComponents components;
    private int netId;

    @EqualsAndHashCode.Exclude
    private BundleCache.BundleData bundleData;

    @Getter(AccessLevel.NONE) @Setter(AccessLevel.NONE)
    @EqualsAndHashCode.Exclude
    private Item item;

    private GeyserItemStack(@Nullable GeyserSession session, int javaId, int amount, DataComponents components) {
        this(session == null ? ResolvableComponentGetter.EMPTY : session.getComponentCache(), javaId, amount, components, 1, null);
    }

    private GeyserItemStack(@NonNull ResolvableComponentGetter componentGetter, int javaId, int amount, DataComponents components, int netId, BundleCache.BundleData bundleData) {
        this.resolvableComponentGetter = componentGetter;
        this.javaId = javaId;
        this.amount = amount;
        this.components = components;
        this.netId = netId;
        this.bundleData = bundleData;
    }

    public static @NonNull GeyserItemStack of(@NonNull GeyserSession session, int javaId, int amount) {
        return of(session, javaId, amount, null);
    }

    public static @NonNull GeyserItemStack of(@NonNull GeyserSession session, int javaId, int amount, @Nullable DataComponents components) {
        return new GeyserItemStack(session, javaId, amount, components);
    }

    public static @NonNull GeyserItemStack from(@NonNull GeyserSession session, @Nullable ItemStack itemStack) {
        return itemStack == null ? EMPTY : new GeyserItemStack(session, itemStack.getId(), itemStack.getAmount(), itemStack.getDataComponentsPatch());
    }

    public static @NonNull GeyserItemStack from(@NonNull GeyserSession session, @NonNull SlotDisplay slotDisplay) {
        // TODO possible code duplication with RecipeUtil#translateToOutput?
        return switch (slotDisplay) {
            case EmptySlotDisplay ignored -> GeyserItemStack.EMPTY;
            case ItemSlotDisplay(int itemId) -> GeyserItemStack.of(session, itemId, 1);
            case ItemStackSlotDisplay(ItemStack itemStack) -> GeyserItemStack.from(session, itemStack);
            // Just create the first display
            case CompositeSlotDisplay(List<SlotDisplay> contents) -> contents.isEmpty() ? GeyserItemStack.EMPTY : from(session, contents.getFirst());
            case TagSlotDisplay(HolderSet set) -> {
                // Again, just create an itemstack of the first item in the holder set, if possible
                List<Holder<Item>> itemTag = GeyserHolderSet.fromMCPL(JavaRegistries.ITEM, set).resolveHolders(session.javaRegistries());
                if (itemTag.isEmpty()) {
                    yield GeyserItemStack.EMPTY;
                }
                yield GeyserItemStack.of(session, itemTag.getFirst().id(), 1);
            }
            case DyedSlotDisplay(SlotDisplay dye, SlotDisplay target) -> {
                // This probably works... MC does it a little differently
                // This whole method is kind of cursed anyway
                DyeColor dyeColor = DyeColor.getOrDefault(from(session, dye).getComponent(DataComponentTypes.DYE), DyeColor.WHITE);
                GeyserItemStack targetStack = from(session, target);
                targetStack.getOrCreateComponents().put(DataComponentTypes.DYED_COLOR, ColorUtils.mixDyes(targetStack.getComponent(DataComponentTypes.DYED_COLOR), List.of(dyeColor)));
                yield targetStack;
            }
            case OnlyWithComponentSlotDisplay(SlotDisplay source, DataComponentType<?> component) -> {
                GeyserItemStack stack = from(session, source);
                if (stack.has(component)) {
                    yield stack;
                }
                yield GeyserItemStack.EMPTY;
            }
            case WithAnyPotionSlotDisplay(SlotDisplay display) -> {
                GeyserItemStack stack = from(session, display);
                // Just create one item stack with the first potion, WATER
                stack.getOrCreateComponents().put(DataComponentTypes.POTION_CONTENTS, Potion.WATER.toComponent());
                yield stack;
            }
            default -> {
                GeyserImpl.getInstance().getLogger().warning("Unsure how to convert to ItemStack: " + slotDisplay);
                yield GeyserItemStack.EMPTY;
            }
        };
    }

    public int getJavaId() {
        return isEmpty() ? 0 : javaId;
    }

    public int getAmount() {
        return isEmpty() ? 0 : amount;
    }

    public boolean is(Item item) {
        return javaId == item.javaId();
    }

    public boolean is(GeyserSession session, Tag<Item> tag) {
        return session.javaRegistries().is(tag, javaId);
    }

    public boolean is(GeyserSession session, HolderSet set) {
        return session.javaRegistries().is(JavaRegistries.ITEM, set, javaId);
    }

    public boolean isSameItem(GeyserItemStack other) {
        return javaId == other.javaId;
    }

    /**
     * Returns all components of this item - base and additional components sent over the network.
     * These are NOT modifiable! To add components, use {@link #getOrCreateComponents()}.
     *
     * @return the item's base data components and the "additional" ones that may exist.
     */
    public @Nullable DataComponents getAllComponents() {
        return isEmpty() ? null : asItem().gatherComponents(resolvableComponentGetter, components);
    }

    /**
     * @return the {@link DataComponents} patch that's sent over the network.
     */
    public @Nullable DataComponents getComponents() {
        return isEmpty() ? null : components;
    }

    /**
     * @return whether this GeyserItemStack has the given {@code component}.
     */
    public boolean has(DataComponentType<?> component) {
        return !isEmpty() && asItem().gatherComponents(resolvableComponentGetter, components).contains(component);
    }

    /**
     * @return whether this GeyserItemStack has any component modifications additional to
     * the base item components.
     */
    public boolean hasNonBaseComponents() {
        return components != null;
    }

    @NonNull
    public DataComponents getOrCreateComponents() {
        if (components == null) {
            return components = new DataComponents(new HashMap<>());
        }
        return components;
    }

    /**
     * Returns the stored data component for a given {@link DataComponentType}, or null.
     * <p>
     * This method will first check the additional components that may exist,
     * and fallback to the item's default (or, "base") components if need be.
     * @param type the {@link DataComponentType} to query
     * @return the value for said type, or null.
     * @param <T> the value's type
     */
    @Nullable
    public <T> T getComponent(@NonNull DataComponentType<T> type) {
        // A data component patch may contain null values to remove base components
        // e.g. an elytra without the glider component
        if (components != null && components.contains(type)) {
            return components.get(type);
        }

        return asItem().getComponent(resolvableComponentGetter, type);
    }

    public <T> T getComponentElseGet(@NonNull DataComponentType<T> type, Supplier<T> supplier) {
        T value = getComponent(type);
        return value == null ? supplier.get() : value;
    }

    public int getNetId() {
        return isEmpty() ? 0 : netId;
    }

    public int getBundleId() {
        if (isEmpty()) {
            return -1;
        }

        return bundleData == null ? -1 : bundleData.bundleId();
    }

    public void mergeBundleData(GeyserSession session, BundleCache.BundleData oldBundleData) {
        if (oldBundleData != null && this.bundleData != null) {
            // Old bundle; re-use old IDs
            this.bundleData.updateNetIds(session, oldBundleData);
        } else if (this.bundleData != null) {
            // New bundle; allocate new ID
            session.getBundleCache().markNewBundle(this.bundleData);
        }
    }

    public void add(int add) {
        amount += add;
    }

    public void sub(int sub) {
        amount -= sub;
    }

    public ItemStack getItemStack() {
        return getItemStack(amount);
    }

    public @Nullable ItemStack getItemStack(int newAmount) {
        if (isEmpty()) {
            return null;
        }
        // Sync our updated bundle data to server, if applicable
        // Not fresh from server? Then we have changes to apply!~
        if (bundleData != null && !bundleData.freshFromServer()) {
            if (!bundleData.contents().isEmpty()) {
                getOrCreateComponents().put(DataComponentTypes.BUNDLE_CONTENTS, bundleData.toComponent());
            } else {
                if (components != null) {
                    // Empty list = no component = should delete
                    components.getDataComponents().remove(DataComponentTypes.BUNDLE_CONTENTS);
                }
            }
        }
        return isEmpty() ? null : new ItemStack(javaId, newAmount, components);
    }

    public ItemData getItemData(GeyserSession session) {
        if (isEmpty()) {
            return ItemData.AIR;
        }
        ItemData.Builder itemData = ItemTranslator.translateToBedrock(session, javaId, amount, components);
        itemData.netId(getNetId());
        itemData.usingNetId(true);

        return session.getBundleCache().checkForBundle(this, itemData);
    }

    public ItemMapping getMapping(GeyserSession session) {
        return session.getItemMappings().getMapping(this.javaId);
    }

    public SlotDisplay asIngredient() {
        ItemStack itemStack = getItemStack(1);
        if (itemStack == null) {
            return EmptySlotDisplay.INSTANCE;
        }
        if (itemStack.getDataComponentsPatch() == null) {
            return new ItemSlotDisplay(itemStack.getId());
        }
        return new ItemStackSlotDisplay(itemStack);
    }

    public boolean hasChargedProjectiles() {
        List<ItemStack> chargedProjectiles = getComponent(DataComponentTypes.CHARGED_PROJECTILES);
        return (chargedProjectiles != null) && !chargedProjectiles.isEmpty();
    }

    public int getMaxStackSize() {
        return getComponentElseGet(DataComponentTypes.MAX_STACK_SIZE, () -> 1);
    }

    public int getMaxDamage() {
        return getComponentElseGet(DataComponentTypes.MAX_DAMAGE, () -> 0);
    }

    public int getDamage() {
        // Damage can't be negative
        int damage = Math.max(this.getComponentElseGet(DataComponentTypes.DAMAGE, () -> 0), 0);
        return Math.min(damage, this.getMaxDamage());
    }

    public boolean nextDamageWillBreak() {
        return this.isDamageable() && this.getDamage() >= this.getMaxDamage() - 1;
    }

    public boolean isDamageable() {
        return getComponent(DataComponentTypes.MAX_DAMAGE) != null && getComponent(DataComponentTypes.UNBREAKABLE) == null && getComponent(DataComponentTypes.DAMAGE) != null;
    }

    public boolean isDamaged() {
        return isDamageable() && getDamage() > 0;
    }

    public Item asItem() {
        if (isEmpty()) {
            return Items.AIR;
        }
        if (item == null) {
            return (item = BuiltInJavaRegistries.ITEM.getOrThrow(javaId));
        }
        return item;
    }

    public boolean isEmpty() {
        return amount <= 0 || javaId == Items.AIR_ID;
    }

    public GeyserItemStack copy() {
        return copy(amount);
    }

    public GeyserItemStack copy(int newAmount) {
        return isEmpty() ? EMPTY : new GeyserItemStack(resolvableComponentGetter, javaId, newAmount, components == null ? null : components.clone(), netId, bundleData == null ? null : bundleData.copy());
    }

    // TODO This is a poor rough implementation, we need something better
    public boolean canBeUsed(@Nullable Block targetBlock, @Nullable Entity targetEntity) {
        // There's certain components which would indicate the item can be used
        List<DataComponentType<?>> types = List.of(
            DataComponentTypes.CONSUMABLE,
            DataComponentTypes.BLOCKS_ATTACKS
        );

        for (DataComponentType<?> type : types) {
            if (components.contains(type)) return true;
        }

        // Some need checking with a bit more detail with the block
        if (targetBlock != null) {
            if (components.contains(DataComponentTypes.COMPOSTABLE) && targetBlock == Blocks.COMPOSTER) return true;
            else return components.contains(DataComponentTypes.JUKEBOX_PLAYABLE) && targetBlock == Blocks.JUKEBOX;
        }

        // And some want an entity...

        return false;
    }
}
