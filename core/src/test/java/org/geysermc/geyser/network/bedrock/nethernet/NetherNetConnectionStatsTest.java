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

package org.geysermc.geyser.network.bedrock.nethernet;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NetherNetConnectionStatsTest {
    private static final NetherNetConnectionStats STATS = new NetherNetConnectionStats(
        "host -> srflx", 42, 300, 122_880, 262_144, 12, 3_072, 0, 15, 4, 1, 30);

    @Test
    void summary() {
        assertEquals("Steve: round trip 42 ms, queued 3.0 KiB, retransmitted 15, timeouts 1", STATS.summary("Steve"));
    }

    @Test
    void details() {
        assertEquals("""
            Steve (host -> srflx)
              Round trip: 42 ms, retransmit timeout 300 ms
              Windows: congestion 120.0 KiB, client receive 256.0 KiB
              Queued: 3.0 KiB to send (12 chunks in flight), 0 B received
              Retransmitted: 15 chunks (4 fast retransmits), timeouts: 1
              Gap reports from the client: 30""", STATS.details("Steve"));
    }

    @Test
    void bytes() {
        assertEquals("1023 B", NetherNetConnectionStats.bytes(1023));
        assertEquals("1.0 KiB", NetherNetConnectionStats.bytes(1024));
        assertEquals("1.5 MiB", NetherNetConnectionStats.bytes(1024 * 1536));
    }
}
