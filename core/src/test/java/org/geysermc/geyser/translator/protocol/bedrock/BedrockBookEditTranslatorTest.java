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

package org.geysermc.geyser.translator.protocol.bedrock;

import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.protocol.bedrock.packet.BookEditPacket;
import org.geysermc.geyser.configuration.GeyserConfig;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.PlayerInventory;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.BookEditCache;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.Filterable;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.WritableBookContent;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundEditBookPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BedrockBookEditTranslatorTest {
    private static final int HELD_SLOT = 2;
    /**
     * The slot a Java client sends for a book in the offhand, from BookEditScreen#saveChanges.
     */
    private static final int JAVA_OFFHAND_SLOT = 40;

    @Test
    void editsTheBookInTheOffhand() {
        withItems(Items.STICK, null, Items.WRITABLE_BOOK, player -> {
            player.send(edit(BookEditPacket.Action.ADD_PAGE, HELD_SLOT, 0, "text"));
            assertEquals(List.of(new ServerboundEditBookPacket(JAVA_OFFHAND_SLOT, List.of("text"), null)), player.sent);
            assertTrue(player.inventory.getItemInHand().is(Items.STICK));
            assertEquals(List.of("text"), pages(player.inventory.getOffhand()));
        });
    }

    /**
     * The client can edit a book in a hotbar slot before Geyser knows that the slot was selected.
     */
    @Test
    void editsTheBookInTheSlotTheClientSelected() {
        withItems(Items.WRITABLE_BOOK, Items.WRITABLE_BOOK, Items.WRITABLE_BOOK, player -> {
            player.send(edit(BookEditPacket.Action.ADD_PAGE, HELD_SLOT + 1, 0, "text"));
            assertEquals(List.of(new ServerboundEditBookPacket(HELD_SLOT + 1, List.of("text"), null)), player.sent);
            assertEquals(List.of(), pages(player.inventory.getItemInHand()));
            assertEquals(List.of(), pages(player.inventory.getOffhand()));
        });
        withItems(Items.STICK, Items.WRITABLE_BOOK, Items.AIR, player -> {
            player.send(edit(BookEditPacket.Action.ADD_PAGE, HELD_SLOT + 1, 0, "text"));
            assertEquals(List.of(new ServerboundEditBookPacket(HELD_SLOT + 1, List.of("text"), null)), player.sent);
        });
    }

    @Test
    void editsTheBookInTheMainHandFirst() {
        withItems(Items.WRITABLE_BOOK, null, Items.WRITABLE_BOOK, player -> {
            player.send(edit(BookEditPacket.Action.ADD_PAGE, HELD_SLOT, 0, "text"));
            assertEquals(List.of(new ServerboundEditBookPacket(HELD_SLOT, List.of("text"), null)), player.sent);
        });
    }

    @Test
    void ignoresEditsWithoutABook() {
        withItems(Items.STICK, null, Items.STICK, player -> {
            player.send(edit(BookEditPacket.Action.ADD_PAGE, HELD_SLOT, 0, "text"));
            assertEquals(List.of(), player.sent);
        });
    }

    @Test
    void ignoresSlotsOutsideTheHotbar() {
        withItems(Items.STICK, null, Items.WRITABLE_BOOK, player -> {
            player.send(edit(BookEditPacket.Action.ADD_PAGE, -1, 0, "text"));
            player.send(edit(BookEditPacket.Action.ADD_PAGE, 9, 0, "text"));
            assertEquals(List.of(), player.sent);
        });
    }

    /**
     * After a hand swap that Geyser hasn't heard back about, the edit would clear the book that came to the main hand.
     */
    @Test
    void openingAnEmptyBookSendsNoEdit() {
        withItems(Items.WRITABLE_BOOK, null, Items.AIR, player -> {
            player.send(edit(BookEditPacket.Action.REPLACE_PAGE, HELD_SLOT, 0, ""));
            player.send(edit(BookEditPacket.Action.REPLACE_PAGE, HELD_SLOT, 1, ""));
            assertEquals(List.of(), player.sent);

            BookEditPacket sign = edit(BookEditPacket.Action.SIGN_BOOK, HELD_SLOT, 0, "");
            sign.setTitle("title");
            player.send(sign);
            assertEquals(List.of(new ServerboundEditBookPacket(HELD_SLOT, List.of(), "title")), player.sent);
        });
    }

    private static BookEditPacket edit(BookEditPacket.Action action, int slot, int page, String text) {
        BookEditPacket packet = new BookEditPacket();
        packet.setAction(action);
        packet.setInventorySlot(slot);
        packet.setPageNumber(page);
        packet.setText(text);
        return packet;
    }

    private static List<String> pages(GeyserItemStack book) {
        WritableBookContent content = book.getComponent(DataComponentTypes.WRITABLE_BOOK_CONTENT);
        return content == null ? List.of() : content.getPages().stream().map(Filterable::getRaw).toList();
    }

    private static void withItems(Item mainHand, @Nullable Item nextSlot, Item offhand, Consumer<Player> test) {
        mockContext(context -> {
            GeyserConfig.GameplayConfig gameplayConfig = mock(GeyserConfig.GameplayConfig.class);
            when(context.mockOrSpy(GeyserConfig.class).gameplay()).thenReturn(gameplayConfig);
            GeyserSession session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
            when(session.getMouseoverEntity()).thenReturn(null);
            BookEditCache cache = new BookEditCache(session);
            when(session.getBookEditCache()).thenReturn(cache);
            PlayerInventory inventory = new PlayerInventory(session);
            when(session.getPlayerInventory()).thenReturn(inventory);
            List<ServerboundEditBookPacket> sent = new ArrayList<>();
            doAnswer(invocation -> sent.add(invocation.getArgument(0)))
                .when(session).sendDownstreamGamePacket(any(ServerboundEditBookPacket.class));

            inventory.setHeldItemSlot(HELD_SLOT);
            inventory.setItem(inventory.getOffsetForHotbar(HELD_SLOT), GeyserItemStack.of(session, mainHand.javaId(), 1), session);
            if (nextSlot != null) {
                inventory.setItem(inventory.getOffsetForHotbar(HELD_SLOT + 1), GeyserItemStack.of(session, nextSlot.javaId(), 1), session);
            }
            inventory.setItem(PlayerInventory.OFFHAND_SLOT, GeyserItemStack.of(session, offhand.javaId(), 1), session);
            test.accept(new Player(session, inventory, sent));
        });
    }

    /**
     * @param sent the book edits that reached the Java server
     */
    private record Player(GeyserSession session, PlayerInventory inventory, List<ServerboundEditBookPacket> sent) {
        void send(BookEditPacket packet) {
            new BedrockBookEditTranslator().translate(session, packet);
            // The edit is sent before the player's next action
            session.getBookEditCache().checkForSend();
        }
    }
}
