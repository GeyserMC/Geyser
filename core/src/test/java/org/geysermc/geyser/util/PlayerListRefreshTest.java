package org.geysermc.geyser.util;

import org.cloudburstmc.protocol.bedrock.data.skin.ImageData;
import org.cloudburstmc.protocol.bedrock.data.skin.SerializedSkin;
import org.cloudburstmc.protocol.bedrock.packet.PlayerListPacket;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContextScoreboard.spawnPlayerSilently;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PlayerListRefreshTest {
    private static PlayerListPacket.Entry entry(UUID uuid, int color) {
        var entry = new PlayerListPacket.Entry(uuid);
        var pixels = new byte[64 * 64 * 4];
        pixels[0] = (byte) color;
        entry.setSkin(SerializedSkin.builder()
            .skinId("test")
            .fullSkinId("test")
            .geometryName("geometry.humanoid.custom")
            .skinData(ImageData.of(pixels))
            .capeData(ImageData.EMPTY)
            .build());
        return entry;
    }

    @Test
    void suppressIdenticalListedSkinsAndIgnoreLateResultsAfterRemoval() {
        GeyserMockContext.mockSession(ctx -> {
            var viewer = ctx.session();
            var peer = spawnPlayerSilently(ctx, "Peer", 17);
            peer.setListed(true);
            var id = peer.uuid();

            PlayerListUtils.sendSkinUsingPlayerList(viewer, entry(id, 12), peer, true);
            PlayerListUtils.sendSkinUsingPlayerList(viewer, entry(id, 12), peer, true);
            assertEquals(1, ctx.packetCount());

            PlayerListUtils.sendSkinUsingPlayerList(viewer, entry(id, 13), peer, true);
            assertEquals(2, ctx.packetCount());

            viewer.getEntityCache().removePlayerEntity(id);
            int previous = ctx.packetCount();
            PlayerListUtils.sendSkinUsingPlayerList(viewer, entry(id, 14), peer, true);
            assertEquals(previous, ctx.packetCount());
        });
    }

    @Test
    void alwaysSendTemporaryAddRemovePairs() {
        GeyserMockContext.mockSession(ctx -> {
            var peer = spawnPlayerSilently(ctx, "Peer", 18);
            for (int i = 0; i < 2; i++) {
                PlayerListUtils.sendSkinUsingPlayerList(ctx.session(), entry(peer.uuid(), 12), peer, false);
                assertEquals(PlayerListPacket.Action.ADD, ((PlayerListPacket) ctx.nextPacket()).getAction());
                assertEquals(PlayerListPacket.Action.REMOVE, ((PlayerListPacket) ctx.nextPacket()).getAction());
            }
        });
    }
}
