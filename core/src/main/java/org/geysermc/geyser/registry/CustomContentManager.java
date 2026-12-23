/*
 * Copyright (c) 2019-2026 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.registry;

import org.checkerframework.checker.nullness.qual.NonNull;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.session.GeyserSession;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongFunction;

/**
 * Serializes custom-content rebuilds and publishes completed generations atomically.
 */
public final class CustomContentManager {
    private final AtomicReference<CustomContentGeneration> active = new AtomicReference<>();
    private final LongFunction<CustomContentGeneration> initialGenerationFactory;
    private final LongFunction<CustomContentGeneration> refreshGenerationFactory;
    private long generationId;
    private CompletableFuture<Void> refreshTail = CompletableFuture.completedFuture(null);

    public CustomContentManager() {
        this(CustomContentGenerationFactory::capture, CustomContentGenerationFactory::build);
    }

    CustomContentManager(LongFunction<CustomContentGeneration> initialGenerationFactory,
                         LongFunction<CustomContentGeneration> refreshGenerationFactory) {
        this.initialGenerationFactory = initialGenerationFactory;
        this.refreshGenerationFactory = refreshGenerationFactory;
    }

    public @NonNull CustomContentGeneration current() {
        CustomContentGeneration generation = active.get();
        if (generation == null) {
            throw new IllegalStateException("Custom content has not been initialized yet");
        }
        return generation;
    }

    /**
     * Captures the already-populated startup registries. Called once after packs have loaded.
     */
    public synchronized void initialize() {
        active.set(initialGenerationFactory.apply(++generationId));
    }

    public synchronized CompletableFuture<Void> refresh() {
        if (active.get() == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("Custom content has not been initialized yet"));
        }

        long candidateId = ++generationId;
        CompletableFuture<Void> operation = refreshTail.handle((ignored, failure) -> null)
            .thenRunAsync(() -> {
                active.set(refreshGenerationFactory.apply(candidateId));
                cleanupUnreferencedGenerations();
                // Existing sessions may disconnect shortly after publication (clients are asked to reconnect).
                CompletableFuture.delayedExecutor(30, TimeUnit.SECONDS).execute(this::cleanupUnreferencedGenerations);
            });
        refreshTail = operation;
        return operation;
    }

    /**
     * Deletes staged pack snapshots of generations that no connected session pins anymore. The active
     * generation and every generation still referenced by a pending or logged-in session are kept.
     */
    private void cleanupUnreferencedGenerations() {
        CustomContentGeneration current = active.get();
        Set<Long> tracked = CustomContentGenerationFactory.trackedGenerationIds();
        if (current == null || tracked.isEmpty()) return;
        final GeyserImpl geyser;
        try {
            geyser = GeyserImpl.getInstance();
        } catch (RuntimeException | LinkageError unavailable) {
            return;
        }
        if (geyser == null) return;

        Set<Long> inUse = new HashSet<>();
        inUse.add(current.id());
        try {
            for (GeyserSession session : geyser.getSessionManager().getAllSessions()) {
                CustomContentGeneration pinned = session.getContentGeneration();
                if (pinned != null) inUse.add(pinned.id());
            }
        } catch (RuntimeException | LinkageError unavailable) {
            return;
        }
        for (Long id : tracked) {
            if (!inUse.contains(id)) {
                CustomContentGenerationFactory.cleanup(id);
            }
        }
    }
}
