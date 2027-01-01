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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javax.net.ssl.SSLException;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.Constants;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.GeyserLogger;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.skin.ConvertedSkin;
import org.geysermc.geyser.util.WebUtils;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.exceptions.WebsocketNotConnectedException;
import org.java_websocket.framing.CloseFrame;
import org.java_websocket.handshake.ServerHandshake;

/**
 * Watches the skins that are queued for conversion by the global api, and sends them to the players once they're
 * converted.
 * <p>
 * The websocket connection is only open while there are pending skins. The global api closes it when nothing has
 * been watched for a while, and after any other disconnect we reconnect and watch every pending skin again.
 */
final class SkinConversionWatcher {
    /**
     * Keeps watch messages well below the maximum message size of the global api
     */
    private static final int MAX_ENTRIES_PER_MESSAGE = 200;

    private final GeyserImpl geyser;
    private final GeyserLogger logger;
    private final Consumer<Exception> connectionErrorLogger;
    private final Map<String, String> headers = Map.of("User-Agent", WebUtils.getUserAgent());

    /**
     * Skins that are queued by the global api, by their skin id
     */
    private final Map<Long, PendingSkin> pendingSkins = new HashMap<>();
    /**
     * The tickets that have to be sent in the next watch message
     */
    private final List<String> ticketsToWatch = new ArrayList<>();
    private boolean flushScheduled;

    private @Nullable Client client;
    private boolean reconnectScheduled;
    private int reconnectAttempts;
    private boolean closed;

    /**
     * @param connectionErrorLogger logs that the global api couldn't be reached
     */
    SkinConversionWatcher(GeyserImpl geyser, Consumer<Exception> connectionErrorLogger) {
        this.geyser = geyser;
        this.logger = geyser.getLogger();
        this.connectionErrorLogger = connectionErrorLogger;
    }

    /**
     * Watches the skin until it has been converted, after which it's sent to the player.
     */
    synchronized void watch(long skinId, String ticket, GeyserSession session) {
        if (closed) {
            return;
        }

        PendingSkin existing = pendingSkins.get(skinId);
        if (existing != null) {
            // Another player has the same skin (or the same player rejoined), which we're already watching
            existing.waiting().add(session);
            return;
        }

        PendingSkin pending = new PendingSkin(ticket, Collections.newSetFromMap(new WeakHashMap<>()));
        pending.waiting().add(session);
        pendingSkins.put(skinId, pending);
        ticketsToWatch.add(ticket);
        scheduleFlush();
        // Does nothing when the connection is open or being opened
        connect();
    }

    /**
     * Connects, unless a connection is already open or being opened.
     * Has to be called while holding the lock.
     */
    private void connect() {
        // When a reconnect is scheduled we'll connect once it runs
        if (closed || client != null || reconnectScheduled) {
            return;
        }
        Client newClient = new Client();
        client = newClient;
        newClient.connect();
        // The connect timeout doesn't cover the websocket handshake, so without this a server that accepts the
        // connection but never answers would block the watcher forever
        schedule(() -> checkHandshake(newClient), 15_000);
    }

    private void checkHandshake(Client connecting) {
        synchronized (this) {
            if (client != connecting || connecting.isOpen()) {
                return;
            }
            logger.debug("The connection to the skin conversion api didn't open in time");
            // Abandon it right away, its close isn't handled anymore
            client = null;
            removeLeftPlayers();
            scheduleReconnect();
        }
        connecting.closeConnection(CloseFrame.NEVER_CONNECTED, "Handshake timed out");
    }

    /**
     * Has to be called while holding the lock.
     */
    private void scheduleFlush() {
        if (!flushScheduled) {
            flushScheduled = true;
            // Tickets are collected for a bit and then sent together, to prevent flooding the API
            schedule(this::flush, 1500);
        }
    }

    private synchronized void flush() {
        flushScheduled = false;
        if (closed) {
            return;
        }
        boolean sent = sendWatches(ticketsToWatch);
        ticketsToWatch.clear();
        // Every pending skin is watched once the connection is open
        if (!sent && !pendingSkins.isEmpty()) {
            connect();
        }
    }

    /**
     * Has to be called while holding the lock.
     *
     * @return false if the connection isn't open
     */
    private boolean sendWatches(List<String> tickets) {
        for (int i = 0; i < tickets.size(); i += MAX_ENTRIES_PER_MESSAGE) {
            List<String> chunk = tickets.subList(i, Math.min(tickets.size(), i + MAX_ENTRIES_PER_MESSAGE));
            if (!send(watchMessage(chunk))) {
                return false;
            }
        }
        return true;
    }

    private static String watchMessage(List<String> tickets) {
        JsonObject node = new JsonObject();
        node.addProperty("type", "watch");
        JsonArray ticketsNode = new JsonArray();
        tickets.forEach(ticketsNode::add);
        node.add("tickets", ticketsNode);
        return node.toString();
    }

    /**
     * Has to be called while holding the lock.
     *
     * @return false if the connection isn't open, in which case the message isn't sent
     */
    private boolean send(String message) {
        if (client == null || !client.isOpen()) {
            return false;
        }
        try {
            client.send(message);
            return true;
        } catch (WebsocketNotConnectedException e) {
            return false;
        }
    }

    private void onOpen(Client openedClient) {
        synchronized (this) {
            // A new connection doesn't watch anything yet, so we watch every pending skin
            ticketsToWatch.clear();
            removeLeftPlayers();
            if (!pendingSkins.isEmpty()) {
                sendWatches(pendingSkins.values().stream().map(PendingSkin::ticket).toList());
                return;
            }
        }
        // Every player we connected for has left. The global api expects a watch right after connecting,
        // so we close the connection instead of having it close the connection on us.
        openedClient.close();
    }

    private synchronized void onMessage(String message) {
        // Only an answer means that the global api accepted what we watch. When it closes the connection before
        // that, reconnecting right away would most likely end the same way.
        reconnectAttempts = 0;

        try {
            WatchMessage watch = GeyserImpl.GSON.fromJson(message, WatchMessage.class);
            switch (watch.type()) {
                // The current status of the skins we just started watching, and the result of skins that finished later
                case "state", "result" -> watch.skins().forEach(this::onStatus);
                case null, default -> logger.debug("Got an unknown message type from the skin conversion api: " + watch.type());
            }
        } catch (Exception e) {
            logger.error("Error while handling a message from the skin conversion api: " + message, e);
        }
    }

    private void onStatus(SkinStatus skin) {
        switch (skin.status()) {
            case "converted" -> onConverted(skin.skinId(), skin.skin());
            case "failed" -> onFailed(skin.skinId(), skin.reason());
            case "resubmit" -> onResubmit(skin.skinId());
            case "rejected" -> onRejected(skin.skinId());
            case "pending" -> {} // We're watching it, so we'll get its result later
            case null, default -> logger.debug("Got an unknown status for skin %s: %s", skin.skinId(), skin.status());
        }
    }

    private void onConverted(long skinId, ConvertedSkin skin) {
        PendingSkin pending = pendingSkins.remove(skinId);
        if (pending != null) {
            logger.debug("Skin %s has been converted", skinId);
            pending.waiting().forEach(session -> session.sendFloodgateSkin(skin));
        }
    }

    /**
     * The global api remembers failed conversions for a while, so trying again right away gives the same result.
     */
    private void onFailed(long skinId, @Nullable String reason) {
        giveUp(skinId, "the conversion failed: " + reason);
    }

    /**
     * The global api no longer knows the conversion, e.g. because its ticket expired.
     * This rarely happens, so we don't keep what we submitted (which is quite large) to be able to submit it again.
     */
    private void onResubmit(long skinId) {
        giveUp(skinId, "it has to be submitted again");
    }

    /**
     * The global api won't let us watch this skin, because we're already watching too many skins.
     * It's still being converted, so we keep it and watch it again later.
     */
    private void onRejected(long skinId) {
        if (pendingSkins.containsKey(skinId)) {
            logger.debug("Skin %s can't be watched right now, as too many skins are being watched", skinId);
            schedule(() -> rewatch(skinId), 30_000);
        }
    }

    private synchronized void rewatch(long skinId) {
        if (closed) {
            return;
        }
        removeLeftPlayers();
        PendingSkin pending = pendingSkins.get(skinId);
        if (pending != null) {
            ticketsToWatch.add(pending.ticket());
            scheduleFlush();
        }
    }

    /**
     * Stops watching the skin without sending it. The players get their skin the next time they join.
     */
    private void giveUp(long skinId, String reason) {
        PendingSkin pending = pendingSkins.remove(skinId);
        if (pending != null) {
            logger.debug("Unable to get the converted skin %s: %s", skinId, reason);
        }
    }

    private synchronized void onClientClosed(Client closedClient) {
        if (client != closedClient) {
            return;
        }
        client = null;

        removeLeftPlayers();
        scheduleReconnect();
    }

    /**
     * Has to be called while holding the lock.
     */
    private void scheduleReconnect() {
        if (closed || pendingSkins.isEmpty() || reconnectScheduled) {
            return;
        }
        reconnectScheduled = true;
        long baseDelay = Math.min(60_000, 1000L << Math.min(reconnectAttempts++, 6));
        long delay = baseDelay + ThreadLocalRandom.current().nextLong(baseDelay / 2 + 1);
        schedule(this::reconnect, delay);
    }

    private synchronized void reconnect() {
        reconnectScheduled = false;
        removeLeftPlayers();
        if (!pendingSkins.isEmpty()) {
            connect();
        }
    }

    /**
     * We don't unwatch the skins of players that left, as the global api converts them anyway. They're removed here
     * instead, so that we e.g. don't keep reconnecting for them.
     * Has to be called while holding the lock.
     */
    private void removeLeftPlayers() {
        if (pendingSkins.isEmpty()) {
            return;
        }
        pendingSkins.values().removeIf(pending -> {
            pending.waiting().removeIf(GeyserSession::isClosed);
            return pending.waiting().isEmpty();
        });
    }

    void close() {
        Client client;
        synchronized (this) {
            closed = true;
            pendingSkins.clear();
            client = this.client;
            this.client = null;
        }
        if (client != null) {
            client.close();
        }
    }

    private void schedule(Runnable task, long delayMillis) {
        try {
            geyser.getScheduledThread().schedule(() -> {
                try {
                    task.run();
                } catch (Throwable throwable) {
                    logger.error("Error in the skin conversion watcher", throwable);
                }
            }, delayMillis, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException ignored) {
            // Geyser is shutting down, which closes us as well
        }
    }

    private final class Client extends WebSocketClient {
        private Client() {
            super(Constants.SKIN_CONVERT_WATCH_URI, new Draft_6455(), SkinConversionWatcher.this.headers, 10_000);
            setConnectionLostTimeout(30);
        }

        @Override
        public void onOpen(ServerHandshake handshake) {
            logger.debug("Connected to the skin conversion api");
            SkinConversionWatcher.this.onOpen(this);
        }

        @Override
        public void onMessage(String message) {
            SkinConversionWatcher.this.onMessage(message);
        }

        @Override
        public void onClose(int code, String reason, boolean remote) {
            logger.debug("Disconnected from the skin conversion api (%s): %s", code, reason);
            onClientClosed(this);
        }

        @Override
        public void onError(Exception ex) {
            if (ex instanceof UnknownHostException || ex instanceof ConnectException || ex instanceof SSLException) {
                connectionErrorLogger.accept(ex);
                return;
            }
            logger.error("Got an error from the skin conversion api", ex);
        }
    }

    /**
     * @param ticket the ticket that we watch the skin with
     * @param waiting the sessions that are waiting for this skin
     */
    private record PendingSkin(String ticket, Set<GeyserSession> waiting) {
    }

    private record WatchMessage(String type, List<SkinStatus> skins) {
    }

    private record SkinStatus(long skinId, String status, @Nullable ConvertedSkin skin, @Nullable String reason) {
    }
}
