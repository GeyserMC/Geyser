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

package org.geysermc.geyser.gametest.util;

import it.unimi.dsi.fastutil.objects.Object2ObjectRBTreeMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.GeyserLogger;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Compares Geyser's predictions of a Java client with what the Java code does, counts how many Geyser decides, and
 * groups the disagreements. Geyser predicting nothing (null) means the case isn't modelled: it's counted, not compared.
 */
public final class PredictionTally {
    private final Map<String, int[]> counts = new Object2ObjectRBTreeMap<>();
    private final Map<String, Mismatch> mismatches = new Object2ObjectRBTreeMap<>();
    private final Map<String, String> skipped = new Object2ObjectRBTreeMap<>();
    private final List<KnownMismatch> known;
    private final Set<KnownMismatch> seenKnown = new ObjectOpenHashSet<>();

    public PredictionTally(List<KnownMismatch> known) {
        this.known = known;
    }

    public void compare(String check, String subject, String item, @Nullable String geyser, String java, Supplier<String> context) {
        // decided, unknown, mismatched, known mismatches
        int[] count = counts.computeIfAbsent(check, _ -> new int[4]);
        if (geyser == null) {
            count[1]++;
            return;
        }
        count[0]++;
        if (geyser.equals(java)) {
            return;
        }
        KnownMismatch knownMismatch = known.stream().filter(entry -> entry.matches(check, subject, item)).findFirst().orElse(null);
        if (knownMismatch != null) {
            seenKnown.add(knownMismatch);
            count[3]++;
            return;
        }
        count[2]++;
        mismatches.computeIfAbsent(check + " " + subject + " " + item + " geyser=" + geyser + " java=" + java,
            _ -> new Mismatch(context.get())).cases++;
    }

    public void skip(String subject, String reason) {
        skipped.putIfAbsent(subject, reason);
    }

    public void skip(String subject, Throwable error) {
        StackTraceElement[] trace = error.getStackTrace();
        skip(subject, error + (trace.length == 0 ? "" : " at " + trace[0]));
    }

    /**
     * Logs the coverage and the disagreements.
     *
     * @return why the test fails, or null if it passes
     */
    public @Nullable String report(String name) {
        GeyserLogger logger = GeyserImpl.getInstance().getLogger();
        counts.forEach((check, count) -> logger.info("%s %s: %d decided, %d not modelled, %d disagree, %d known disagreements"
            .formatted(name, check, count[0], count[1], count[2], count[3])));
        skipped.forEach((subject, reason) -> logger.info(name + " skipped " + subject + ": " + reason));
        mismatches.forEach((key, mismatch) -> logger.error(name + " disagrees: " + key + " (" + mismatch.cases + " cases, e.g. " + mismatch.example + ")"));
        List<KnownMismatch> stale = known.stream().filter(entry -> !seenKnown.contains(entry)).toList();
        stale.forEach(entry -> logger.error(name + " known disagreement no longer happens, remove it: " + entry));
        // A check that decides nothing compares nothing, so it would pass however wrong Geyser is
        List<String> undecided = counts.entrySet().stream().filter(entry -> entry.getValue()[0] == 0).map(Map.Entry::getKey).toList();
        undecided.forEach(check -> logger.error(name + " " + check + " decided no cases"));

        if (mismatches.isEmpty() && stale.isEmpty() && undecided.isEmpty()) {
            return null;
        }
        return name + ": " + mismatches.size() + " disagreements with Java, " + stale.size() + " stale known disagreements, "
            + undecided.size() + " checks that decided no cases; see the log";
    }

    /**
     * A disagreement where Geyser is wrong and not fixed yet. The check, subject and item are regular expressions.
     */
    public record KnownMismatch(String check, String subject, String item, String why) {
        boolean matches(String check, String subject, String item) {
            return check.matches(this.check) && subject.matches(this.subject) && item.matches(this.item);
        }
    }

    private static final class Mismatch {
        private final String example;
        private int cases;

        private Mismatch(String example) {
            this.example = example;
        }
    }
}
