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

package org.geysermc.geyser.pack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.geysermc.geyser.item.exception.InvalidCustomMappingsFileException;
import org.geysermc.geyser.registry.mappings.util.MappingsUtil;
import org.geysermc.geyser.registry.mappings.util.NodeReader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

public record GeyserManifest(UUID uuid, GeyserMetadata metadata, int version) {

    public boolean uuidAndVersionEqual(GeyserManifest other) {
        return other.uuid.equals(uuid) && other.version == version;
    }

    public static GeyserManifest tryLoad(Path manifest) throws IOException {
        JsonObject root = readMappingsRootSafely(manifest);
        try {
            UUID uuid = MappingsUtil.readOrThrow(root, "uuid", NodeReader.UUID, "reading pack manifest");
            GeyserMetadata metadata = GeyserMetadata.read(root, "reading pack manifest");
            int version = MappingsUtil.readOrThrow(root, "pack_version", NodeReader.NON_NEGATIVE_INT, "reading pack manifest");
            return new GeyserManifest(uuid, metadata, version);
        } catch (InvalidCustomMappingsFileException exception) {
            throw new IOException("Malformed manifest: ", exception);
        }
    }

    private static JsonObject readMappingsRootSafely(Path file) throws IOException {
        JsonElement root;
        try {
            root = new JsonParser().parse(Files.readString(file));
        } catch (JsonParseException exception) {
            throw new IOException("Malformed manifest: ", exception);
        }

        if (!root.isJsonObject()) {
            throw new IllegalStateException("Malformed manifest: is not a JSON object!");
        }

        JsonObject mappingsRoot = root.getAsJsonObject();
        JsonElement formatVersion = mappingsRoot.get("format_version");
        if (formatVersion == null || !formatVersion.isJsonPrimitive() || formatVersion.getAsInt() != 1) {
            throw new IllegalStateException("Manifest must specify \"format_version\" as a number, and it must be 1");
        }
        return mappingsRoot;
    }
}
