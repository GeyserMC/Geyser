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

package org.geysermc.geyser.network.client;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.cloudburstmc.protocol.bedrock.packet.MobEffectPacket;
import org.geysermc.geyser.api.bedrock.client.ClientCapability;
import org.geysermc.geyser.api.network.ClientProtocol;
import org.geysermc.geyser.api.network.message.Message;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.entity.type.player.PlayerEntity;
import org.geysermc.geyser.level.BedrockDimension;
import org.geysermc.geyser.level.JavaDimension;
import org.geysermc.geyser.network.GeyserNetwork;
import org.geysermc.geyser.network.client.message.CommandSuggestionsMessage;
import org.geysermc.geyser.network.client.message.DimensionHeightMessage;
import org.geysermc.geyser.network.client.message.EntityGlowMessage;
import org.geysermc.geyser.network.client.message.MobEffectMessage;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.java.JavaCommandSuggestionsTranslator;
import org.geysermc.geyser.translator.protocol.java.scoreboard.JavaSetPlayerTeamTranslator;
import org.geysermc.geyser.translator.text.MessageTranslator;
import org.geysermc.geyser.util.DimensionUtils;
import org.geysermc.geyser.util.EntityUtils;
import org.geysermc.mcprotocollib.protocol.data.game.entity.Effect;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.MetadataTypes;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.ByteEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.scoreboard.CollisionRule;
import org.geysermc.mcprotocollib.protocol.data.game.scoreboard.NameTagVisibility;
import org.geysermc.mcprotocollib.protocol.data.game.scoreboard.TeamColor;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundCommandSuggestionsPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.scoreboard.ClientboundSetPlayerTeamPacket;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.geysermc.geyser.scoreboard.network.util.AssertUtils.assertNextPacketType;
import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContextScoreboard.mockContextScoreboard;
import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContextScoreboard.spawnPlayer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClientFeatureTest {

    @Test
    void glowFollowsTheTeamColor() {
        mockContextScoreboard(context -> {
            List<Message<?>> sent = captureMessages(context, "geyser:glowing");
            PlayerEntity player = spawnPlayer(context, "player1", 2);
            assertEquals(List.of(), sent);

            setFlags(player, 0x40);
            context.translate(new JavaSetPlayerTeamTranslator(), new ClientboundSetPlayerTeamPacket("team1", Component.empty(), Component.empty(), Component.empty(),
                false, false, NameTagVisibility.ALWAYS, CollisionRule.NEVER, TeamColor.RED, new String[]{"player1"}));
            setFlags(player, 0x40);
            setFlags(player, 0);
            setFlags(player, 0);

            assertEquals(List.of(
                new EntityGlowMessage(2, true, 0xFFFFFF),
                new EntityGlowMessage(2, true, 0xFF5555),
                new EntityGlowMessage(2, false, 0)
            ), sent);
            discardPackets(context);
        });
    }

    @Test
    void vanillaClientsDoNotGetMessages() {
        mockContextScoreboard(context -> {
            List<Message<?>> sent = captureMessages(context);
            PlayerEntity player = spawnPlayer(context, "player1", 2);
            setFlags(player, 0x40);
            EntityUtils.removeEffect(context.session(), player, Effect.DOLPHINS_GRACE);
            assertEquals(List.of(), sent);
            assertInstanceOf(MobEffectPacket.class, context.packets().getLast());
            discardPackets(context);
        });
    }

    @Test
    void javaOnlyEffectsAreSentAsMessages() {
        mockContextScoreboard(context -> {
            List<Message<?>> sent = captureMessages(context, "geyser:mob_effects");
            PlayerEntity player = mock(PlayerEntity.class);
            when(player.getSession()).thenReturn(context.session());
            when(player.geyserId()).thenReturn(2L);

            EntityUtils.removeEffect(context.session(), player, Effect.DOLPHINS_GRACE);
            assertEquals(List.of(new MobEffectMessage(2, "minecraft:dolphins_grace", 0, 0, false, false)), sent);
            EntityUtils.removeEffect(context.session(), player, Effect.SPEED);
            assertNextPacketType(context, MobEffectPacket.class);
            assertEquals(1, sent.size());
        });
    }

    @Test
    void suggestionsNeedTheirCapability() {
        ClientboundCommandSuggestionsPacket packet = new ClientboundCommandSuggestionsPacket(0, 1, 2, new String[]{"me"}, new Component[]{null});
        mockContextScoreboard(context -> {
            List<Message<?>> sent = captureMessages(context, "geyser:glowing");
            context.translate(new JavaCommandSuggestionsTranslator(), packet);
            assertEquals(List.of(), sent);
        });
        mockContextScoreboard(context -> {
            List<Message<?>> sent = captureMessages(context, "geyser:command_suggestions");
            context.translate(new JavaCommandSuggestionsTranslator(), packet);
            assertEquals(List.of(new CommandSuggestionsMessage(0, 1, 2, List.of(new CommandSuggestionsMessage.Suggestion("me", Optional.empty())))), sent);
        });
    }

    @Test
    void dimensionUsesTheJavaHeight() {
        mockContextScoreboard(context -> {
            List<Message<?>> sent = captureMessages(context, "geyser:dimension_heights");
            DimensionUtils.setBedrockDimension(context.session(), BedrockDimension.THE_NETHER.bedrockId(),
                new JavaDimension(-128, 512, false, false, 1, true, null));

            assertEquals(List.of(new DimensionHeightMessage(1, -128, 512)), sent);
            ArgumentCaptor<BedrockDimension> dimension = ArgumentCaptor.forClass(BedrockDimension.class);
            verify(context.session()).setBedrockDimension(dimension.capture());
            assertEquals(-128, dimension.getValue().minY());
            assertEquals(512, dimension.getValue().height());
        });
    }

    @Test
    void chatIsConvertedToTheCurrentJavaFormat() {
        Component message = Component.text("Click").clickEvent(ClickEvent.runCommand("/help"));
        assertEquals("{\"click_event\":{\"action\":\"run_command\",\"command\":\"/help\"},\"text\":\"Click\"}", MessageTranslator.convertToJson(message, "en_us"));
    }

    private static List<Message<?>> captureMessages(GeyserMockContext context, String... capabilities) {
        GeyserSession session = context.session();
        Set<ClientCapability> supported = capabilities.length == 0 ? Set.of() : Set.of(new ClientCapabilityImpl(Identifier.of(capabilities[0]), 1));
        when(session.client()).thenReturn(new GeyserClientData(1, "Test", "1", supported, Map.of()));

        List<Message<?>> sent = new ArrayList<>();
        GeyserNetwork network = mock(GeyserNetwork.class);
        doAnswer(call -> sent.add(call.getArgument(1))).when(network).send(any(ClientProtocol.class), any(Message.Simple.class));
        when(session.getNetwork()).thenReturn(network);
        return sent;
    }

    private static void discardPackets(GeyserMockContext context) {
        while (context.packetCount() > 0) {
            context.nextPacket();
        }
    }

    private static void setFlags(PlayerEntity player, int flags) {
        player.setFlags(new ByteEntityMetadata(0, MetadataTypes.BYTE, (byte) flags));
        player.updateBedrockMetadata();
    }
}
