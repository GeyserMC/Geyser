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

package org.geysermc.geyser.registry.type;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.kyori.adventure.key.Key;

public record SoundMapping(String sound, float volume, float pitch) {

    public SoundMapping(Key sound) {
        this(sound.asMinimalString(), 1.0F, 1.0F);
    }

    public static SoundMapping read(JsonElement element) {
        if (element instanceof JsonPrimitive primitive && primitive.isString()) {
            return new SoundMapping(primitive.getAsString(), 1.0F, 1.0F);
        } else if (element instanceof JsonObject object) {
            JsonPrimitive sound = object.getAsJsonPrimitive("play_sound");
            JsonElement volume = object.get("volume");
            JsonElement pitch = object.get("pitch");
            assert sound != null : "mapping must have a \"play_sound\" key";
            return new SoundMapping(sound.getAsString(), volume == null ? 1.0F : volume.getAsFloat(), pitch == null ? 1.0F : pitch.getAsFloat());
        }
        throw new AssertionError("Sound mapping must either be a string or a JSON object, got: " + element);
    }
}
