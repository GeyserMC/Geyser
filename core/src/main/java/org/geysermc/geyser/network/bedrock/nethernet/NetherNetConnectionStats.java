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

import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.netty.channel.nethernet.NetherNetChannel;
import tel.schich.libdatachannel.SctpStats;

import java.util.Locale;

/**
 * How a NetherNet connection is doing, read from its SCTP association. The counters are totals since the
 * connection opened.
 *
 * @param path ICE candidate types of the selected path, such as {@code host -> srflx}, or null before one is selected
 * @param rttMillis smoothed round trip time
 * @param rtoMillis how long the association waits for an acknowledgement before it retransmits
 * @param congestionWindow bytes the association may have in flight
 * @param peerReceiveWindow bytes the client said it can still take
 * @param inFlightChunks DATA chunks sent and not yet acknowledged
 * @param sendQueueBytes bytes accepted for sending and not yet acknowledged
 * @param receiveQueueBytes bytes received and waiting for reassembly or ordering
 * @param retransmittedChunks DATA chunks sent again, by fast retransmit or timeout
 * @param fastRetransmits packets sent again because the client reported gaps
 * @param timeouts times the retransmission timer expired
 * @param gapReports acknowledgements from the client that reported missing data
 */
public record NetherNetConnectionStats(
    @Nullable String path,
    long rttMillis,
    long rtoMillis,
    long congestionWindow,
    long peerReceiveWindow,
    long inFlightChunks,
    long sendQueueBytes,
    long receiveQueueBytes,
    long retransmittedChunks,
    long fastRetransmits,
    long timeouts,
    long gapReports
) {

    /**
     * @return the channel's stats, or null while it has no SCTP association
     */
    public static @Nullable NetherNetConnectionStats of(NetherNetChannel channel) {
        SctpStats sctp = channel.sctpStats();
        if (sctp == null) {
            return null;
        }
        NetherNetChannel.Path selected = channel.selectedPath();
        String path = selected == null ? null : selected.localType() + " -> " + selected.remoteType();
        return new NetherNetConnectionStats(path, sctp.rtt().toMillis(), sctp.rto().toMillis(),
            sctp.congestionWindow(), sctp.peerReceiveWindow(), sctp.unackedChunks(), sctp.sendQueueBytes(),
            sctp.receiveQueueBytes(), sctp.retransmittedChunks(), sctp.fastRetransmits(), sctp.dataTimeouts(),
            sctp.gapSacks());
    }

    /**
     * @return one line for a list of players
     */
    public String summary(String player) {
        return player + ": round trip " + rttMillis + " ms, queued " + bytes(sendQueueBytes) + ", retransmitted "
            + retransmittedChunks + ", timeouts " + timeouts;
    }

    /**
     * @return everything about one player, a line each
     */
    public String details(String player) {
        return String.join("\n",
            player + (path == null ? "" : " (" + path + ")"),
            "  Round trip: " + rttMillis + " ms, retransmit timeout " + rtoMillis + " ms",
            "  Windows: congestion " + bytes(congestionWindow) + ", client receive " + bytes(peerReceiveWindow),
            "  Queued: " + bytes(sendQueueBytes) + " to send (" + inFlightChunks + " chunks in flight), "
                + bytes(receiveQueueBytes) + " received",
            "  Retransmitted: " + retransmittedChunks + " chunks (" + fastRetransmits + " fast retransmits), timeouts: "
                + timeouts,
            "  Gap reports from the client: " + gapReports);
    }

    static String bytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format(Locale.ROOT, "%.1f KiB", bytes / 1024.0);
        }
        return String.format(Locale.ROOT, "%.1f MiB", bytes / (1024.0 * 1024));
    }
}
