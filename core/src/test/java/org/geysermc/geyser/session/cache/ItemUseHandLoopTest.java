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

package org.geysermc.geyser.session.cache;

import org.cloudburstmc.protocol.bedrock.codec.v2259.Bedrock_v2259;
import org.cloudburstmc.protocol.bedrock.data.inventory.HandSlot;
import org.geysermc.geyser.session.GeyserSession;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ItemUseHandLoopTest {
    private static final int PROTOCOL_26_70 = Bedrock_v2259.CODEC.getProtocolVersion();

    @Test
    void itemUseByBlockClickIsPerHandAndClick() {
        GeyserSession session = session(PROTOCOL_26_70);
        ItemUseHandLoop loop = new ItemUseHandLoop(session);

        loop.itemUsedByBlockClick(HandSlot.MAINHAND);
        assertFalse(loop.itemUseStep(HandSlot.MAINHAND));
        assertTrue(loop.itemUseStep(HandSlot.OFFHAND));

        // A new click starts on a later client tick
        when(session.getClientTicks()).thenReturn(11L);
        assertTrue(loop.itemUseStep(HandSlot.MAINHAND));
    }

    @Test
    void anEntityIsInteractedWithOncePerClick() {
        GeyserSession session = session(PROTOCOL_26_70);
        ItemUseHandLoop loop = new ItemUseHandLoop(session);

        assertTrue(loop.entityClickStep());
        // The main hand's interaction passed, so the offhand is tried
        assertTrue(loop.entityClickStep());
        loop.entityInteracted();
        assertFalse(loop.entityClickStep());
        // Only entity clicks stop
        assertTrue(loop.itemUseStep(HandSlot.OFFHAND));

        when(session.getClientTicks()).thenReturn(11L);
        assertTrue(loop.entityClickStep());
    }

    @Test
    void olderClientsAreNotChanged() {
        ItemUseHandLoop loop = new ItemUseHandLoop(session(PROTOCOL_26_70 - 1));

        loop.itemUsedByBlockClick(HandSlot.MAINHAND);
        loop.entityInteracted();
        assertTrue(loop.itemUseStep(HandSlot.MAINHAND));
        assertTrue(loop.entityClickStep());
    }

    private static GeyserSession session(int protocolVersion) {
        GeyserSession session = mock(GeyserSession.class);
        when(session.protocolVersion()).thenReturn(protocolVersion);
        when(session.getClientTicks()).thenReturn(10L);
        return session;
    }
}
