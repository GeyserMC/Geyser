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

package org.geysermc.geyser.api;

import org.geysermc.api.Geyser;
import org.geysermc.api.GeyserApiBase;
import org.geysermc.api.util.ApiVersion;
import org.geysermc.geyser.api.command.CommandSource;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.event.EventBus;
import org.geysermc.geyser.api.event.EventRegistrar;
import org.geysermc.geyser.api.extension.ExtensionManager;
import org.geysermc.geyser.api.network.BedrockListener;
import org.geysermc.geyser.api.network.RemoteServer;
import org.geysermc.geyser.api.util.CustomContentScope;
import org.geysermc.geyser.api.util.MinecraftVersion;
import org.geysermc.geyser.api.util.PlatformType;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Represents the API used in Geyser.
 */
@ApiStatus.NonExtendable
public interface GeyserApi extends GeyserApiBase {
    /**
     * {@inheritDoc}
     */
    @Override
    @Nullable GeyserConnection connectionByUuid(UUID uuid);

    /**
     * {@inheritDoc}
     */
    @Override
    @Nullable GeyserConnection connectionByXuid(String xuid);

    /**
     * {@inheritDoc}
     */
    List<? extends GeyserConnection> onlineConnections();

    /**
     * Gets the {@link ExtensionManager}.
     *
     * @return the extension manager
     */
    ExtensionManager extensionManager();

    /**
     * Provides an implementation for the specified API type.
     *
     * @param apiClass the builder class
     * @param <R> the implementation type
     * @param <T> the API type
     * @throws IllegalArgumentException if there is no provider for the specified API class
     * @return the builder instance
     */
    <R extends T, T> R provider(Class<T> apiClass, @Nullable Object... args);

    /**
     * Gets the {@link EventBus} for handling
     * Geyser events.
     *
     * @return the event bus
     */
    EventBus<EventRegistrar> eventBus();

    /**
     * Gets the default {@link RemoteServer} configured
     * within the config file that is used by default.
     *
     * @return the default remote server used within Geyser
     */
    RemoteServer defaultRemoteServer();

    /**
     * Gets the {@link BedrockListener} used for listening
     * for Minecraft: Bedrock Edition client connections.
     *
     * @return the listener used for Bedrock client connectins
     */
    BedrockListener bedrockListener();

    /**
     * Gets the {@link Path} to the Geyser config directory.
     *
     * @return the path to the Geyser config directory
     */
    Path configDirectory();

    /**
     * Gets the {@link Path} to the Geyser packs directory.
     *
     * @return the path to the Geyser packs directory
     */
    Path packDirectory();

    /**
     * Rebuilds the supported custom Bedrock content and resource-pack catalogs without restarting Geyser.
     * Calls are serialized and candidate construction runs asynchronously. The normal startup event sequence
     * remains unchanged; this method re-invokes the custom-content and resource-pack registration callbacks
     * against an unpublished staging generation. Callbacks must be safe to run more than once, register through
     * the event APIs, and must not mutate active Geyser registries directly.
     *
     * <p>On successful completion, the complete pack and catalog generation is atomically published for
     * new and reconnecting Bedrock sessions. Existing sessions that connected with a Bedrock protocol
     * whose client-visible mappings (item/block mappings, tags), entity identifiers/properties and
     * resource pack versions are unchanged switch to the published generation in place on their event
     * loop; their pinned mappings and generation are updated together, so they need neither a reconnect
     * nor a chat notice. If only the resource packs changed (same mappings, tags, entity identifiers and
     * properties for the session's protocol), connected sessions are also switched in place and the new
     * resource packs are offered to their client mid-session, which downloads and applies them without a
     * reconnect. Sessions whose mappings or entity data changed retain the generation they captured at
     * login; callers that need them to receive the new content, or that want to be explicit, can check
     * {@link #customContentStale(GeyserConnection)} and disconnect them so they reconnect. Completion does
     * not indicate that a client has accepted or downloaded any resource pack.</p>
     *
     * <p>Refresh currently supports vanilla-based custom items, vanilla-state custom blocks and their item
     * forms, custom skulls, custom entity definitions/properties, and resource packs (including their sounds,
     * textures, models and fonts). Refreshes requiring non-vanilla Java item or block registry IDs fail
     * without replacing the active generation.</p>
     *
     * @return a future completed after publication, or exceptionally if candidate construction or validation fails
     */
    CompletableFuture<Void> refreshCustomContent();

    /**
     * Like {@link #refreshCustomContent()}, but only rebuilds the requested {@link CustomContentScope scopes}
     * and reuses the rest of the active generation. Dependency scopes are added automatically; an empty set
     * or a set containing {@link CustomContentScope#ALL} rebuilds everything.
     *
     * <p>Use this when only part of the custom content changed: for example an entity-only change does not
     * rebuild item mappings or resource pack snapshots, and a resource-pack-only change only re-snapshots the
     * packs.</p>
     *
     * @param scopes the changed scopes
     * @return a future completed after publication, or exceptionally if candidate construction or validation fails
     */
    default CompletableFuture<Void> refreshCustomContent(Set<CustomContentScope> scopes) {
        return refreshCustomContent();
    }

    /**
     * Whether the given connection cannot see the currently published custom content and should reconnect.
     * A session whose pinned generation is not the active one and whose client-visible content differs
     * (item/block mappings for its Bedrock protocol, or entity definitions or properties) cannot be
     * updated in place, because Bedrock clients learn those at login. Sessions whose content is
     * compatible with the published generation are switched to it automatically and are not stale, even
     * when the refresh rebuilt catalogs for other protocols; a session that only needs a newer resource
     * pack is re-offered the pack mid-session and is not stale either while it is connected and playing.
     *
     * @param connection the connection to check
     * @return true when the connection should reconnect to receive the published content
     */
    default boolean customContentStale(GeyserConnection connection) {
        return false;
    }

    /**
     * Gets {@link PlatformType} the extension is running on
     *
     * @return type of platform
     */
    PlatformType platformType();

    /**
     * Gets the version of Java Minecraft that is supported.
     *
     * @return the supported version of Java Minecraft
     */
    MinecraftVersion supportedJavaVersion();

    /**
     * Gets a list of Bedrock Minecraft versions that are supported.
     *
     * @return the list of supported Bedrock Minecraft versions
     */
    List<MinecraftVersion> supportedBedrockVersions();

    /**
     * Gets the {@link CommandSource} for the console.
     *
     * @return the console command source
     */
    CommandSource consoleCommandSource();

    /**
     * Gets the current {@link GeyserApiBase} instance.
     *
     * @return the current geyser api instance
     */
    static GeyserApi api() {
        return Geyser.api(GeyserApi.class);
    }

    /**
     * Returns the {@link ApiVersion} representing the current Geyser api version.
     * See the <a href="https://github.com/geysermc/api/blob/master/geyser-versioning.md">Geyser version outline</a>)
     *
     * @return the current geyser api version
     */
     default ApiVersion geyserApiVersion() {
        return BuildData.API_VERSION;
     }
}
