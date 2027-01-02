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

import java.awt.image.BufferedImage;

/**
 * Converts downloaded Java Edition skins the same way the Java Edition client does
 */
public final class SkinConverter {

    private SkinConverter() {
    }

    /**
     * Prepares a downloaded skin like Java Edition does: legacy 64x32 skins are converted to 64x64 by mirroring
     * the right arm and leg into the left limb slots, the hat layer of a legacy skin is made transparent if it is
     * fully opaque, and the base layer is made opaque.
     *
     * @param image the downloaded skin
     * @param imageUrl the URL of the skin, for the error message
     * @return a 64x64 skin
     * @throws IllegalStateException if the skin is neither 64x32 nor 64x64
     */
    static BufferedImage processSkin(BufferedImage image, String imageUrl) {
        int width = image.getWidth();
        int height = image.getHeight();
        if (width != 64 || (height != 32 && height != 64)) {
            throw new IllegalStateException("Discarding incorrectly sized (" + width + "x" + height + ") skin texture from " + imageUrl);
        }

        boolean legacy = height == 32;
        int[] pixels = new int[64 * 64];
        image.getRGB(0, 0, width, height, pixels, 0, 64);
        if (legacy) {
            copyMirrored(pixels, 4, 16, 16, 32, 4, 4);
            copyMirrored(pixels, 8, 16, 16, 32, 4, 4);
            copyMirrored(pixels, 0, 20, 24, 32, 4, 12);
            copyMirrored(pixels, 4, 20, 16, 32, 4, 12);
            copyMirrored(pixels, 8, 20, 8, 32, 4, 12);
            copyMirrored(pixels, 12, 20, 16, 32, 4, 12);
            copyMirrored(pixels, 44, 16, -8, 32, 4, 4);
            copyMirrored(pixels, 48, 16, -8, 32, 4, 4);
            copyMirrored(pixels, 40, 20, 0, 32, 4, 12);
            copyMirrored(pixels, 44, 20, -8, 32, 4, 12);
            copyMirrored(pixels, 48, 20, -16, 32, 4, 12);
            copyMirrored(pixels, 52, 20, -8, 32, 4, 12);
        }

        setOpaque(pixels, 0, 0, 32, 16);
        if (legacy) {
            clearOpaqueHat(pixels, 32, 0, 64, 32);
        }
        setOpaque(pixels, 0, 16, 64, 32);
        setOpaque(pixels, 16, 48, 48, 64);

        BufferedImage skin = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        skin.setRGB(0, 0, 64, 64, pixels, 0, 64);
        return skin;
    }

    /**
     * Copies a rectangle of a 64 pixel wide image, mirrored horizontally, to the given offset
     */
    private static void copyMirrored(int[] pixels, int startX, int startY, int offsetX, int offsetY, int sizeX, int sizeY) {
        for (int y = 0; y < sizeY; y++) {
            for (int x = 0; x < sizeX; x++) {
                int targetX = startX + offsetX + sizeX - 1 - x;
                pixels[(startY + offsetY + y) * 64 + targetX] = pixels[(startY + y) * 64 + startX + x];
            }
        }
    }

    private static void setOpaque(int[] pixels, int x0, int y0, int x1, int y1) {
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                pixels[y * 64 + x] |= 0xFF000000;
            }
        }
    }

    /**
     * Legacy skins had no transparency, so a hat layer without any translucent pixel is treated as unused and
     * made fully transparent, like Java Edition does
     */
    private static void clearOpaqueHat(int[] pixels, int x0, int y0, int x1, int y1) {
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                if ((pixels[y * 64 + x] >>> 24) < 128) {
                    return;
                }
            }
        }
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                pixels[y * 64 + x] &= 0x00FFFFFF;
            }
        }
    }
}
