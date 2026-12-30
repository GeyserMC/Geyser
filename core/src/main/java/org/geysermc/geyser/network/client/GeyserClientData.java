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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.api.bedrock.client.ClientCapability;
import org.geysermc.geyser.api.bedrock.client.ClientData;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.network.bedrock.IllegalPacketException;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public record GeyserClientData(int protocol, @Nullable String name, @Nullable String version,
                               @NonNull Set<ClientCapability> capabilities, @NonNull Map<String, String> diagnostics
) implements ClientData {
    public static final GeyserClientData VANILLA = new GeyserClientData(0, null, null, Set.of(), Map.of());

    @Override
    public boolean isIdentified() {
        return this.name != null;
    }

    @Override
    public boolean supports(@NonNull ClientCapability capability) {
        for (ClientCapability supported : this.capabilities) {
            if (supported.version() >= capability.version() && supported.identifier().toString().equals(capability.identifier().toString())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Creates a {@link GeyserClientData} from a JSON string.
     *
     * @param json the JSON string
     * @return the client data
     * @throws IllegalPacketException if the JSON is not a valid reply to the handshake
     */
    public static GeyserClientData fromJson(@NonNull String json) {
        try {
            JsonObject object = JsonParser.parseString(json).getAsJsonObject();

            Set<ClientCapability> capabilities = new HashSet<>();
            for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject("capabilities").entrySet()) {
                capabilities.add(new ClientCapabilityImpl(Identifier.of(entry.getKey()), entry.getValue().getAsInt()));
            }

            Map<String, String> diagnostics = new HashMap<>();
            if (object.has("diagnostics")) {
                for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject("diagnostics").entrySet()) {
                    diagnostics.put(entry.getKey(), entry.getValue().getAsString());
                }
            }

            return new GeyserClientData(object.get("protocol").getAsInt(), object.get("name").getAsString(), object.get("version").getAsString(),
                    Set.copyOf(capabilities), Map.copyOf(diagnostics)
            );
        } catch (RuntimeException e) {
            throw new IllegalPacketException("Client sent an invalid handshake reply: " + e);
        }
    }
}
