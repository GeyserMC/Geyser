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

package org.geysermc.geyser.inventory;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.geysermc.geyser.configuration.GeyserConfig;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.registry.type.ItemMapping;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.Filterable;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.WrittenBookContent;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundRenameItemPacket;
import org.junit.jupiter.api.Test;

import java.util.HashMap;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AnvilContainerTest {
    @Test
    void unchangedNameKeepsTheNameGeyserSent() {
        run(Component.text("custom", NamedTextColor.RED), (session, anvil) -> {
            String sent = anvil.bedrockInputName(session);
            assertEquals("§ccustom", sent);
            assertEquals(sent, anvil.checkForRename(session, sent));
            verify(session).sendDownstreamGamePacket(new ServerboundRenameItemPacket("custom"));
        });
    }

    @Test
    void addedFormattingIsNotARename() {
        run(Component.text("custom"), (session, anvil) -> {
            assertEquals("§fcustom", anvil.checkForRename(session, "§lcustom"));
            verify(session).sendDownstreamGamePacket(new ServerboundRenameItemPacket("custom"));
        });
    }

    @Test
    void changedTextIsRenamedWithoutFormatting() {
        run(Component.text("custom"), (session, anvil) -> {
            assertEquals("other", anvil.checkForRename(session, "§lother"));
            verify(session).sendDownstreamGamePacket(new ServerboundRenameItemPacket("other"));
        });
    }

    @Test
    void noCustomNameRestoresAnEmptyName() {
        run(null, (session, anvil) -> {
            // A translated name is what Geyser sends for an item without custom name, but not what the anvil shows
            ItemMapping mapping = session.getItemMappings().getMapping(1);
            when(mapping.hasTranslation()).thenReturn(true);
            when(mapping.getTranslationString()).thenReturn("item.minecraft.stick");
            assertEquals("", anvil.checkForRename(session, ""));
            verify(session).sendDownstreamGamePacket(new ServerboundRenameItemPacket(""));
        });
    }

    @Test
    void unchangedNameIsNotARenameWithLegacyCodesAllowed() {
        run(Component.text("custom"), false, (session, anvil) -> {
            assertEquals("§fcustom", anvil.checkForRename(session, "§fcustom"));
            verify(session).sendDownstreamGamePacket(new ServerboundRenameItemPacket("custom"));
        });
    }

    @Test
    void codesGeyserSentAreNotPartOfARename() {
        run(Component.text("custom"), false, (session, anvil) -> {
            assertEquals("custom2", anvil.checkForRename(session, "§fcustom2"));
            verify(session).sendDownstreamGamePacket(new ServerboundRenameItemPacket("custom2"));
        });
    }

    @Test
    void addedCodesAreSentWithLegacyCodesAllowed() {
        run(Component.text("custom"), false, (session, anvil) -> {
            assertEquals("§ccustom", anvil.checkForRename(session, "§ccustom"));
            verify(session).sendDownstreamGamePacket(new ServerboundRenameItemPacket("§ccustom"));
        });
    }

    @Test
    void untouchedItemNameIsNotARename() {
        DataComponents components = new DataComponents(new HashMap<>());
        components.put(DataComponentTypes.ITEM_NAME, Component.text("Foo"));
        run(components, true, (session, anvil) -> {
            String sent = anvil.bedrockInputName(session);
            assertEquals("§r§fFoo", sent);
            assertTrue(anvil.isNameUnchanged(session, sent));
            assertTrue(anvil.isNameUnchanged(session, "Foo"));
        });
    }

    @Test
    void bookTitleIsNotARename() {
        WrittenBookContent book = mock(WrittenBookContent.class);
        when(book.getTitle()).thenReturn(new Filterable<>("Title", null));
        DataComponents components = new DataComponents(new HashMap<>());
        components.put(DataComponentTypes.WRITTEN_BOOK_CONTENT, book);
        run(components, true, (session, anvil) -> {
            assertEquals("§r§fTitle", anvil.checkForRename(session, "Title"));
            verify(session).sendDownstreamGamePacket(new ServerboundRenameItemPacket("Title"));
        });
    }

    @Test
    void blankNameOnlyRenamesACustomName() {
        run(null, (session, anvil) -> assertTrue(anvil.isNameUnchanged(session, " ")));
        run(Component.text("custom"), (session, anvil) -> assertFalse(anvil.isNameUnchanged(session, " ")));
    }

    private interface AnvilTest {
        void run(GeyserSession session, AnvilContainer anvil);
    }

    /** Mocks need the Geyser mock context, as ItemMapping initialises registries statically. */
    private static void run(Component customName, AnvilTest test) {
        // Bedrock rename text is stripped of all codes, as it is by default
        run(customName, true, test);
    }

    private static void run(Component customName, boolean blockLegacyCodes, AnvilTest test) {
        DataComponents components = new DataComponents(new HashMap<>());
        if (customName != null) {
            components.put(DataComponentTypes.CUSTOM_NAME, customName);
        }
        run(components, blockLegacyCodes, test);
    }

    private static void run(DataComponents components, boolean blockLegacyCodes, AnvilTest test) {
        mockContext(context -> {
            GeyserConfig.GameplayConfig gameplay = context.mock(GeyserConfig.GameplayConfig.class);
            when(gameplay.blockLegacyCodes()).thenReturn(blockLegacyCodes);
            when(context.mockOrSpy(GeyserConfig.class).gameplay()).thenReturn(gameplay);

            GeyserSession session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
            when(session.locale()).thenReturn("en_us");
            ItemMapping mapping = mock(ItemMapping.class);
            Item item = mock(Item.class);
            when(item.javaName(any(), any())).thenCallRealMethod();
            when(mapping.getJavaItem()).thenReturn(item);
            when(session.getItemMappings().getMapping(1)).thenReturn(mapping);

            GeyserItemStack input = mock(GeyserItemStack.class);
            when(input.getJavaId()).thenReturn(1);
            when(input.getComponents()).thenReturn(components);
            when(input.getComponent(DataComponentTypes.CUSTOM_NAME)).thenReturn(components.get(DataComponentTypes.CUSTOM_NAME));

            AnvilContainer anvil = mock(AnvilContainer.class, CALLS_REAL_METHODS);
            doReturn(input).when(anvil).getInput();
            test.run(session, anvil);
        });
    }
}
