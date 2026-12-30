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

package org.geysermc.geyser.translator.protocol.java;

import net.kyori.adventure.text.Component;
import org.geysermc.geyser.api.bedrock.client.ClientCapability;
import org.geysermc.geyser.network.client.GeyserClientProtocol;
import org.geysermc.geyser.network.client.message.CommandSuggestionsMessage;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.geyser.translator.protocol.Translator;
import org.geysermc.geyser.translator.text.MessageTranslator;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundCommandSuggestionsPacket;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Translator(packet = ClientboundCommandSuggestionsPacket.class)
public class JavaCommandSuggestionsTranslator extends PacketTranslator<ClientboundCommandSuggestionsPacket> {

    @Override
    public void translate(GeyserSession session, ClientboundCommandSuggestionsPacket packet) {
        if (!session.client().supports(ClientCapability.COMMAND_SUGGESTIONS)) {
            return;
        }

        if (packet.getTransactionId() != session.getSuggestionRequestId()) {
            return; // Replaced by a newer request
        }

        List<CommandSuggestionsMessage.Suggestion> suggestions = new ArrayList<>(packet.getMatches().length);
        for (int i = 0; i < packet.getMatches().length; i++) {
            Component tooltip = packet.getTooltips()[i];
            suggestions.add(new CommandSuggestionsMessage.Suggestion(packet.getMatches()[i],
                    Optional.ofNullable(tooltip).map(component -> MessageTranslator.convertMessageRaw(component, session.locale()))));
        }

        session.getNetwork().send(GeyserClientProtocol.PROTOCOL,
                new CommandSuggestionsMessage(packet.getTransactionId(), packet.getStart(), packet.getLength(), suggestions)
        );
    }
}
