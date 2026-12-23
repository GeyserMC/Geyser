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
import org.geysermc.geyser.api.util.CustomContentScope;
import org.geysermc.geyser.session.GeyserSession;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongFunction;

/**
 * Serializes custom-content rebuilds and publishes completed generations atomically.
 */
public final class CustomContentManager {
    /** Builds a candidate generation from the requested scopes and the currently published one. */
    @FunctionalInterface
    interface RefreshBuilder {
        CustomContentGeneration build(long id, Set<CustomContentScope> scopes, CustomContentGeneration previous);
    }

    private final AtomicReference<CustomContentGeneration> active = new AtomicReference<>();
    private final LongFunction<CustomContentGeneration> initialGenerationFactory;
    private final RefreshBuilder refreshGenerationFactory;
    private long generationId;
    private CompletableFuture<Void> refreshTail = CompletableFuture.completedFuture(null);
    private volatile long lastMigratedGeneration = -1;

    public CustomContentManager() {
        this((LongFunction<CustomContentGeneration>) CustomContentGenerationFactory::capture,
            (RefreshBuilder) CustomContentGenerationFactory::build);
    }

    CustomContentManager(LongFunction<CustomContentGeneration> initialGenerationFactory,
                         LongFunction<CustomContentGeneration> refreshGenerationFactory) {
        this(initialGenerationFactory,
            (id, scopes, previous) -> refreshGenerationFactory.apply(id));
    }

    CustomContentManager(LongFunction<CustomContentGeneration> initialGenerationFactory,
                         RefreshBuilder refreshGenerationFactory) {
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

    public CompletableFuture<Void> refresh() {
        return refresh(Set.of(CustomContentScope.ALL));
    }

    /**
     * Rebuilds only {@code requested} scopes (with their dependencies) and reuses the rest of the active
     * generation. Calls are serialized; the rebuild runs asynchronously off the caller's thread.
     */
    public synchronized CompletableFuture<Void> refresh(Set<CustomContentScope> requested) {
        if (active.get() == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("Custom content has not been initialized yet"));
        }
        final Set<CustomContentScope> scopes = CustomContentGenerationFactory.normalize(requested);
        long candidateId = ++generationId;
        CompletableFuture<Void> operation = refreshTail.handle((ignored, failure) -> null)
            .thenRunAsync(() -> {
                CustomContentGeneration previous = active.get();
                CustomContentGeneration next = refreshGenerationFactory.build(candidateId, scopes, previous);
                active.set(next);
                migrateCompatibleSessions(next);
                cleanupUnreferencedGenerations();
                // Existing sessions may disconnect shortly after publication (clients are asked to reconnect).
                CompletableFuture.delayedExecutor(30, TimeUnit.SECONDS).execute(this::cleanupUnreferencedGenerations);
            });
        refreshTail = operation;
        return operation;
    }

    /**
     * Switches connected sessions that are still pinned to an older generation to the published one when
     * the client-visible content for their protocol and their resource packs are unchanged. Only the
     * mappings of the session's own Bedrock protocol are compared, and the session's pinned mappings are
     * updated on its event loop together with its generation, so translators never read a mix of both.
     * Sessions that need a reconnect keep their pinned generation until they leave.
     *
     * @return the number of sessions migrated (or scheduled to migrate on their event loop)
     */
    int migrateCompatibleSessions(CustomContentGeneration published) {
        final GeyserImpl geyser;
        try {
            geyser = GeyserImpl.getInstance();
        } catch (RuntimeException | LinkageError unavailable) {
            return 0;
        }
        if (geyser == null) return 0;
        List<GeyserSession> sessions;
        try {
            sessions = geyser.getSessionManager().getAllSessions();
        } catch (RuntimeException | LinkageError unavailable) {
            return 0;
        }
        return migrateSessions(sessions, published);
    }

    int migrateSessions(List<GeyserSession> sessions, CustomContentGeneration published) {
        int migrated = 0;
        for (GeyserSession session : sessions) {
            if (session.isClosed()) continue;
            CustomContentGeneration pinned;
            try {
                pinned = session.getContentGeneration();
            } catch (RuntimeException | LinkageError unavailable) {
                continue;
            }
            if (pinned == null || pinned == published || pinned.id() == published.id()) continue;
            int protocol = protocolOf(session);
            boolean contentCompatible = protocol < 0
                    ? published.compatibleForMigration(pinned)
                    : published.contentCompatibleForSession(pinned, protocol);
            if (!contentCompatible) continue;
            boolean packsChanged = !published.resourcePacksMatch(pinned);
            if (packsChanged && !canUpdateResourcePacks(session)) continue;
            Runnable apply = () -> migrateSession(session, published, protocol);
            try {
                session.executeInEventLoop(apply);
                migrated++;
            } catch (RuntimeException | LinkageError unavailable) {
                // The session event loop is gone; apply directly if the session is still open.
                try {
                    apply.run();
                    migrated++;
                } catch (RuntimeException | LinkageError ignored) {
                    // Leave the session on its pinned generation; it is treated as stale.
                }
            }
        }
        lastMigratedGeneration = published.id();
        return migrated;
    }

    void migrateSession(GeyserSession session, CustomContentGeneration published, int protocol) {
        if (session.isClosed()) return;
        CustomContentGeneration pinned = session.getContentGeneration();
        if (pinned == published || (pinned != null && pinned.id() == published.id())) return;
        boolean compatible = protocol < 0
                ? published.compatibleForMigration(pinned)
                : published.contentCompatibleForSession(pinned, protocol);
        if (!compatible) return;
        boolean packsChanged = !published.resourcePacksMatch(pinned);
        if (packsChanged && !canUpdateResourcePacks(session)) return;
        if (protocol >= 0) {
            // The session's translators read these fields; switch them under the same generation.
            session.setBlockMappings(published.blockMappings(protocol));
            session.setItemMappings(published.itemMappings(protocol));
        }
        session.setContentGeneration(published);
        if (packsChanged) {
            // The mappings stayed compatible, so only the resource pack changed: send the new pack to the
            // connected client; it downloads and applies it in its resource pack phase without a reconnect.
            try {
                upstreamHandler(session).updateResourcePacks();
            } catch (RuntimeException | LinkageError unavailable) {
                // The session keeps its old pack visually; its custom content was already switched.
            }
        }
    }

    /** Whether a connected session can receive a new resource pack while it is playing. */
    private static boolean canUpdateResourcePacks(GeyserSession session) {
        try {
            return !session.isClosed() && session.isSpawned() && upstreamHandler(session) != null;
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static org.geysermc.geyser.network.bedrock.UpstreamPacketHandler upstreamHandler(GeyserSession session) {
        var upstream = session.getUpstream();
        if (upstream == null || !upstream.isInitialized()) return null;
        var connection = upstream.getSession();
        if (connection == null) return null;
        return connection.getPacketHandler() instanceof org.geysermc.geyser.network.bedrock.UpstreamPacketHandler handler
                ? handler : null;
    }

    /** The Bedrock protocol of a session, or -1 when its connection is not available yet. */
    private static int protocolOf(GeyserSession session) {
        try {
            var upstream = session.getUpstream();
            if (upstream == null) return -1;
            int protocol = upstream.getProtocolVersion();
            return protocol > 0 ? protocol : -1;
        } catch (RuntimeException | LinkageError unavailable) {
            return -1;
        }
    }

    /**
     * Whether the connection's pinned generation can no longer receive the published custom content
     * without reconnecting. A session that connected with a protocol whose mappings and packs are
     * unchanged is not stale, even if a refresh rebuilt catalogs for other protocols or other content.
     */
    public boolean isStale(GeyserSession session) {
        if (session == null) return false;
        CustomContentGeneration published = active.get();
        CustomContentGeneration pinned;
        try {
            pinned = session.getContentGeneration();
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
        if (published == null || pinned == null) return false;
        if (pinned == published || pinned.id() == published.id()) return false;
        int protocol = protocolOf(session);
        boolean contentCompatible = protocol < 0
                ? published.compatibleForMigration(pinned)
                : published.contentCompatibleForSession(pinned, protocol);
        if (!contentCompatible) return true;
        return !published.resourcePacksMatch(pinned) && !canUpdateResourcePacks(session);
    }

    /**
     * Deletes staged pack snapshots of generations that no connected session pins anymore. The active
     * generation, the snapshot directories its packs live in, and every generation still referenced by a
     * pending or logged-in session are kept.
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
        inUse.addAll(current.packGenerationIds());
        try {
            for (GeyserSession session : geyser.getSessionManager().getAllSessions()) {
                CustomContentGeneration pinned = session.getContentGeneration();
                if (pinned != null) {
                    inUse.add(pinned.id());
                    inUse.addAll(pinned.packGenerationIds());
                }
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
