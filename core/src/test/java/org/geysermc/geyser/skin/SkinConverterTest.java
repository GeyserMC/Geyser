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

package org.geysermc.geyser.skin;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class SkinConverterTest {
    private static final String URL = "http://textures.minecraft.net/texture/test";

    @Test
    public void legacySkinIsConvertedTo64x64() {
        BufferedImage legacy = filled(64, 32, 0xFF102030);
        BufferedImage skin = SkinConverter.processSkin(legacy, URL);

        assertEquals(64, skin.getWidth());
        assertEquals(64, skin.getHeight());
    }

    @Test
    public void legacyLimbsAreMirroredIntoTheLeftSlots() {
        BufferedImage legacy = filled(64, 32, 0xFF000000);
        // Leftmost column of the right leg's front face (4..8, 20..32) and of the right arm's front face (44..48, 20..32)
        legacy.setRGB(4, 20, 0xFF00FF00);
        legacy.setRGB(44, 20, 0xFF0000FF);

        BufferedImage skin = SkinConverter.processSkin(legacy, URL);

        // Java copies the leg front face to 20..24, 52..64 and the arm front face to 36..40, 52..64, mirrored horizontally
        assertEquals(0xFF00FF00, skin.getRGB(23, 52));
        assertEquals(0xFF0000FF, skin.getRGB(39, 52));
    }

    @Test
    public void legacyOpaqueHatBecomesTransparent() {
        BufferedImage legacy = filled(64, 32, 0xFF000000);

        BufferedImage skin = SkinConverter.processSkin(legacy, URL);

        assertEquals(0, skin.getRGB(40, 8) >>> 24, "an opaque legacy hat layer must be cleared");
        assertEquals(0xFF, skin.getRGB(8, 8) >>> 24, "the head must stay opaque");
    }

    @Test
    public void legacyHatWithTransparencyIsKept() {
        BufferedImage legacy = filled(64, 32, 0xFF000000);
        legacy.setRGB(33, 1, 0x00000000);
        legacy.setRGB(40, 8, 0xFFAABBCC);

        BufferedImage skin = SkinConverter.processSkin(legacy, URL);

        assertEquals(0xFFAABBCC, skin.getRGB(40, 8));
    }

    @Test
    public void modernSkinKeepsHatAndBaseLayerIsOpaque() {
        BufferedImage modern = filled(64, 64, 0x80112233);

        BufferedImage skin = SkinConverter.processSkin(modern, URL);

        assertEquals(0x80112233, skin.getRGB(40, 8), "the hat layer of a 64x64 skin is left alone");
        assertEquals(0xFF112233, skin.getRGB(8, 8), "the head is made opaque");
        assertEquals(0xFF112233, skin.getRGB(20, 20), "the body is made opaque");
        assertEquals(0xFF112233, skin.getRGB(20, 52), "the left leg is made opaque");
        assertEquals(0x80112233, skin.getRGB(4, 36), "the right leg's outer layer is left alone");
    }

    @Test
    public void wrongSizeIsRejected() {
        assertThrows(IllegalStateException.class, () -> SkinConverter.processSkin(filled(32, 32, 0xFF000000), URL));
    }

    private static BufferedImage filled(int width, int height, int argb) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, argb);
            }
        }
        return image;
    }
}
