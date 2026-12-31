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

package org.geysermc.geyser.registry.populator.conversion;

import org.geysermc.geyser.entity.VanillaEntities;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class ConversionHelpersTest {

    @Test
    void picksHelperOfNewestPaletteAtOrBelowVersion() {
        // 2168 = 26.40, 2169 = 26.45, 2193 = 26.50, 2225 = 26.60, 2259 = 26.70
        assertSame(ConversionHelpers.TWENTY_SIX_FORTY, ConversionHelpers.getForProtocolVersion(2168));
        assertSame(ConversionHelpers.TWENTY_SIX_FORTY, ConversionHelpers.getForProtocolVersion(2169));
        assertSame(ConversionHelpers.TWENTY_SIX_FIFTY, ConversionHelpers.getForProtocolVersion(2193));
        assertSame(ConversionHelpers.TWENTY_SIX_SIXTY, ConversionHelpers.getForProtocolVersion(2225));
        assertSame(ConversionHelper.NOOP, ConversionHelpers.getForProtocolVersion(2259));
    }

    @Test
    void remapsFrostbiteForClientsBelow2670() {
        for (int version : new int[]{2168, 2169, 2193, 2225}) {
            assertEquals(VanillaEntities.ZOMBIE.defaultBedrockDefinition(),
                VanillaEntities.FROSTBITE.versionedBedrockDefinition(version), "protocol " + version);
        }
        assertEquals(VanillaEntities.FROSTBITE.defaultBedrockDefinition(),
            VanillaEntities.FROSTBITE.versionedBedrockDefinition(2259));
    }
}
