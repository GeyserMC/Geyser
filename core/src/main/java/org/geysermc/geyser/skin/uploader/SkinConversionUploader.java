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

import io.netty.util.concurrent.DefaultThreadFactory;
import java.io.IOException;
import java.net.UnknownHostException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.Constants;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.GeyserLogger;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.skin.ConvertedSkin;
import org.geysermc.geyser.util.WebUtils;

/**
 * Uploads the skins of Bedrock players to the skin conversion api, which turns them into skins that Java players can
 * see. The converted skins are sent to the server, where Floodgate applies them.
 * <p>
 * Skins that have been converted before are returned right away. Other skins are queued by the global api, which
 * gives us a ticket that {@link SkinConversionWatcher} watches until the skin has been converted.
 */
final class SkinConversionUploader implements SkinUploader {
    /**
     * How often a skin is submitted again at most, whatever the reason is
     */
    private static final int MAX_RETRIES = 4;
    private static final long BASE_RETRY_DELAY_MILLIS = TimeUnit.SECONDS.toMillis(2);
    private static final long DEFAULT_RETRY_AFTER_SECONDS = 30;
    /**
     * How long skins are dropped after the global api couldn't be reached, doubling for every subsequent failure up
     * to the maximum
     */
    private static final long NETWORK_ERROR_BASE_PAUSE_MILLIS = TimeUnit.SECONDS.toMillis(5);
    private static final long NETWORK_ERROR_MAX_PAUSE_MILLIS = TimeUnit.MINUTES.toMillis(5);

    private final GeyserLogger logger;
    /**
     * Submitting a skin blocks until the global api answers, so we use our own threads
     */
    private final ScheduledThreadPoolExecutor executor;
    private final SkinConversionWatcher watcher;

    /**
     * Guards the fields below.
     */
    private final Object lock = new Object();
    /**
     * Until when no skin is submitted, because the global api is rate limiting us.
     * Waiting for the pause doesn't use up a submission's retries, only the request that caused it does, so a player
     * still gets their skin once it's over.
     */
    private long pausedUntil;
    /**
     * Until when skins are dropped instead of submitted, because the global api couldn't be reached.
     * Some servers can't reach the global api at all, and holding on to the skins would keep their data in memory for nothing.
     */
    private long unreachableUntil;
    private int networkErrors;
    private boolean loggedUnresolvable;
    private boolean closed;

    public SkinConversionUploader(GeyserImpl geyser) {
        this.logger = geyser.getLogger();
        // System.nanoTime can have any origin, so this can't start at 0
        this.pausedUntil = now();
        this.unreachableUntil = pausedUntil;
        this.executor = new ScheduledThreadPoolExecutor(4, new DefaultThreadFactory("Geyser Skin Uploader", true));
        executor.setKeepAliveTime(30, TimeUnit.SECONDS);
        executor.allowCoreThreadTimeOut(true);
        executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        this.watcher = new SkinConversionWatcher(geyser, this::logConnectionError);
    }

    @Override
    public void uploadSkin(GeyserSession session, SkinUploadData data) {
        synchronized (lock) {
            if (closed || isUnreachable()) {
                return;
            }
        }
        Submission submission = new Submission(session, data);
        schedule(() -> send(submission), 0);
    }

    private void send(Submission submission) {
        synchronized (lock) {
            if (closed || submission.session.isClosed() || isUnreachable()) {
                return;
            }
            long pause = pausedUntil - now();
            if (pause > 0) {
                schedule(() -> send(submission), pause);
                return;
            }
        }

        WebUtils.PostResponse response;
        try {
            response = WebUtils.postJson(Constants.SKIN_CONVERT_URI, submission.data.toConvertJson());
        } catch (IOException e) {
            logConnectionError(e);
            synchronized (lock) {
                // The global api is most likely unreachable, possibly because this server can't reach it at all.
                // Instead of every skin finding that out by itself, we drop all of them for a while.
                long pauseMillis = Math.min(NETWORK_ERROR_MAX_PAUSE_MILLIS, NETWORK_ERROR_BASE_PAUSE_MILLIS << Math.min(networkErrors++, 6));
                unreachableUntil = Math.max(unreachableUntil, now() + pauseMillis);
            }
            return;
        }

        try {
            handleResponse(submission, response);
        } catch (Exception e) {
            logger.error("Got an invalid response from the skin conversion api (%s): %s".formatted(response.statusCode(), response.body()), e);
        }
    }

    private void handleResponse(Submission submission, WebUtils.PostResponse response) {
        synchronized (lock) {
            if (closed) {
                return;
            }
            networkErrors = 0;
        }

        int statusCode = response.statusCode();
        switch (statusCode) {
            case 200, 202 -> handleResult(submission, GeyserImpl.GSON.fromJson(response.body(), ConvertResult.class));
            case 429, 503 -> {
                long retryAfterMillis = TimeUnit.SECONDS.toMillis(response.retryAfterSeconds(DEFAULT_RETRY_AFTER_SECONDS));
                synchronized (lock) {
                    pausedUntil = Math.max(pausedUntil, now() + retryAfterMillis);
                }
                // the pause already decides when we can try again
                retry(submission, false);
            }
            default -> {
                if (statusCode >= 500) {
                    retry(submission, true);
                } else {
                    // The global api won't accept this skin, so there's no point in trying again
                    logger.debug("The skin conversion api rejected the skin of %s (%s): %s", submission.session.bedrockUsername(), statusCode, response.body());
                }
            }
        }
    }

    private void handleResult(Submission submission, ConvertResult result) {
        switch (result.status()) {
            case "converted" -> submission.session.sendFloodgateSkin(result.skin());
            case "failed" -> logger.debug("Failed to convert the skin of %s: %s", submission.session.bedrockUsername(), result.reason());
            case "pending" -> {
                logger.debug("Skin %s is queued for conversion at position %s (eta: %ss)", result.skinId(), result.position(), result.etaSeconds());
                // This is sent before we start watching, so the approximate skin always arrives before the final skin
                if (result.approximate() != null) {
                    submission.session.sendFloodgateSkin(result.approximate());
                }
                // Only the xuid is kept from here on, as the submitted data is quite large
                watcher.watch(result.skinId(), result.ticket(), submission.session.xuid());
            }
            case null, default -> throw new IllegalArgumentException("Unknown status: " + result.status());
        }
    }

    private void retry(Submission submission, boolean backoff) {
        synchronized (lock) {
            if (closed) {
                return;
            }
            if (++submission.retries > MAX_RETRIES) {
                logger.debug("Giving up on uploading the skin of " + submission.session.bedrockUsername());
                return;
            }
        }
        // without backoff the pause decides when we can try again
        schedule(() -> send(submission), backoff ? BASE_RETRY_DELAY_MILLIS << (submission.retries - 1) : 0);
    }

    /**
     * Logs that the global api couldn't be reached, by us or the watcher.
     */
    private void logConnectionError(Exception e) {
        if (e instanceof UnknownHostException) {
            boolean first;
            synchronized (lock) {
                first = !loggedUnresolvable;
                loggedUnresolvable = true;
            }
            if (first) {
                logger.error("Unable to resolve the skin api! This can be caused by your connection or the skin api being unreachable. " + e.getMessage());
                return;
            }
        }
        if (logger.isDebug()) {
            logger.error("[debug] Unable to reach the skin api", e);
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            if (closed) {
                return;
            }
            closed = true;
        }
        watcher.close();
        executor.shutdown();
    }

    /**
     * Has to be called while holding the lock.
     */
    private boolean isUnreachable() {
        return unreachableUntil - now() > 0;
    }

    private void schedule(Runnable task, long delayMillis) {
        try {
            executor.schedule(() -> {
                try {
                    task.run();
                } catch (Throwable throwable) {
                    logger.error("Error in the skin uploader", throwable);
                }
            }, Math.max(0, delayMillis), TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException ignored) {
            // The uploader has been closed
        }
    }

    private static long now() {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
    }

    /**
     * The answer to a submitted skin. The status is either converted (with skin), failed (with reason)
     * or pending (with ticket and optionally an approximate skin to show while waiting).
     */
    private record ConvertResult(String status, long skinId, @Nullable ConvertedSkin skin, @Nullable String reason,
                                 @Nullable String ticket, @Nullable Integer position, @Nullable Long etaSeconds,
                                 @Nullable ConvertedSkin approximate) {
    }

    /**
     * The skin of a single player, which is submitted until the global api answers
     */
    private static final class Submission {
        private final GeyserSession session;
        private final SkinUploadData data;
        private int retries;

        private Submission(GeyserSession session, SkinUploadData data) {
            this.session = session;
            this.data = data;
        }
    }
}
