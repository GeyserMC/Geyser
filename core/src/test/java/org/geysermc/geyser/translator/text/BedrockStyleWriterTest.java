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

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.flattener.ComponentFlattener;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.CharacterAndFormat;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BedrockStyleWriterTest {
    private static final BedrockStyleWriter.ColorCodes CODES = new BedrockStyleWriter.ColorCodes(javaFormatsWithoutStrikethroughAndUnderline());
    private static final Style LORE = Style.style(NamedTextColor.DARK_PURPLE, TextDecoration.ITALIC);
    private static final Style NAME = Style.style(TextDecoration.ITALIC);

    @Test
    void sameStyleAsClientNeedsNoCodes() {
        assertEquals("lore", write(lore("lore"), LORE, null));
    }

    @Test
    void unknownClientColourIsAlwaysWritten() {
        assertEquals("§fname", write(Component.text("name", NamedTextColor.WHITE, TextDecoration.ITALIC), NAME, null));
    }

    @Test
    void decorationOffNeedsReset() {
        assertEquals("§r§5lore", write(lore("lore").decoration(TextDecoration.ITALIC, false), LORE, null));
    }

    @Test
    void obfuscatedIsAdded() {
        assertEquals("§klore", write(lore("lore").decorate(TextDecoration.OBFUSCATED), LORE, null));
    }

    @Test
    void hexColourUsesNearestCode() {
        assertEquals("§clore", write(lore("lore").color(TextColor.color(0xFF5556)), LORE, null));
    }

    @Test
    void newlineWritesTheStyleAgain() {
        assertEquals("a\n§r§5§ob", write(lore("a\nb"), LORE, null));
    }

    @Test
    void emptyLinesGetNoCodes() {
        assertEquals("a\n\n§r§5§ob", write(lore("a\n\nb"), LORE, null));
    }

    @Test
    void legacyColourInTextLastsPastALineBreak() {
        // Java: the style from a legacy code lasts until the text component ends, line breaks included
        assertEquals("§r§cfoo\n§r§cbar", write(lore("§cfoo\nbar"), LORE, null));
    }

    @Test
    void legacyColourInTextTurnsDecorationsOff() {
        // Java: a legacy colour code clears formatting, so this is red and upright
        assertEquals("§r§cRed", write(lore("§cRed"), LORE, null));
    }

    @Test
    void legacyColourInTextIsUndoneForTheNextComponent() {
        Component line = Component.text().style(LORE).append(Component.text("§cA"), Component.text("B")).build();
        assertEquals("§r§cA§5§oB", write(line, LORE, null));
    }

    @Test
    void legacyResetInTextGoesBackToTheComponentStyle() {
        // Java: a legacy reset goes back to the text component's own style, not to plain white
        assertEquals("§r§ca§5§ob", write(lore("§ca§rb"), LORE, null));
    }

    @Test
    void legacyResetAtTheEndOfTextIsLeftOut() {
        Component line = Component.text().style(LORE).append(Component.text("a§r"), Component.text("b")).build();
        assertEquals("ab", write(line, LORE, null));
    }

    @Test
    void trailingStyleUndoesLegacyColourInText() {
        Style gray = Style.style(NamedTextColor.GRAY);
        Style white = Style.style(NamedTextColor.WHITE);
        assertEquals("§f§cFoo§f", write(Component.text("§cFoo", white), gray, white));
    }

    @Test
    void legacyCodesAreCaseInsensitive() {
        assertEquals("§r§cRed", write(lore("§CRed"), LORE, null));
    }

    @Test
    void legacyCodesJavaDoesNotHaveAreDropped() {
        // Java: unknown codes are dropped; §m and §n are strikethrough and underline, which Bedrock can't show
        assertEquals("lore", write(lore("§glo§mr§ne"), LORE, null));
    }

    @Test
    void danglingSectionSignIsDropped() {
        // Java drops it; on Bedrock it would combine with the code the client appends after the text
        assertEquals("lore", write(lore("lore§"), LORE, null));
    }

    private static Component lore(String text) {
        return Component.text(text, LORE);
    }

    private static String write(Component text, Style clientStyle, @Nullable Style trailingStyle) {
        BedrockStyleWriter writer = new BedrockStyleWriter(CODES, clientStyle);
        ComponentFlattener.basic().flatten(text, writer);
        if (trailingStyle != null) {
            writer.switchTo(trailingStyle);
        }
        return writer.result();
    }

    private static List<CharacterAndFormat> javaFormatsWithoutStrikethroughAndUnderline() {
        List<CharacterAndFormat> formats = new ArrayList<>(CharacterAndFormat.defaults());
        formats.remove(CharacterAndFormat.STRIKETHROUGH);
        formats.remove(CharacterAndFormat.UNDERLINED);
        return formats;
    }
}
