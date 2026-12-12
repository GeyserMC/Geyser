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

package org.geysermc.geyser.translator.protocol.java.entity;

import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.entity.type.Leashable;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.geyser.translator.protocol.Translator;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.entity.ClientboundSetEntityLinkPacket;

/**
 * Called when a leash is attached, removed or updated from an entity
 */
@Translator(packet = ClientboundSetEntityLinkPacket.class)
public class JavaSetEntityLinkTranslator extends PacketTranslator<ClientboundSetEntityLinkPacket> {

    @Override
    public void translate(GeyserSession session, ClientboundSetEntityLinkPacket packet) {
        Entity leashed = session.getEntityCache().getEntityByJavaId(packet.getEntityId());
        if (!(leashed instanceof Leashable leashable)) {
            return;
        }

        int holderId = packet.getAttachedToId();
        Entity holder = holderId == 0 ? null : session.getEntityCache().getEntityByJavaId(holderId);
        // The holder can spawn after this packet; like the Java client, attach the leash once it does
        // (https://mcsrc.dev/2/26.3/net/minecraft/client/multiplayer/ClientPacketListener#L1208-1213)
        session.getEntityCache().setDelayedLeashHolder(leashed, holder == null ? holderId : 0);
        leashable.setLeashHolder(holder);
    }
}
