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

package org.geysermc.geyser.entity.type;

import net.kyori.adventure.text.Component;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.debugshape.DebugText;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.DebugDrawerPacket;
import org.geysermc.geyser.entity.VanillaEntities;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.type.DisplayBaseEntity.Billboard;
import org.geysermc.geyser.level.BedrockDimension;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.MetadataTypes;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.ByteEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.ObjectEntityMetadata;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.UUID;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContextScoreboard.mockContextScoreboard;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.when;

public class TextDisplayEntityTest {
    private static final String THIRTEEN_LINES = "1\n2\n3\n4\n5\n6\n7\n8\n9\n10\n11\n12\n13";
    // Bedrock moves 13 lines of text up by 0.125 blocks for each of its 12 extra lines
    private static final float BEDROCK_LIFT = 0.125f * 12;
    // Where the first line goes in the text's own space, as a multiple of the scale: 13 Java lines minus Bedrock's anchor offset
    private static final float FIRST_LINE = 0.25f * 13 - 0.025f;

    /**
     * Once Bedrock has moved the text up, its first line has to sit where Java's first line is, along the text's own
     * up axis, whether the display stands upright or lies flat on the floor, and at any scale.
     */
    @ParameterizedTest
    @CsvSource({
        "0, 0.6, 0, 1, 0",
        "0, 2, 0, 1, 0",
        "-90, 0.6, 0, 0, -1",
        "-90, 2, 0, 0, -1"
    })
    void multiLineTextLandsOnJavaFirstLine(float pitch, float scale, float upX, float upY, float upZ) {
        mockContextScoreboard(context -> {
            when(context.session().getBedrockDimension()).thenReturn(BedrockDimension.OVERWORLD);

            Vector3f shown = spawnText(context, pitch, scale, Billboard.FIXED).getPosition().up(BEDROCK_LIFT);
            Vector3f javaFirstLine = Vector3f.from(upX, upY, upZ).mul(FIRST_LINE * scale);

            assertEquals(javaFirstLine.getX(), shown.getX(), 1e-4);
            assertEquals(javaFirstLine.getY(), shown.getY(), 1e-4);
            assertEquals(javaFirstLine.getZ(), shown.getZ(), 1e-4);
        });
    }

    /**
     * Billboarded text faces the camera, so the pitch of the entity must not move it.
     */
    @ParameterizedTest
    @EnumSource(value = Billboard.class, names = "FIXED", mode = EnumSource.Mode.EXCLUDE)
    void pitchDoesNotMoveBillboardedText(Billboard billboard) {
        mockContextScoreboard(context -> {
            when(context.session().getBedrockDimension()).thenReturn(BedrockDimension.OVERWORLD);

            DebugText upright = spawnText(context, 0, 1, billboard);
            DebugText pitched = spawnText(context, -90, 1, billboard);
            assertEquals(upright.getPosition(), pitched.getPosition());
        });
    }

    private static DebugText spawnText(GeyserMockContext context, float pitch, float scale, Billboard billboard) {
        EntitySpawnContext spawnContext = EntitySpawnContext.DUMMY_CONTEXT.apply(context.session(), UUID.randomUUID(), VanillaEntities.TEXT_DISPLAY);
        spawnContext.pitch(pitch);
        TextDisplayEntity entity = new TextDisplayEntity(spawnContext);
        entity.setTextMetadata(new ObjectEntityMetadata<>(23, MetadataTypes.COMPONENT, Component.text(THIRTEEN_LINES)));
        entity.setScale(new ObjectEntityMetadata<>(12, MetadataTypes.VECTOR3, Vector3f.from(scale, scale, scale)));
        entity.setBillboard(new ByteEntityMetadata(15, MetadataTypes.BYTE, (byte) billboard.ordinal()));
        entity.spawnEntity();

        // The add entity packet, then the text itself
        context.nextPacket();
        BedrockPacket packet = context.nextPacket();
        return (DebugText) assertInstanceOf(DebugDrawerPacket.class, packet).getShapes().getFirst();
    }
}
