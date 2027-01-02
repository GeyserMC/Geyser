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
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoundCacheTest {
    @Test
    void stoppingMusicKeepsOtherCategories() {
        SoundCache cache = new SoundCache();
        cache.record(SoundCategory.MUSIC, "track");
        cache.record(SoundCategory.MUSIC, "track");
        cache.record(SoundCategory.MASTER, "bell");
        assertEquals(Set.of("track"), cache.remove(SoundCategory.MUSIC));
        assertTrue(cache.remove(SoundCategory.MUSIC).isEmpty());
        assertEquals(Set.of("bell"), cache.remove(SoundCategory.MASTER));
    }

    @Test
    void namedAndGlobalStopsForgetSounds() {
        SoundCache cache = new SoundCache();
        cache.record(SoundCategory.MUSIC, "track");
        cache.record(SoundCategory.MASTER, "track");
        cache.remove("track");
        assertTrue(cache.remove(SoundCategory.MUSIC).isEmpty());
        assertTrue(cache.remove(SoundCategory.MASTER).isEmpty());
        cache.record(SoundCategory.MUSIC, "other");
        cache.clear();
        assertTrue(cache.remove(SoundCategory.MUSIC).isEmpty());
    }
}
