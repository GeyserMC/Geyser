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

package org.geysermc.geyser.translator.protocol.bedrock;

import org.cloudburstmc.protocol.bedrock.packet.BookEditPacket;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.PlayerInventory;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.item.type.WrittenBookItem;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.BookEditCache;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.geyser.translator.protocol.Translator;
import org.geysermc.geyser.translator.text.MessageTranslator;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.Filterable;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.WritableBookContent;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundEditBookPacket;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

@Translator(packet = BookEditPacket.class)
public class BedrockBookEditTranslator extends PacketTranslator<BookEditPacket> {

    @Override
    public void translate(GeyserSession session, BookEditPacket packet) {
        if (packet.getText() != null && !packet.getText().isEmpty() && packet.getText().length() > WrittenBookItem.MAXIMUM_PAGE_EDIT_LENGTH) {
            session.getGeyser().getLogger().warning("Page length greater than server allowed!");
            return;
        }

        int hotbarSlot = packet.getInventorySlot();
        if (hotbarSlot < 0 || hotbarSlot > 8) {
            return;
        }

        PlayerInventory inventory = session.getPlayerInventory();
        // The slot can be one that the client selected just now, which Geyser hears of later. It is also the selected slot
        // for a book in the offhand, which the client only opens when the main hand has none (1.26.71).
        boolean offhand = !inventory.getItem(inventory.getOffsetForHotbar(hotbarSlot)).is(Items.WRITABLE_BOOK);
        int slot = offhand ? PlayerInventory.OFFHAND_SLOT : inventory.getOffsetForHotbar(hotbarSlot);
        GeyserItemStack itemStack = inventory.getItem(slot);
        if (itemStack.is(Items.WRITABLE_BOOK)) {
            DataComponents components = itemStack.getOrCreateComponents();
            ItemStack bookItem = new ItemStack(itemStack.getJavaId(), itemStack.getAmount(), components);
            List<String> pages = new LinkedList<>();

            WritableBookContent writableBookContent = components.get(DataComponentTypes.WRITABLE_BOOK_CONTENT);
            if (writableBookContent != null) {
                for (Filterable<String> page : writableBookContent.getPages()) {
                    pages.add(page.getRaw());
                }
            }
            List<String> oldPages = List.copyOf(pages);

            int page = packet.getPageNumber();
            if (page < 0 || WrittenBookItem.MAXIMUM_PAGE_COUNT <= page) {
                session.getGeyser().getLogger().warning("Edited page is out of acceptable bounds!");
                return;
            }
            switch (packet.getAction()) {
                case ADD_PAGE: {
                    // Inserting shifts every later page along, so the book can only grow up to the Java limit
                    if (pages.size() >= WrittenBookItem.MAXIMUM_PAGE_COUNT) {
                        return;
                    }
                    // Add empty pages in between
                    for (int i = pages.size(); i < page; i++) {
                        pages.add(i, "");
                    }
                    pages.add(page, MessageTranslator.convertIncomingToPlainText(packet.getText()));
                    break;
                }
                // Called whenever a page is modified
                case REPLACE_PAGE: {
                    if (page < pages.size()) {
                        if (pages.get(page).length() > WrittenBookItem.MAXIMUM_BEDROCK_PAGE_LENGTH) {
                            // The client only ever saw this page's truncated projection, so applying
                            // its edit would silently drop the rest of the page. Resync the held
                            // item instead; raw length is a close proxy for the converted length.
                            session.getPlayerInventoryHolder().updateSlot(slot);
                            return;
                        }
                        pages.set(page, MessageTranslator.convertIncomingToPlainText(packet.getText()));
                    } else {
                        // Add empty pages in between
                        for (int i = pages.size(); i < page; i++) {
                            pages.add(i, "");
                        }
                        pages.add(page, MessageTranslator.convertIncomingToPlainText(packet.getText()));
                    }
                    break;
                }
                case DELETE_PAGE: {
                    if (page < pages.size()) {
                        pages.remove(page);
                    }
                    break;
                }
                case SWAP_PAGES: {
                    int page2 = packet.getSecondaryPageNumber();
                    if (page < pages.size() && page2 >= 0 && page2 < pages.size()) {
                        Collections.swap(pages, page, page2);
                    }
                    break;
                }
                case SIGN_BOOK: {
                    // As of JE 1.20.5, client no longer adds title and author on its own
                    break;
                }
                default:
                    return;
            }
            // Remove empty pages at the end
            while (!pages.isEmpty()) {
                String currentPage = pages.getLast();
                if (currentPage.isEmpty()) {
                    pages.removeLast();
                } else {
                    break;
                }
            }

            // The client already sends two empty pages when it opens an empty book (1.26.71). Right after a hand swap, that
            // edit would clear the book that came to its slot.
            if (packet.getAction() != BookEditPacket.Action.SIGN_BOOK && pages.equals(oldPages)) {
                return;
            }

            List<Filterable<String>> filterablePages = new ArrayList<>(pages.size());
            for (String raw : pages) {
                filterablePages.add(new Filterable<>(raw, null));
            }
            components.put(DataComponentTypes.WRITABLE_BOOK_CONTENT, new WritableBookContent(filterablePages));

            // Update local copy
            inventory.setItem(slot, GeyserItemStack.from(session, bookItem), session);
            session.getPlayerInventoryHolder().updateInventory();

            String title;
            if (packet.getAction() == BookEditPacket.Action.SIGN_BOOK) {
                // Add title to packet so the server knows we're signing
                title = MessageTranslator.convertIncomingToPlainText(packet.getTitle());
                if (title.length() > WrittenBookItem.MAXIMUM_TITLE_LENGTH) {
                    session.getGeyser().getLogger().warning("Book title larger than server allows!");
                    return;
                }
            } else {
                title = null;
            }

            int javaSlot = offhand ? BookEditCache.JAVA_OFFHAND_SLOT : hotbarSlot;
            session.getBookEditCache().setPacket(new ServerboundEditBookPacket(javaSlot, pages, title));
            // There won't be any more book updates after this, so we can try sending the edit packet immediately
            if (packet.getAction() == BookEditPacket.Action.SIGN_BOOK) {
                session.getBookEditCache().checkForSend();
            }
        }
    }
}
