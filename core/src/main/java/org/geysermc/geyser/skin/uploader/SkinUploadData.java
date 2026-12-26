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

package org.geysermc.geyser.skin.uploader;

import com.google.gson.JsonObject;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.session.GeyserSession;

record SkinUploadData(String token, String clientData) {
    public static @Nullable SkinUploadData from(GeyserSession session) {
        String token = session.getToken();
        String clientData = session.getClientData().getOriginalString();
        if (token == null || clientData == null) {
            return null;
        }
        return new SkinUploadData(token, clientData);
    }

    /**
     * Returns the request body for the new skin conversion api
     */
    public String toConvertJson() {
        return toJson("clientData");
    }

    /**
     * Returns the message for the legacy skin uploader websocket
     */
    public String toLegacyJson() {
        return toJson("client_data");
    }

    private String toJson(String clientDataKey) {
        JsonObject node = new JsonObject();
        node.addProperty("token", token);
        node.addProperty(clientDataKey, clientData);
        return node.toString();
    }
}
