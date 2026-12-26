/*
 * Copyright (c) 2024-2026 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.scoreboard.network.util;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import io.netty.channel.EventLoop;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.geysermc.api.Geyser;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.configuration.GeyserConfig;
import org.geysermc.geyser.entity.type.player.SessionPlayerEntity;
import org.geysermc.geyser.event.GeyserEventBus;
import org.geysermc.geyser.impl.camera.GeyserCameraData;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.EntityCache;
import org.geysermc.geyser.session.cache.WorldCache;
import org.geysermc.geyser.session.cache.waypoint.WaypointCache;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.mockito.Mockito;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

public class GeyserMockContext {
    private final List<Object> mocksAndSpies = new ArrayList<>();
    private final List<Object> storedObjects = new ArrayList<>();
    private final List<BedrockPacket> packets = Collections.synchronizedList(new ArrayList<>());

    public static void mockContext(Consumer<GeyserMockContext> geyserContext) {
        var context = new GeyserMockContext();

        var geyserImpl = context.mock(GeyserImpl.class);
        var config = context.mock(GeyserConfig.class);
        when(geyserImpl.config()).thenReturn(config);
        var advancedConfig = context.mock(GeyserConfig.AdvancedConfig.class);
        when(config.advanced()).thenReturn(advancedConfig);
        when(advancedConfig.scoreboardPacketThreshold()).thenReturn(1_000);

        var logger = context.storeObject(new EmptyGeyserLogger());
        when(geyserImpl.getLogger()).thenReturn(logger);
        // Copied from standalone bootstrap
        when(geyserImpl.configDirectory()).thenReturn(Paths.get(System.getProperty("user.dir")));

        var eventBus = new GeyserEventBus();
        when(geyserImpl.eventBus()).thenReturn(eventBus);

        // GeyserEntityDataTypes static fields call Identifier.of(), and the custom biome API creates its
        // objects the same way; both go through GeyserApi.api().provider() with varying argument counts
        doAnswer(InvocationOnMock::callRealMethod).when(geyserImpl).provider(any(Class.class), any(Object[].class));

        try (var geyserImplMock = mockStatic(GeyserImpl.class);
             var geyserMock = mockStatic(Geyser.class)) {
            geyserImplMock.when(GeyserImpl::getInstance).thenReturn(geyserImpl);
            // GeyserApi.api() calls Geyser.api(GeyserApi.class); stub it to return our mock
            geyserMock.when(() -> Geyser.api(GeyserApi.class)).thenReturn(geyserImpl);

            geyserContext.accept(context);
        }
    }

    public static void mockContext(Runnable runnable) {
        mockContext(context -> runnable.run());
    }

    /**
     * Like {@link #mockContext(Consumer)}, but with a mocked session that has real entity and world caches.
     * Packets sent to the Bedrock client are recorded, see {@link #nextPacket()}.
     */
    public static void mockSession(Consumer<GeyserMockContext> geyserContext) {
        mockContext(context -> {
            createSessionSpy(context);
            geyserContext.accept(context);
        });
    }

    private static void createSessionSpy(GeyserMockContext context) {
        // GeyserSession has so many dependencies, it's easier to just mock it
        var session = context.mock(GeyserSession.class);

        when(session.getGeyser()).thenReturn(context.mockOrSpy(GeyserImpl.class));

        when(session.locale()).thenReturn("en_US");

        // Tests act as if they are running on the session's event loop thread, so
        // EntityCache's off-thread read guard should take the no-lock fast path.
        var eventLoop = context.mock(EventLoop.class);
        when(eventLoop.inEventLoop()).thenReturn(true);
        when(session.getTickEventLoop()).thenReturn(eventLoop);

        doAnswer((Answer<Void>) invocation -> {
            context.addPacket(invocation.getArgument(0, BedrockPacket.class));
            return null;
        }).when(session).sendUpstreamPacket(any());

        // SessionPlayerEntity loads stuff in like blocks, which is not what we want
        var playerEntity = context.mock(SessionPlayerEntity.class);
        when(playerEntity.geyserId()).thenReturn(1L);
        when(playerEntity.getUsername()).thenReturn("Tim203");
        when(session.getPlayerEntity()).thenReturn(playerEntity);

        var entityCache = context.spy(new EntityCache(session));
        when(session.getEntityCache()).thenReturn(entityCache);

        var worldCache = context.spy(new WorldCache(session));
        when(session.getWorldCache()).thenReturn(worldCache);

        var waypointCache = context.mock(WaypointCache.class);
        when(session.getWaypointCache()).thenReturn(waypointCache);

        var cameraData = context.mock(GeyserCameraData.class);
        when(session.getCameraData()).thenReturn(cameraData);

        // disable global scoreboard updater
        when(worldCache.increaseAndGetScoreboardPacketsPerSecond()).thenReturn(0);
    }

    public <T> T mock(Class<T> type) {
        return addMockOrSpy(Mockito.mock(type));
    }

    public <T> T spy(T object) {
        return addMockOrSpy(Mockito.spy(object));
    }

    private <T> T addMockOrSpy(T mockOrSpy) {
        mocksAndSpies.add(mockOrSpy);
        return mockOrSpy;
    }

    public <T> T storeObject(T object) {
        storedObjects.add(object);
        return object;
    }

    /**
     * Retries the mock or spy that is an instance of the specified type.
     * This is only really intended for classes where you only need a single instance of.
     */
    public <T> T mockOrSpy(Class<T> type) {
        for (Object mock : mocksAndSpies) {
            if (type.isInstance(mock)) {
                return type.cast(mock);
            }
        }
        return null;
    }

    public <T> T storedObject(Class<T> type) {
        for (Object storedObject : storedObjects) {
            if (type.isInstance(storedObject)) {
                return type.cast(storedObject);
            }
        }
        return null;
    }

    public GeyserSession session() {
        return mockOrSpy(GeyserSession.class);
    }

    void addPacket(BedrockPacket packet) {
        packets.add(packet);
    }

    public int packetCount() {
        return packets.size();
    }

    public BedrockPacket nextPacket() {
        if (packets.isEmpty()) {
            return null;
        }
        return packets.removeFirst();
    }

    public List<BedrockPacket> packets() {
        return Collections.unmodifiableList(packets);
    }

    public <T> void translate(PacketTranslator<T> translator, T packet) {
        translator.translate(session(), packet);
    }
}
