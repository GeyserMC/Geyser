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

import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.BookEditCache;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InventoryHolderTest {

    /**
     * After the request, the edit could be for a slot that no longer has the book.
     */
    @Test
    void sendsTheBookEditBeforeItemsAreMoved() {
        GeyserSession session = mock(GeyserSession.class);
        BookEditCache bookEditCache = mock(BookEditCache.class);
        when(session.getBookEditCache()).thenReturn(bookEditCache);
        doThrow(new IllegalStateException("edit sent")).when(bookEditCache).checkForSend();

        // Without a translator, moving the items first would fail in another way
        InventoryHolder<Inventory> holder = new InventoryHolder<>(session, mock(Inventory.class), null);
        assertThrows(IllegalStateException.class, () -> holder.translateRequests(List.of()));
    }
}
