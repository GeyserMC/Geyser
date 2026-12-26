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
import net.kyori.adventure.text.format.NamedTextColor;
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
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.IntEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.ObjectEntityMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.awt.Color;
import java.util.UUID;
import java.util.function.Consumer;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContextScoreboard.mockContextScoreboard;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

    /**
     * Without a color in an update Bedrock keeps the previous one, so plain text after colored text must be sent as white.
     */
    @Test
    void plainTextAfterColoredTextIsWhite() {
        mockContextScoreboard(context -> {
            when(context.session().getBedrockDimension()).thenReturn(BedrockDimension.OVERWORLD);

            TextDisplayEntity entity = spawn(context, 0, 0, display -> display.setTextMetadata(text(Component.text("Red", NamedTextColor.RED))));
            sentText(context);
            entity.setTextMetadata(text(Component.text("Plain")));
            entity.updatePrimitiveText();
            assertEquals(new Color(255, 255, 255, 255), sentText(context).getColor());
        });
    }

    /**
     * Java keeps HORIZONTAL text turned by the entity's yaw, so Bedrock gets it as upright text with that yaw.
     */
    @Test
    void horizontalTextKeepsTheEntityYaw() {
        mockContextScoreboard(context -> {
            when(context.session().getBedrockDimension()).thenReturn(BedrockDimension.OVERWORLD);

            spawn(context, 90, 45, entity -> {
                entity.setTextMetadata(text(Component.text("Shop")));
                entity.setBillboard(new ByteEntityMetadata(15, MetadataTypes.BYTE, (byte) Billboard.HORIZONTAL.ordinal()));
            });
            DebugText text = sentText(context);
            assertTrue(text.isUseRotation());
            assertEquals(spawnRotation(context, 90, 0, Billboard.FIXED), text.getRotation());
        });
    }

    /**
     * Java turns the translation with the entity's yaw and pitch. Bedrock can only follow that for text that follows the entity.
     */
    @ParameterizedTest
    @CsvSource({
        "FIXED, 90, 0, 1, 0, 0, 0, 0, 1",
        "FIXED, 0, -90, 0, 1, 0, 0, 0, -1",
        "FIXED, 0, 90, 0, 1, 0, 0, 0, 1",
        "HORIZONTAL, 90, 45, 1, 0, 0, 0, 0, 1",
        "HORIZONTAL, 0, 45, 0, 1, 0, 0, 1, 0",
        "CENTER, 90, 0, 1, 0, 0, 1, 0, 0"
    })
    void translationTurnsWithTheEntity(Billboard billboard, float yaw, float pitch, float tx, float ty, float tz, float x, float y, float z) {
        mockContextScoreboard(context -> {
            when(context.session().getBedrockDimension()).thenReturn(BedrockDimension.OVERWORLD);

            Vector3f without = spawnTranslated(context, billboard, yaw, pitch, Vector3f.ZERO);
            Vector3f with = spawnTranslated(context, billboard, yaw, pitch, Vector3f.from(tx, ty, tz));
            Vector3f moved = with.sub(without);
            assertEquals(x, moved.getX(), 1e-4);
            assertEquals(y, moved.getY(), 1e-4);
            assertEquals(z, moved.getZ(), 1e-4);
        });
    }

    /**
     * A z scale of 0 or below leaves flat text facing the same way, like on Java.
     */
    @ParameterizedTest
    @CsvSource({"0", "-1"})
    void zScaleDoesNotTurnText(float z) {
        mockContextScoreboard(context -> {
            when(context.session().getBedrockDimension()).thenReturn(BedrockDimension.OVERWORLD);

            Vector3f expected = spawnScaled(context, Vector3f.ONE).getRotation();
            Vector3f rotation = spawnScaled(context, Vector3f.from(1, 1, z)).getRotation();
            assertEquals(0, expected.sub(rotation).length(), 1e-3);
        });
    }

    /**
     * Java draws nothing when the x scale is 0, though the 180 degree turn leaves a rounding error in it.
     */
    @Test
    void zeroScaleHidesText() {
        mockContextScoreboard(context -> {
            when(context.session().getBedrockDimension()).thenReturn(BedrockDimension.OVERWORLD);

            assertEquals(0f, spawnScaled(context, Vector3f.from(0, 1, 1)).getScale());
        });
    }

    /**
     * Bedrock ignores light on text, so the colors carry the brightness override. Block/sky light of 0/0, 4/4, 15/0 and no override.
     */
    @ParameterizedTest
    @CsvSource({"0, 24", "0x400040, 116", "0xF0, 255", "-1, 255"})
    void brightnessOverrideDarkensText(int brightness, int grey) {
        mockContextScoreboard(context -> {
            when(context.session().getBedrockDimension()).thenReturn(BedrockDimension.OVERWORLD);

            spawn(context, 0, 0, entity -> {
                entity.setTextMetadata(text(Component.text("Shop")));
                entity.setBackgroundColor(new IntEntityMetadata(25, MetadataTypes.INT, 0x80FFFFFF));
                entity.setBrightness(new IntEntityMetadata(16, MetadataTypes.INT, brightness));
            });
            DebugText text = sentText(context);
            assertEquals(new Color(grey, grey, grey, 255), text.getColor());
            assertEquals(new Color(grey, grey, grey, 128), text.getBackgroundColor());
        });
    }

    private static DebugText spawnScaled(GeyserMockContext context, Vector3f scale) {
        spawn(context, 0, 0, entity -> {
            entity.setTextMetadata(text(Component.text("Shop")));
            entity.setScale(new ObjectEntityMetadata<>(12, MetadataTypes.VECTOR3, scale));
        });
        return sentText(context);
    }

    private static Vector3f spawnTranslated(GeyserMockContext context, Billboard billboard, float yaw, float pitch, Vector3f translation) {
        spawn(context, yaw, pitch, entity -> {
            entity.setTextMetadata(text(Component.text("Shop")));
            entity.setBillboard(new ByteEntityMetadata(15, MetadataTypes.BYTE, (byte) billboard.ordinal()));
            entity.setTranslation(new ObjectEntityMetadata<>(11, MetadataTypes.VECTOR3, translation));
        });
        return sentText(context).getPosition();
    }

    private static Vector3f spawnRotation(GeyserMockContext context, float yaw, float pitch, Billboard billboard) {
        spawn(context, yaw, pitch, entity -> {
            entity.setTextMetadata(text(Component.text("Shop")));
            entity.setBillboard(new ByteEntityMetadata(15, MetadataTypes.BYTE, (byte) billboard.ordinal()));
        });
        return sentText(context).getRotation();
    }

    private static DebugText spawnText(GeyserMockContext context, float pitch, float scale, Billboard billboard) {
        spawn(context, 0, pitch, entity -> {
            entity.setTextMetadata(text(Component.text(THIRTEEN_LINES)));
            entity.setScale(new ObjectEntityMetadata<>(12, MetadataTypes.VECTOR3, Vector3f.from(scale, scale, scale)));
            entity.setBillboard(new ByteEntityMetadata(15, MetadataTypes.BYTE, (byte) billboard.ordinal()));
        });
        return sentText(context);
    }

    private static TextDisplayEntity spawn(GeyserMockContext context, float yaw, float pitch, Consumer<TextDisplayEntity> setup) {
        EntitySpawnContext spawnContext = EntitySpawnContext.DUMMY_CONTEXT.apply(context.session(), UUID.randomUUID(), VanillaEntities.TEXT_DISPLAY);
        spawnContext.yaw(yaw);
        spawnContext.pitch(pitch);
        TextDisplayEntity entity = new TextDisplayEntity(spawnContext);
        setup.accept(entity);
        entity.spawnEntity();
        return entity;
    }

    private static ObjectEntityMetadata<Component> text(Component text) {
        return new ObjectEntityMetadata<>(23, MetadataTypes.COMPONENT, text);
    }

    /**
     * The next text sent to the client, skipping other packets such as the add entity packet.
     */
    private static DebugText sentText(GeyserMockContext context) {
        BedrockPacket packet;
        while ((packet = context.nextPacket()) != null) {
            if (packet instanceof DebugDrawerPacket drawer) {
                return (DebugText) drawer.getShapes().getFirst();
            }
        }
        throw new AssertionError("No text was sent");
    }
}
