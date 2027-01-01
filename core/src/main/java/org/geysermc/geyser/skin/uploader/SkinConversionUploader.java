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
    /**
     * When the last network error was counted. Requests that started before then failed during the same outage,
     * so they don't make the pause any longer.
     */
    private long lastNetworkErrorAt;
    private int networkErrors;
    private boolean loggedUnresolvable;
    private boolean closed;

    public SkinConversionUploader(GeyserImpl geyser) {
        this.logger = geyser.getLogger();
        // System.nanoTime can have any origin, so this can't start at 0
        this.pausedUntil = now();
        this.unreachableUntil = pausedUntil;
        this.lastNetworkErrorAt = pausedUntil - 1;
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
        long startedAt;
        synchronized (lock) {
            if (closed || submission.session.isClosed() || isUnreachable()) {
                return;
            }
            long pause = pausedUntil - now();
            if (pause > 0) {
                schedule(() -> send(submission), pause);
                return;
            }
            startedAt = now();
        }

        WebUtils.PostResponse response;
        try {
            response = WebUtils.postJson(Constants.SKIN_CONVERT_URI, submission.data.toConvertJson());
        } catch (WebUtils.ConnectFailedException e) {
            logConnectionError(e.getCause() instanceof Exception cause ? cause : e);
            onUnreachable(startedAt);
            return;
        } catch (IOException e) {
            // We did reach the global api, e.g. the connection was reset or the response took too long.
            // That's most likely temporary, so we try again.
            logConnectionError(e);
            retry(submission, submission.backoffMillis());
            return;
        }

        try {
            handleResponse(submission, response);
        } catch (Exception e) {
            logger.error("Got an invalid response from the skin conversion api (%s): %s".formatted(response.statusCode(), response.body()), e);
        }
    }

    /**
     * The global api couldn't be reached, possibly because this server can't reach it at all.
     * Instead of every skin finding that out by itself, we drop all of them for a while.
     */
    private void onUnreachable(long requestStartedAt) {
        synchronized (lock) {
            if (requestStartedAt - lastNetworkErrorAt <= 0) {
                // Failed during the outage that we already know of, e.g. one of the other requests that were in flight
                return;
            }
            // Starts at 5 seconds and doubles for every subsequent failure, up to 5 minutes
            long pauseMillis = Math.min(TimeUnit.MINUTES.toMillis(5), TimeUnit.SECONDS.toMillis(5) << Math.min(networkErrors++, 6));
            unreachableUntil = Math.max(unreachableUntil, now() + pauseMillis);
            lastNetworkErrorAt = now();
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
                // Capped at 10 minutes, so that a faulty value can't stop us from submitting skins
                long retryAfterSeconds = Math.min(TimeUnit.MINUTES.toSeconds(10), response.retryAfterSeconds(30));
                long retryAfterMillis = TimeUnit.SECONDS.toMillis(retryAfterSeconds);
                synchronized (lock) {
                    pausedUntil = Math.max(pausedUntil, now() + retryAfterMillis);
                }
                // the pause already decides when we can try again
                retry(submission, 0);
            }
            default -> {
                if (statusCode >= 500) {
                    retry(submission, submission.backoffMillis());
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
            case "failed" -> {
                logger.debug("Failed to convert the skin of %s: %s", submission.session.bedrockUsername(), result.reason());
                // The submitted data is quite large, so we only hold on to it when we can try again soon
                if (result.retryAfterSeconds() != null && result.retryAfterSeconds() <= TimeUnit.MINUTES.toSeconds(10)) {
                    retry(submission, Math.max(submission.backoffMillis(), TimeUnit.SECONDS.toMillis(result.retryAfterSeconds())));
                }
            }
            case "pending" -> {
                logger.debug("Skin %s is queued for conversion", result.skinId());
                // This is sent before we start watching, so the approximate skin always arrives before the final skin
                if (result.approximate() != null) {
                    submission.session.sendFloodgateSkin(result.approximate());
                }
                // Only the session is kept from here on, as the submitted data is quite large
                watcher.watch(result.skinId(), result.ticket(), submission.session);
            }
            case null, default -> throw new IllegalArgumentException("Unknown status: " + result.status());
        }
    }

    private void retry(Submission submission, long delayMillis) {
        synchronized (lock) {
            if (closed) {
                return;
            }
            // Submit a skin again 4 times at most, whatever the reason is
            if (++submission.retries > 4) {
                logger.debug("Giving up on uploading the skin of " + submission.session.bedrockUsername());
                return;
            }
        }
        schedule(() -> send(submission), delayMillis);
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
     * The answer to a submitted skin. The status is either converted (with skin), failed (with reason, and
     * retryAfterSeconds if submitting the same skin again can succeed) or pending (with ticket and optionally an
     * approximate skin to show while waiting).
     */
    private record ConvertResult(String status, long skinId, @Nullable ConvertedSkin skin, @Nullable String reason,
                                 @Nullable Long retryAfterSeconds, @Nullable String ticket,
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

        /**
         * Starts at 2 seconds and doubles for every retry
         */
        private long backoffMillis() {
            return TimeUnit.SECONDS.toMillis(2) << retries;
        }
    }
}
