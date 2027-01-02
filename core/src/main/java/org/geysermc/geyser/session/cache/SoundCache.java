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

package org.geysermc.geyser.session.cache;

import org.geysermc.mcprotocollib.protocol.data.game.level.sound.SoundCategory;

import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Bedrock stops sounds by name. Remember which names Java played under each category.
 */
public final class SoundCache {
    // Bedrock does not report when a sound finishes.
    private static final int MAX_NAMES_PER_CATEGORY = 128;
    private final EnumMap<SoundCategory, LinkedHashSet<String>> sounds = new EnumMap<>(SoundCategory.class);

    public void record(SoundCategory category, String sound) {
        LinkedHashSet<String> names = sounds.computeIfAbsent(category, ignored -> new LinkedHashSet<>());
        names.addLast(sound);
        if (names.size() > MAX_NAMES_PER_CATEGORY) {
            names.removeFirst();
        }
    }

    public Set<String> remove(SoundCategory category) {
        Set<String> names = sounds.remove(category);
        return names == null ? Set.of() : names;
    }

    public void remove(String sound) {
        sounds.values().forEach(names -> names.remove(sound));
    }

    public void clear() {
        sounds.clear();
    }
}
