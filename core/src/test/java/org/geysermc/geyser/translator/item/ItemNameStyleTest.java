/*
 * Copyright (c) 2026 GeyserMC. http://geysermc.org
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
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.geysermc.geyser.inventory.item.Potion;
import org.geysermc.geyser.item.TooltipOptions;
import org.geysermc.geyser.item.enchantment.Enchantment;
import org.geysermc.geyser.item.components.Rarity;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.item.type.PlayerHeadItem;
import org.geysermc.geyser.item.type.PotionItem;
import org.geysermc.geyser.registry.java.JavaRegistries;
import org.geysermc.geyser.registry.type.ItemMapping;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.tags.EnchantmentTag;
import org.geysermc.geyser.session.cache.tags.GeyserHolderSet;
import org.geysermc.geyser.text.MinecraftLocale;
import org.geysermc.mcprotocollib.auth.GameProfile;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.ModifierOperation;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.ResolvableProfile;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentType;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.Filterable;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.ItemAttributeModifiers;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.ItemEnchantments;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.PotionContents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.TooltipDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.WrittenBookContent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Item names, lore and tooltip lines: Java 26.3 looks, sent with as few Bedrock format codes as possible.
 *
 * <p>Java 26.3 client:</p>
 * <ul>
 *     <li>Name: {@code ItemStack#getStyledHoverName} = custom_name (else item_name) with the rarity colour, plus
 *     italic only for custom_name. The item's own style wins.</li>
 *     <li>Rarity: one step up (common/uncommon to rare, rare to epic) when the ENCHANTMENTS component is not empty.</li>
 *     <li>Lore: each line merged with dark purple + italic. The line's own style wins.</li>
 *     <li>Enchantment / goat horn lines: merged with gray (curses red). An enchantment only gets its level when the
 *     level or the max level is not 1. Enchantments are listed before lore.</li>
 *     <li>Player head: named from the profile component's own name (no lookup), which beats item_name.</li>
 *     <li>A translation key missing from the language is itself used as the format, arguments filled in.</li>
 *     <li>Shulker box content lines: {@code getHoverName()} unstyled, i.e. white, no rarity, no italic, " x" count white too.</li>
 * </ul>
 *
 * <p>Bedrock client (26.60) styling Geyser must account for:</p>
 * <ul>
 *     <li>Hover name: the client shows {@code §o} (stack has a custom name, which every Geyser-named item has) +
 *     the colour of its own rarity for the item + the name + {@code §r}. Geyser doesn't know the Bedrock rarities,
 *     so it always sends the colour.</li>
 *     <li>Lore: the client prefixes every line with {@code §5§o}. A line that parses as rawtext JSON is shown as
 *     that rawtext instead of literally.</li>
 *     <li>Shulker box contents: the client shows {@code §7} + name + {@code " x"} + count.</li>
 *     <li>A colour code does not reset bold/italic on Bedrock; only {@code §r} does.</li>
 *     <li>A line break loses the current style, so it is written again after one.</li>
 *     <li>The hotbar item-name popup shows the same prefixed hover name, so it needs no separate output.</li>
 * </ul>
 *
 * <p>So codes are only sent where the Java style differs from what the client already applies.
 * Translations come from a small test-only locale, so no language files are needed.</p>
 */
class ItemNameStyleTest {
    /** A locale only these tests use, filled with the few strings they need, so no language files are downloaded. */
    private static final String LOCALE = "zz_geyser_test";

    private GeyserSession session;
    private ItemMapping mapping;

    @BeforeAll
    static void loadTestLocale() {
        // Must run outside the mock context: MinecraftLocale only skips its file setup when no GeyserImpl exists.
        MinecraftLocale.LOCALE_MAPPINGS.put(LOCALE, Map.of(
            "item.minecraft.test_item", "Test Item",
            "block.minecraft.player_head", "Player Head",
            "block.minecraft.player_head.named", "%s's Head",
            "enchantment.level.1", "I",
            "enchantment.level.2", "II",
            "attribute.name.attack_speed", "Attack Speed",
            "attribute.name.attack_damage", "Attack Damage",
            "test.with_args", "%s and %s"));
    }

    /** Mocks need the Geyser mock context, as ItemMapping initialises registries statically. */
    private void run(Runnable test) {
        mockContext(() -> {
            session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
            when(session.locale()).thenReturn(LOCALE);
            mapping = mock(ItemMapping.class);
            Item item = mock(Item.class);
            when(item.javaName(any(), any())).thenCallRealMethod();
            when(mapping.getJavaItem()).thenReturn(item);
            when(mapping.hasTranslation()).thenReturn(false);
            test.run();
        });
    }

    @Test
    void weaponLoreUsesBaseAttributesEvenForZeroModifiers() {
        run(() -> {
            when(session.getPlayerEntity().getBaseAttackSpeed()).thenReturn(4.0);
            when(session.getPlayerEntity().getBaseAttackDamage()).thenReturn(1.0);
            when(session.getAttackSpeed()).thenReturn(1.6);
            var display = new ItemAttributeModifiers.Display(ItemAttributeModifiers.DisplayType.DEFAULT, null);
            var speed = new ItemAttributeModifiers.Entry(AttributeType.Builtin.ATTACK_SPEED.getId(),
                new ItemAttributeModifiers.AttributeModifier(Key.key("minecraft:base_attack_speed"), -2.4, ModifierOperation.ADD),
                ItemAttributeModifiers.EquipmentSlotGroup.MAIN_HAND, display);
            var damage = new ItemAttributeModifiers.Entry(AttributeType.Builtin.ATTACK_DAMAGE.getId(),
                new ItemAttributeModifiers.AttributeModifier(Key.key("minecraft:base_attack_damage"), 0, ModifierOperation.ADD),
                ItemAttributeModifiers.EquipmentSlotGroup.MAIN_HAND, display);
            var builder = new BedrockItemBuilder();

            ItemTranslator.addAttributeLore(session, new ItemAttributeModifiers(List.of(speed, damage)), builder, LOCALE);

            assertEquals("§r§21.6 Attack Speed", builder.getOrCreateLore().get(1));
            assertEquals("§r§21 Attack Damage", builder.getOrCreateLore().get(2));
        });
    }

    // --- custom_name: client already applies italic; the colour is always sent ---

    @Test
    void customNameOnlyNeedsColour() {
        assertName("§fcustom", components(customName(Component.text("custom")), null));
    }

    @Test
    void customNameRarityColour() {
        assertName("§dcustom", components(customName(Component.text("custom")), Rarity.EPIC));
    }

    @Test
    void customNameOwnColour() {
        assertName("§ccustom", components(customName(Component.text("custom", NamedTextColor.RED)), Rarity.RARE));
    }

    @Test
    void customNameExplicitNonItalicNeedsReset() {
        assertName("§r§fcustom", components(customName(Component.text("custom").decoration(TextDecoration.ITALIC, false)), null));
    }

    @Test
    void customNameNonItalicKeepsRarityColour() {
        // From the PR thread: /give @s enchanted_golden_apple[custom_name={text:"Rare Apple",italic:false}]
        assertName("§r§bRare Apple", components(customName(Component.text("Rare Apple").decoration(TextDecoration.ITALIC, false)), Rarity.RARE));
    }

    @Test
    void customNameChildrenOnlyChangeColour() {
        // PR example: {text:custom,extra:[{text:Name,color:green},{text:Text,color:yellow},{text:Test}]}
        Component name = Component.text("custom")
            .append(Component.text("Name", NamedTextColor.GREEN))
            .append(Component.text("Text", NamedTextColor.YELLOW))
            .append(Component.text("Test"));
        assertName("§fcustom§aName§eText§fTest", components(customName(name), null));
    }

    @Test
    void customNameBoldChildIsResetAfterwards() {
        Component name = Component.text("a")
            .append(Component.text("b").decorate(TextDecoration.BOLD))
            .append(Component.text("c"));
        assertName("§fa§lb§r§f§oc", components(customName(name), null));
    }

    @Test
    void customNameBeatsItemName() {
        DataComponents components = components(customName(Component.text("custom")), Rarity.RARE);
        components.put(DataComponentTypes.ITEM_NAME, Component.text("itemName"));
        assertName("§bcustom", components);
    }

    @Test
    void removedRarityIsCommon() {
        // e.g. dragon_egg[!rarity,custom_name=custom]: the item's own rarity is epic, the patch removes it
        DataComponents components = components(customName(Component.text("custom")), null);
        components.put(DataComponentTypes.RARITY, null);
        run(() -> {
            Item item = mock(Item.class);
            when(item.getComponent(any(), eq(DataComponentTypes.RARITY))).thenReturn(Rarity.EPIC.ordinal());
            when(mapping.getJavaItem()).thenReturn(item);
            assertEquals("§fcustom", ItemTranslator.getCustomName(session, components, mapping));
        });
    }

    // --- item_name: never italic, so the client's §o must be reset ---

    @Test
    void itemNameCommon() {
        assertName("§r§fitemName", components(itemName(Component.text("itemName")), null));
    }

    @Test
    void itemNameRarityColour() {
        assertName("§r§ditemName", components(itemName(Component.text("itemName")), Rarity.EPIC));
    }

    @Test
    void itemNameOwnColour() {
        assertName("§r§aitemName", components(itemName(Component.text("itemName", NamedTextColor.GREEN)), Rarity.EPIC));
    }

    // --- Java rarity is raised by non-empty ENCHANTMENTS ---

    @Test
    void enchantedCommonBecomesRare() {
        assertName("§bcustom", enchanted(components(customName(Component.text("custom")), null)));
    }

    @Test
    void enchantedUncommonBecomesRare() {
        assertName("§bcustom", enchanted(components(customName(Component.text("custom")), Rarity.UNCOMMON)));
    }

    @Test
    void enchantedRareBecomesEpic() {
        assertName("§dcustom", enchanted(components(customName(Component.text("custom")), Rarity.RARE)));
    }

    @Test
    void enchantedEpicStaysEpic() {
        assertName("§dcustom", enchanted(components(customName(Component.text("custom")), Rarity.EPIC)));
    }

    @Test
    void emptyEnchantmentsDoNotRaiseRarity() {
        DataComponents components = components(customName(Component.text("custom")), null);
        components.put(DataComponentTypes.ENCHANTMENTS, new ItemEnchantments(Map.of()));
        assertName("§fcustom", components);
    }

    @Test
    void glintOverrideDoesNotRaiseRarity() {
        // Java: enchantment_glint_override does not change rarity. Bedrock: the glint needs an ench tag, which
        // raises the client's own colour, so the white must be sent.
        DataComponents components = components(customName(Component.text("custom")), null);
        components.put(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        assertName("§fcustom", components);
    }

    // --- shulker box content lines: client shows §7 + name + " x" + count ---

    @Test
    void shulkerLineCustomNameIsPlainWhite() {
        assertShulkerLine("§fcustom", components(customName(Component.text("custom")), Rarity.EPIC));
    }

    @Test
    void shulkerLineItemNameHasNoRarityColour() {
        assertShulkerLine("§fitemName", components(itemName(Component.text("itemName")), Rarity.EPIC));
    }

    @Test
    void shulkerLineColourChangeIsUndoneBeforeCount() {
        Component name = Component.text("a").append(Component.text("b", NamedTextColor.RED));
        assertShulkerLine("§fa§cb§f", components(customName(name), null));
    }

    @Test
    void shulkerLineFormattingIsResetBeforeCount() {
        Component name = Component.text("a").append(Component.text("b").decorate(TextDecoration.BOLD));
        assertShulkerLine("§fa§lb§r§f", components(customName(name), null));
    }

    @Test
    void shulkerLineOwnItalicIsResetBeforeCount() {
        assertShulkerLine("§f§ocustom§r§f",
            components(customName(Component.text("custom").decorate(TextDecoration.ITALIC)), null));
    }

    @Test
    void shulkerLineLegacyColourIsUndoneBeforeCount() {
        assertShulkerLine("§f§cFoo§f", components(itemName(Component.text("§cFoo")), null));
    }

    @Test
    void shulkerLineShowsBookTitle() {
        assertShulkerLine("§fTitle", book("Title"));
    }

    // --- written book title: Java's custom name too, but not italic ---

    @Test
    void bookTitleIsTheNameWithoutItalic() {
        assertName("§r§fTitle", book("Title"));
    }

    @Test
    void blankBookTitleIsNoName() {
        assertName(null, book(" "));
        // Java's StringUtil#isBlank counts space characters too
        assertName(null, book("\u00a0"));
    }

    @Test
    void customNameComesBeforeBookTitle() {
        DataComponents components = book("Title");
        components.put(DataComponentTypes.CUSTOM_NAME, Component.text("custom"));
        assertName("§fcustom", components);
    }

    // --- potions: named after potion_contents, never item_name ---

    @Test
    void potionIgnoresItemName() {
        DataComponents components = components(itemName(Component.text("Foo")), null);
        components.put(DataComponentTypes.POTION_CONTENTS, Potion.SWIFTNESS.toComponent());
        run(() -> {
            when(mapping.getJavaItem()).thenReturn(mock(PotionItem.class, CALLS_REAL_METHODS));
            // The client names the potion itself
            assertNull(ItemTranslator.getCustomName(session, components, mapping));
        });
    }

    @Test
    void potionWithoutPotionInPatchIsUncraftable() {
        // Java reads the item's own, empty potion_contents
        DataComponents components = components(itemName(Component.text("Mana")), null);
        run(() -> {
            mockPotionItem();
            assertEquals("§r§f" + MinecraftLocale.getLocaleString("item.minecraft.potion.effect.empty", LOCALE),
                ItemTranslator.getCustomName(session, components, mapping));
        });
    }

    @Test
    void potionWithRemovedPotionUsesItemName() {
        DataComponents components = components(itemName(Component.text("X")), null);
        components.put(DataComponentTypes.POTION_CONTENTS, null);
        run(() -> {
            mockPotionItem();
            assertEquals("§r§fX", ItemTranslator.getCustomName(session, components, mapping));
        });
    }

    private void mockPotionItem() {
        PotionItem potion = mock(PotionItem.class, CALLS_REAL_METHODS);
        doReturn("item.minecraft.potion").when(potion).translationKey();
        doReturn(new PotionContents(-1, -1, List.of(), null)).when(potion).getComponent(any(), eq(DataComponentTypes.POTION_CONTENTS));
        doReturn(null).when(potion).getComponent(any(), eq(DataComponentTypes.RARITY));
        when(mapping.getJavaItem()).thenReturn(potion);
    }

    // --- hidden tooltip: Java shows no name ---

    @Test
    void hiddenTooltipHasEmptyName() {
        DataComponents components = components(customName(Component.text("custom")), Rarity.EPIC);
        components.put(DataComponentTypes.TOOLTIP_DISPLAY, new TooltipDisplay(false, true, List.of()));
        assertName("", components);
        // Java's content line doesn't look at the item's own tooltip settings
        assertShulkerLine("§fcustom", components);
    }

    // --- lore: client already applies §5§o to every line ---

    @Test
    void lorePlainNeedsNoCodes() {
        assertEquals(List.of("lore"), lore(Component.text("lore")));
    }

    @Test
    void loreOwnColourKeepsClientItalic() {
        assertEquals(List.of("§clore"), lore(Component.text("lore", NamedTextColor.RED)));
    }

    @Test
    void loreOwnBold() {
        assertEquals(List.of("§llore"), lore(Component.text("lore").decorate(TextDecoration.BOLD)));
    }

    @Test
    void loreExplicitNonItalicNeedsReset() {
        assertEquals(List.of("§r§5lore"), lore(Component.text("lore").decoration(TextDecoration.ITALIC, false)));
    }

    @Test
    void loreChildrenOnlyChangeColour() {
        Component line = Component.text("custom")
            .append(Component.text("Lore", NamedTextColor.GREEN))
            .append(Component.text("Test"));
        assertEquals(List.of("custom§aLore§5Test"), lore(line));
    }

    @Test
    void loreBoldChildIsResetAfterwards() {
        Component line = Component.text("a")
            .append(Component.text("b").decorate(TextDecoration.BOLD))
            .append(Component.text("c"));
        assertEquals(List.of("a§lb§r§5§oc"), lore(line));
    }

    @Test
    void loreKeepsEveryLineIncludingEmptyOnes() {
        assertEquals(List.of("a", "", "b"), lore(Component.text("a"), Component.empty(), Component.text("b")));
    }

    @Test
    void loreThatLooksLikeRawtextJsonIsNotParsedByTheClient() {
        // The client would show the rawtext instead of the literal line; a leading code equal to the client
        // colour stops the JSON parse without changing the look.
        String json = "{\"rawtext\":[{\"text\":\"x\"}]}";
        assertEquals(List.of("§5" + json), lore(Component.text(json)));
    }

    // --- names from translations ---

    @Test
    void noNameComponentsUseTheItemTranslation() {
        // Java: item_name defaults to the item's translation key; rarity colour, no italic.
        assertTranslatedName("§r§fTest Item", components(null, null));
    }

    @Test
    void itemTranslationUsesRarityColour() {
        assertTranslatedName("§r§dTest Item", components(null, Rarity.EPIC));
    }

    @Test
    void itemTranslationOfEnchantedItemUsesRaisedRarity() {
        assertTranslatedName("§r§bTest Item", enchanted(components(null, null)));
    }

    @Test
    void translatableCustomNameArgumentsKeepOwnColour() {
        assertName("§bA§f and §cB", components(customName(Component.translatable("test.with_args",
            Component.text("A", NamedTextColor.AQUA), Component.text("B", NamedTextColor.RED))), null));
    }

    @Test
    void untranslatedKeyIsUsedAsTheFormat() {
        // PR example: {translate:"custom%s%sTest",with:[{text:Name,color:green},{text:Text,color:yellow}]}
        // Java uses a missing key itself as the format string, so the arguments are still filled in.
        assertName("§fcustom§aName§eText§fTest", components(customName(Component.translatable("custom%s%sTest",
            Component.text("Name", NamedTextColor.GREEN), Component.text("Text", NamedTextColor.YELLOW))), null));
    }

    // --- player heads: Java names them from the profile component, never from a looked-up profile ---

    @Test
    void headIsNamedFromProfileName() {
        assertHeadName("§r§eSteve's Head", head(profile("Steve"), null));
    }

    @Test
    void headProfileWithoutNameFallsBackToItemName() {
        // A profile given only by UUID: Java shows the item name, even once the profile could be looked up.
        DataComponents components = head(new ResolvableProfile(new GameProfile(UUID.randomUUID(), null)), null);
        components.put(DataComponentTypes.ITEM_NAME, Component.translatable("block.minecraft.player_head"));
        assertHeadName("§r§ePlayer Head", components);
    }

    @Test
    void headProfileNameBeatsItemName() {
        DataComponents components = head(profile("Steve"), null);
        components.put(DataComponentTypes.ITEM_NAME, Component.text("itemName"));
        assertHeadName("§r§eSteve's Head", components);
    }

    @Test
    void headCustomNameBeatsProfileName() {
        assertHeadName("§ecustom", head(profile("Steve"), Component.text("custom")));
    }

    // --- Java-only enchantments, which Geyser adds as lore (client prefix §5§o) ---

    @Test
    void javaOnlyEnchantmentIsGrayAndUpright() {
        assertEquals(List.of("§r§7Breach II"), enchantmentLore(Component.text("Breach"), 4, false, 2));
    }

    @Test
    void enchantmentWithMaxLevelOneHasNoLevel() {
        // Java only adds the level when level != 1 or the max level != 1
        assertEquals(List.of("§r§7Breach"), enchantmentLore(Component.text("Breach"), 1, false, 1));
    }

    @Test
    void enchantmentLevelOneOfMultiLevelEnchantmentKeepsLevel() {
        assertEquals(List.of("§r§7Breach I"), enchantmentLore(Component.text("Breach"), 4, false, 1));
    }

    @Test
    void curseIsRed() {
        assertEquals(List.of("§r§cCurse of Test"), enchantmentLore(Component.text("Curse of Test"), 1, true, 1));
    }

    @Test
    void enchantmentDescriptionOwnColourWins() {
        assertEquals(List.of("§r§aBreach II"), enchantmentLore(Component.text("Breach", NamedTextColor.GREEN), 4, true, 2));
    }

    @Test
    void hiddenEnchantmentsGetNoLines() {
        DataComponents components = with(DataComponentTypes.ENCHANTMENTS, new ItemEnchantments(Map.of(ENCHANTMENT_ID, 2)));
        components.put(DataComponentTypes.TOOLTIP_DISPLAY, new TooltipDisplay(false, false, List.of(DataComponentTypes.ENCHANTMENTS)));
        assertEquals(List.of(), lore(components, new JavaOnlyEnchantment(Component.text("Breach"), 4, false)::register));
    }

    @Test
    void enchantmentLinesComeBeforeLore() {
        assertEquals(List.of("§r§7Breach II", "lore"), enchantmentLore(new JavaOnlyEnchantment(Component.text("Breach"), 4, false),
            2, List.of(Component.text("lore"))));
    }

    @Test
    void enchantmentsInTooltipOrderComeFirst() {
        // Java lists the enchantments of the tooltip_order tag first, in its order, then the others
        List<JavaOnlyEnchantment> enchantments = List.of(new JavaOnlyEnchantment(42, Component.text("Second"), 1, false),
            new JavaOnlyEnchantment(43, Component.text("First"), 1, false), new JavaOnlyEnchantment(44, Component.text("Untagged"), 1, false));
        DataComponents components = with(DataComponentTypes.ENCHANTMENTS, new ItemEnchantments(Map.of(42, 1, 43, 1, 44, 1)));
        assertEquals(List.of("§r§7First", "§r§7Second", "§r§7Untagged"), lore(components, session -> {
            enchantments.forEach(enchantment -> enchantment.register(session));
            when(session.javaRegistries().rawTag(EnchantmentTag.TOOLTIP_ORDER)).thenReturn(IntList.of(43, 42));
        }));
    }

    // --- other Java tooltip lines Geyser adds as lore, with the gray default GoatHornItem gives the instrument line ---

    @Test
    void tooltipLineInLoreIsGrayUpright() {
        run(() -> assertEquals("§r§7line",
            ItemTranslator.convertLoreLine(session, tooltipLine(Component.text("line")))));
    }

    @Test
    void tooltipLineInLoreKeepsOwnColour() {
        run(() -> assertEquals("§r§cline",
            ItemTranslator.convertLoreLine(session, tooltipLine(Component.text("line", NamedTextColor.RED)))));
    }

    // --- helpers ---

    private void assertName(String expected, DataComponents components) {
        run(() -> assertEquals(expected,
            ItemTranslator.getCustomName(session, components, mapping)));
    }

    private void assertShulkerLine(String expected, DataComponents components) {
        run(() -> assertEquals(expected,
            ItemTranslator.getContainerLineName(session, components, mapping)));
    }

    private void assertTranslatedName(String expected, DataComponents components) {
        run(() -> {
            when(mapping.hasTranslation()).thenReturn(true);
            when(mapping.getTranslationString()).thenReturn("item.minecraft.test_item");
            assertEquals(expected, ItemTranslator.getCustomName(session, components, mapping));
        });
    }

    private void assertHeadName(String expected, DataComponents components) {
        run(() -> {
            when(mapping.getJavaItem()).thenReturn(mock(PlayerHeadItem.class, CALLS_REAL_METHODS));
            assertEquals(expected, ItemTranslator.getCustomName(session, components, mapping));
        });
    }

    private static DataComponents book(String title) {
        WrittenBookContent book = mock(WrittenBookContent.class);
        when(book.getTitle()).thenReturn(new Filterable<>(title, null));
        return with(DataComponentTypes.WRITTEN_BOOK_CONTENT, book);
    }

    private static ResolvableProfile profile(String name) {
        return new ResolvableProfile(new GameProfile(UUID.randomUUID(), name));
    }

    /** A player head stack: Java's default rarity for player_head is uncommon. */
    private static DataComponents head(ResolvableProfile profile, Component customName) {
        DataComponents components = with(DataComponentTypes.PROFILE, profile);
        components.put(DataComponentTypes.RARITY, Rarity.UNCOMMON.ordinal());
        if (customName != null) {
            components.put(DataComponentTypes.CUSTOM_NAME, customName);
        }
        return components;
    }

    private static final int ENCHANTMENT_ID = 42;

    /** A Java-only enchantment (no Bedrock equivalent) the session's registry knows under the given id. */
    private record JavaOnlyEnchantment(int id, Component description, int maxLevel, boolean curse) {
        JavaOnlyEnchantment(Component description, int maxLevel, boolean curse) {
            this(ENCHANTMENT_ID, description, maxLevel, curse);
        }

        void register(GeyserSession session) {
            Enchantment enchantment = new Enchantment(Set.of(), mock(GeyserHolderSet.class), maxLevel, description, 1,
                mock(GeyserHolderSet.class), null);
            when(session.javaRegistries().registry(JavaRegistries.ENCHANTMENT).get(id)).thenReturn(Optional.of(enchantment));
            when(session.javaRegistries().is(EnchantmentTag.CURSE, id)).thenReturn(curse);
        }
    }

    private List<String> enchantmentLore(Component description, int maxLevel, boolean curse, int level) {
        return enchantmentLore(new JavaOnlyEnchantment(description, maxLevel, curse), level, List.of());
    }

    private List<String> enchantmentLore(JavaOnlyEnchantment enchantment, int level, List<Component> lore) {
        DataComponents components = with(DataComponentTypes.ENCHANTMENTS, new ItemEnchantments(Map.of(ENCHANTMENT_ID, level)));
        if (!lore.isEmpty()) {
            components.put(DataComponentTypes.LORE, lore);
        }
        return lore(components, enchantment::register);
    }

    private List<String> lore(Component... lines) {
        return lore(with(DataComponentTypes.LORE, List.of(lines)), session -> {});
    }

    private List<String> lore(DataComponents components, Consumer<GeyserSession> setup) {
        BedrockItemBuilder builder = new BedrockItemBuilder();
        run(() -> {
            setup.accept(session);
            new Item("test", Item.builder().components(new DataComponents(new HashMap<>())))
                .translateComponentsToBedrock(session, components, TooltipOptions.fromComponents(components), builder);
        });
        return builder.getOrCreateLore();
    }

    /** Java's gray default for enchantment and instrument lines. */
    private static Component tooltipLine(Component line) {
        return line.colorIfAbsent(NamedTextColor.GRAY);
    }

    private static DataComponents enchanted(DataComponents components) {
        // Enchantment id 0 at level 1; the id does not matter for rarity
        components.put(DataComponentTypes.ENCHANTMENTS, new ItemEnchantments(Map.of(0, 1)));
        return components;
    }

    private static Map.Entry<DataComponentType<Component>, Component> customName(Component name) {
        return Map.entry(DataComponentTypes.CUSTOM_NAME, name);
    }

    private static Map.Entry<DataComponentType<Component>, Component> itemName(Component name) {
        return Map.entry(DataComponentTypes.ITEM_NAME, name);
    }

    private static DataComponents components(Map.Entry<DataComponentType<Component>, Component> name, Rarity rarity) {
        DataComponents components = new DataComponents(new HashMap<>());
        if (name != null) {
            components.put(name.getKey(), name.getValue());
        }
        if (rarity != null) {
            components.put(DataComponentTypes.RARITY, rarity.ordinal());
        }
        return components;
    }

    private static <T> DataComponents with(DataComponentType<T> type, T value) {
        DataComponents components = new DataComponents(new HashMap<>());
        components.put(type, value);
        return components;
    }
}
