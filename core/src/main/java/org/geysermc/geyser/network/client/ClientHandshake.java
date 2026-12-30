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

package org.geysermc.geyser.network.client;

import com.google.gson.JsonObject;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.cloudburstmc.protocol.bedrock.packet.ScriptMessagePacket;
import org.geysermc.geyser.session.GeyserSession;

import java.util.List;

/**
 * The messages Geyser sends to find out what a custom client supports.
 */
public final class ClientHandshake {
    public static final String CHANNEL = "geyser:hello";
    public static final int MIN_PROTOCOL_VERSION = 1;
    public static final int PROTOCOL_VERSION = 1;

    private ClientHandshake() {
    }

    public static void sendHello(@NonNull GeyserSession session) {
        JsonObject json = new JsonObject();
        json.addProperty("protocol", PROTOCOL_VERSION);
        sendJson(session, json);
    }

    /**
     * Starts the protocol, or turns it off if there are no namespaces.
     *
     * @param session the session to send the namespaces to
     * @param protocol the protocol version to use
     * @param namespaces the namespaces, in the order of their numbers
     */
    public static void sendNamespaces(@NonNull GeyserSession session, int protocol, @NonNull List<String> namespaces) {
        JsonObject numbers = new JsonObject();
        for (int i = 0; i < namespaces.size(); i++) {
            numbers.addProperty(namespaces.get(i), i);
        }

        JsonObject json = new JsonObject();
        json.addProperty("protocol", protocol);
        json.add("namespaces", numbers);
        sendJson(session, json);
    }

    private static void sendJson(GeyserSession session, JsonObject json) {
        ScriptMessagePacket packet = new ScriptMessagePacket();
        packet.setChannel(CHANNEL);
        packet.setMessage(json.toString());
        session.sendUpstreamPacket(packet);
    }
}
