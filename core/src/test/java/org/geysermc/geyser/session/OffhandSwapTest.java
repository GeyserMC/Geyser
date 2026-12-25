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

package org.geysermc.geyser.session;

import io.netty.channel.EventLoop;
import org.geysermc.geyser.session.cache.BookEditCache;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundPlayerActionPacket;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.lang.reflect.Field;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OffhandSwapTest {

    /**
     * After the swap, the edit would be for a slot that no longer has the book.
     */
    @Test
    void sendsTheBookEditBeforeTheSwap() throws ReflectiveOperationException {
        GeyserSession session = mock(GeyserSession.class);
        BookEditCache bookEditCache = mock(BookEditCache.class);
        EventLoop eventLoop = mock(EventLoop.class);
        when(eventLoop.inEventLoop()).thenReturn(true);
        setField(session, "bookEditCache", bookEditCache);
        setField(session, "tickEventLoop", eventLoop);
        doCallRealMethod().when(session).ensureInEventLoop(any());
        doCallRealMethod().when(session).requestOffhandSwap();

        session.requestOffhandSwap();

        InOrder order = inOrder(bookEditCache, session);
        order.verify(bookEditCache).checkForSend();
        order.verify(session).sendDownstreamGamePacket(any(ServerboundPlayerActionPacket.class));
    }

    private static void setField(GeyserSession session, String name, Object value) throws ReflectiveOperationException {
        Field field = GeyserSession.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(session, value);
    }
}
