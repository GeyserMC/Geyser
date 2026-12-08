/*
 * Copyright (c) 2019-2025 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.translator.text;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.kyori.adventure.text.flattener.FlattenerListener;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.CharacterAndFormat;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.text.ChatColor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Writes flattened Java text for a place where the Bedrock client already puts its own format codes in front of it,
 * such as item names and lore, using only the codes needed to get from the current style to the next one.
 *
 * <p>On Bedrock a colour code keeps bold, italic and obfuscated on; only a reset turns them off.</p>
 */
final class BedrockStyleWriter implements FlattenerListener {
    private static final TextDecoration[] DECORATIONS = {TextDecoration.OBFUSCATED, TextDecoration.BOLD, TextDecoration.ITALIC};
    private static final String DECORATION_CODES = "klo";
    private static final String JAVA_COLOR_CODES = "0123456789abcdef";

    private final ColorCodes colorCodes;
    private final StringBuilder output = new StringBuilder();
    private final Deque<Style> styles = new ArrayDeque<>();
    /** The current colour code, or 0 while it's unknown. */
    private char color;
    private int decorations;
    /** After a line break the client's style is unknown, so everything is written again. */
    private boolean unknownState;
    /** Whether the current text component's style has been written since it started, or since the last line break or legacy reset. */
    private boolean styleWritten;
    /** Whether a legacy code in the current text component changed its style. Java keeps that style across a line break. */
    private boolean legacyStyled;

    /**
     * @param clientStyle the style the Bedrock client applies in front of the text, without a colour if that's unknown
     */
    BedrockStyleWriter(ColorCodes colorCodes, Style clientStyle) {
        this.colorCodes = colorCodes;
        this.styles.push(Style.empty());
        this.color = clientStyle.color() == null ? 0 : colorCodes.code(clientStyle.color());
        this.decorations = decorationFlags(clientStyle);
    }

    @Override
    public void pushStyle(@NonNull Style style) {
        styles.push(style.merge(styles.element(), Style.Merge.Strategy.IF_ABSENT_ON_TARGET));
    }

    @Override
    public void popStyle(@NonNull Style style) {
        styles.pop();
    }

    @Override
    public void component(@NonNull String text) {
        Style style = styles.element();
        styleWritten = false;
        legacyStyled = false;
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                write(style, text, start, i);
                output.append('\n');
                if (legacyStyled) {
                    // The client's style is lost at a line break, so the style set by legacy codes is written again
                    writeCurrentStyle();
                } else {
                    unknownState = true;
                    styleWritten = false;
                }
                start = i + 1;
            } else if (c == ChatColor.ESCAPE) {
                write(style, text, start, i);
                if (i + 1 < text.length()) {
                    writeStyle(style);
                    legacyCode(text.charAt(++i));
                }
                // Java drops a section sign at the end of the text
                start = i + 1;
            }
        }
        write(style, text, start, text.length());
    }

    private void write(Style style, String text, int start, int end) {
        if (start < end) {
            writeStyle(style);
            output.append(text, start, end);
        }
    }

    private void writeStyle(Style style) {
        if (!styleWritten) {
            switchTo(style);
            styleWritten = true;
        }
    }

    /**
     * A legacy format code in the text itself, read like Java's {@code StringDecomposer#iterateFormatted}: codes are
     * case-insensitive, a colour code turns bold, italic and obfuscated off, a reset goes back to the text
     * component's own style, and unknown codes are dropped. So are strikethrough and underline: Bedrock has neither,
     * and its §m and §n are colours.
     */
    private void legacyCode(char code) {
        code = Character.toLowerCase(code);
        if (code == 'r') {
            // Not written: the component's style is written again before the next text
            styleWritten = false;
            legacyStyled = false;
            return;
        }
        int decoration = DECORATION_CODES.indexOf(code);
        if (decoration != -1) {
            decorations |= 1 << decoration;
        } else if (JAVA_COLOR_CODES.indexOf(code) != -1) {
            if (decorations != 0) {
                output.append(ChatColor.RESET);
                decorations = 0;
            }
            color = code;
        } else {
            return;
        }
        legacyStyled = true;
        output.append(ChatColor.ESCAPE).append(code);
    }

    private void writeCurrentStyle() {
        output.append(ChatColor.RESET).append(ChatColor.ESCAPE).append(color);
        for (int i = 0; i < DECORATIONS.length; i++) {
            if ((decorations & (1 << i)) != 0) {
                output.append(ChatColor.ESCAPE).append(DECORATION_CODES.charAt(i));
            }
        }
    }

    /**
     * Switches to the given style, e.g. the style the client's own text after ours should have.
     */
    void switchTo(Style style) {
        char targetColor = colorCodes.code(style.color());
        int targetDecorations = decorationFlags(style);
        if (unknownState || (decorations & ~targetDecorations) != 0) {
            output.append(ChatColor.RESET).append(ChatColor.ESCAPE).append(targetColor);
            decorations = 0;
            unknownState = false;
        } else if (targetColor != color) {
            output.append(ChatColor.ESCAPE).append(targetColor);
        }
        for (int i = 0; i < DECORATIONS.length; i++) {
            int flag = 1 << i;
            if ((targetDecorations & flag) != 0 && (decorations & flag) == 0) {
                output.append(ChatColor.ESCAPE).append(DECORATION_CODES.charAt(i));
            }
        }
        color = targetColor;
        decorations = targetDecorations;
    }

    String result() {
        return output.toString();
    }

    private static int decorationFlags(Style style) {
        int flags = 0;
        for (int i = 0; i < DECORATIONS.length; i++) {
            if (style.decoration(DECORATIONS[i]) == TextDecoration.State.TRUE) {
                flags |= 1 << i;
            }
        }
        return flags;
    }

    /**
     * The Bedrock colour codes, picked the same way as by the legacy serializer {@link MessageTranslator} uses:
     * a colour without a code of its own gets the code of the nearest colour.
     */
    static final class ColorCodes {
        private final Object2IntMap<TextColor> codes = new Object2IntOpenHashMap<>();
        private final List<TextColor> colors = new ArrayList<>();

        ColorCodes(List<CharacterAndFormat> formats) {
            for (CharacterAndFormat format : formats) {
                if (format.format() instanceof TextColor textColor) {
                    codes.put(textColor, format.character());
                    colors.add(textColor);
                }
            }
        }

        /**
         * @return the code of the given colour, white's if there is none
         */
        char code(@Nullable TextColor color) {
            if (color == null) {
                color = NamedTextColor.WHITE;
            }
            int code = codes.getOrDefault(color, -1);
            if (code == -1) {
                code = codes.getInt(TextColor.nearestColorTo(colors, color));
            }
            return (char) code;
        }
    }
}
