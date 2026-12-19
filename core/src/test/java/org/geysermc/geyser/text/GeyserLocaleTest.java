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

package org.geysermc.geyser.text;

import org.geysermc.geyser.GeyserBootstrap;
import org.geysermc.geyser.scoreboard.network.util.EmptyGeyserLogger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GeyserLocaleTest {

    @TempDir
    Path configFolder;

    @Test
    void testFallsBackToAnotherVariantOfTheSameLanguage() {
        withDefaultLocale(Locale.forLanguageTag("de-CH"), () -> {
            GeyserLocale.init(mockBootstrap(Map.of(
                    "languages/texts/de_DE.properties", "language.name=Deutsch",
                    "languages/texts/en_US.properties", "language.name=English")));

            assertEquals("de_DE", GeyserLocale.getDefaultLocale());
        });
    }

    @Test
    void testPrefersTheLanguagesOwnCountry() {
        withDefaultLocale(Locale.forLanguageTag("fr-BE"), () -> {
            GeyserLocale.init(mockBootstrap(Map.of(
                    "languages/texts/fr_CA.properties", "language.name=Français (Canada)",
                    "languages/texts/fr_FR.properties", "language.name=Français",
                    "languages/texts/en_US.properties", "language.name=English")));

            assertEquals("fr_FR", GeyserLocale.getDefaultLocale());
        });
    }

    @Test
    void testExistingLocaleIsNotReplaced() {
        withDefaultLocale(Locale.forLanguageTag("es-AR"), () -> {
            GeyserLocale.init(mockBootstrap(Map.of(
                    "languages/texts/es_AR.properties", "language.name=Español (Argentina)",
                    "languages/texts/es_ES.properties", "language.name=Español",
                    "languages/texts/en_US.properties", "language.name=English")));

            assertEquals("es_AR", GeyserLocale.getDefaultLocale());
        });
    }

    @Test
    void testUnknownLanguageFallsBackToEnglish() {
        withDefaultLocale(Locale.forLanguageTag("tl-PH"), () -> {
            GeyserLocale.init(mockBootstrap(Map.of(
                    "languages/texts/en_US.properties", "language.name=English")));

            assertEquals("en_US", GeyserLocale.getDefaultLocale());
        });
    }

    private GeyserBootstrap mockBootstrap(Map<String, String> resources) {
        GeyserBootstrap bootstrap = mock(GeyserBootstrap.class);
        when(bootstrap.getConfigFolder()).thenReturn(configFolder);
        when(bootstrap.getGeyserLogger()).thenReturn(new EmptyGeyserLogger());
        when(bootstrap.getResourceOrNull(anyString())).thenAnswer(invocation -> {
            String contents = resources.get(invocation.getArgument(0));
            return contents == null ? null : new ByteArrayInputStream(contents.getBytes(StandardCharsets.UTF_8));
        });
        return bootstrap;
    }

    private static void withDefaultLocale(Locale locale, Runnable action) {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(locale);
            action.run();
        } finally {
            Locale.setDefault(previous);
        }
    }
}
