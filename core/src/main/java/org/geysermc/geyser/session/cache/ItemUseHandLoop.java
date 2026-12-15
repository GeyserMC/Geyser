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

import org.cloudburstmc.protocol.bedrock.data.inventory.HandSlot;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.geysermc.geyser.session.GeyserSession;

/**
 * Tracks one right click of a 26.70+ client. The client tries the main hand, then the offhand, and sends one
 * transaction per step it tries, all before its next tick. Each step is forwarded as the client sends it, except one
 * that would repeat what an earlier step of the same click already did.
 * Older clients send only main hand steps, and are let through unchanged.
 */
public final class ItemUseHandLoop {
    private final GeyserSession session;

    private long clientTick = -1;
    private boolean entityInteracted;
    private boolean mainItemUsedByBlockClick;
    private boolean offhandItemUsedByBlockClick;

    public ItemUseHandLoop(GeyserSession session) {
        this.session = session;
    }

    private boolean tracksClicks() {
        return GameProtocol.is26_70orHigher(session.protocolVersion());
    }

    private void startTick() {
        if (session.getClientTicks() != clientTick) {
            clientTick = session.getClientTicks();
            entityInteracted = false;
            mainItemUsedByBlockClick = false;
            offhandItemUsedByBlockClick = false;
        }
    }

    /**
     * Called for a use of the held item without a block, before it is sent.
     *
     * @return false if the block click already sent the item use of this hand
     */
    public boolean itemUseStep(HandSlot hand) {
        if (!tracksClicks()) {
            return true;
        }
        startTick();
        return !(hand == HandSlot.MAINHAND ? mainItemUsedByBlockClick : offhandItemUsedByBlockClick);
    }

    /**
     * Called for a click on an entity, before it is sent.
     *
     * @return false if an earlier hand already interacted with an entity. The client tries the offhand anyway when its
     * interaction hand is outdated, or when the interaction only succeeds server-side.
     */
    public boolean entityClickStep() {
        if (!tracksClicks()) {
            return true;
        }
        startTick();
        return !entityInteracted;
    }

    /**
     * The entity click of this hand succeeded, after which a Java client tries no more hands.
     */
    public void entityInteracted() {
        startTick();
        entityInteracted = true;
    }

    /**
     * The block click already sent the item use of this hand, as Java does for items placed by looking at water.
     */
    public void itemUsedByBlockClick(HandSlot hand) {
        startTick();
        if (hand == HandSlot.MAINHAND) {
            mainItemUsedByBlockClick = true;
        } else {
            offhandItemUsedByBlockClick = true;
        }
    }
}
