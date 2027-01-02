/*
 * Copyright (c) 2019-2022 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.util;

import net.kyori.adventure.key.Key;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.Attribute;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeModifier;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.AttributeType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.attribute.ModifierOperation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AttributeUtilsTest {
    @Test
    void clampsAfterAllModifiers() {
        Attribute health = new Attribute(AttributeType.Builtin.MAX_HEALTH, 20);
        health.getModifiers().add(new AttributeModifier(Key.key("test:bonus"), 1100, ModifierOperation.ADD));
        assertEquals(1024, AttributeUtils.calculateValue(health));

        health.getModifiers().add(new AttributeModifier(Key.key("test:half"), -0.5, ModifierOperation.ADD_MULTIPLIED_TOTAL));
        assertEquals(560, AttributeUtils.calculateValue(health));
    }

    @Test
    void usesTheAttributeMinimumForLowOrUndefinedValues() {
        assertEquals(1, AttributeUtils.calculateValue(new Attribute(AttributeType.Builtin.MAX_HEALTH, -10)));
        assertEquals(-1, AttributeUtils.calculateValue(new Attribute(AttributeType.Builtin.GRAVITY, Double.NaN)));
    }
}
