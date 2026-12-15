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

import io.netty.buffer.Unpooled;
import net.kyori.adventure.key.Key;
import io.netty.channel.DefaultEventLoop;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import org.cloudburstmc.protocol.bedrock.BedrockPeer;
import org.cloudburstmc.protocol.bedrock.BedrockServerSession;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.gametest.registries.GameTestJavaRegistryProvider;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.geysermc.geyser.registry.BlockRegistries;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.registry.java.JavaRegistries;
import org.geysermc.geyser.session.auth.AuthData;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.registry.JavaRegistryTagCache;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftTypes;

import java.util.Objects;

/**
 * A Geyser session without a Bedrock client: every packet to the client is dropped. It knows the server's
 * registries and tags, like a session that finished the configuration phase.
 */
public final class GameTestSession {

    private GameTestSession() {}

    public static GeyserSession create(MinecraftServer server) {
        BedrockCodec codec = Objects.requireNonNull(GameProtocol.getBedrockCodec(GameProtocol.DEFAULT_BEDROCK_PROTOCOL));
        BedrockCodecHelper helper = codec.createHelper();
        BedrockPeer peer = new BedrockPeer(new EmbeddedChannel(), null) {
            @Override
            public boolean isConnected() {
                return false;
            }

            @Override
            public boolean isConnecting() {
                return false;
            }

            @Override
            public BedrockCodec getCodec() {
                return codec;
            }

            @Override
            public BedrockCodecHelper getCodecHelper() {
                return helper;
            }
        };
        GeyserSession session = new GeyserSession(GeyserImpl.getInstance(), new BedrockServerSession(peer, 0), new DefaultEventLoop());
        GameTestJavaRegistryProvider.load((JavaRegistryTagCache) session.javaRegistries(), server.registries());
        session.setBlockMappings(BlockRegistries.BLOCKS.forVersion(codec.getProtocolVersion()));
        session.setItemMappings(Registries.ITEMS.forVersion(codec.getProtocolVersion()));
        session.setDimensionType(JavaRegistries.DIMENSION_TYPE.getOrThrow(session.javaRegistries(), Key.key("overworld")));
        session.setAuthData(new AuthData("test-mock-player", ClickSetup.PLAYER_UUID, "0", 0, ""));
        return session;
    }

    public static GeyserItemStack item(GeyserSession session, MinecraftServer server, ItemStack stack) {
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, stack);
        return GeyserItemStack.from(session, MinecraftTypes.readOptionalItemStack(buffer));
    }
}
