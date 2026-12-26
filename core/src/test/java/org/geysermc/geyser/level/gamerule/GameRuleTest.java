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

package org.geysermc.geyser.level.gamerule;

import org.geysermc.geyser.registry.java.BuiltInJavaRegistries;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The integer gamerules in {@link GameRules} are generated as {@code (min, max, default)} triples; verify that
 * {@link GameRule.Int} reads them that way.
 */
class GameRuleTest {

    @Test
    void integerRulesAcceptTheirOwnDefaultValue() {
        List<GameRule.Int> rules = integerRules();
        assertFalse(rules.isEmpty());
        for (GameRule.Int rule : rules) {
            assertTrue(rule.validate(rule.defaultValue()),
                BuiltInJavaRegistries.GAME_RULE.getKeyOrThrow(rule) + " rejects its own default value " + rule.defaultValue());
        }
    }

    @Test
    void integerRulesAcceptOnlyTheirDeclaredRange() {
        for (GameRule.Int rule : integerRules()) {
            assertTrue(rule.validate(rule.min()), BuiltInJavaRegistries.GAME_RULE.getKeyOrThrow(rule) + " rejects its minimum " + rule.min());
            assertTrue(rule.validate(rule.max()), BuiltInJavaRegistries.GAME_RULE.getKeyOrThrow(rule) + " rejects its maximum " + rule.max());
            if (rule.min() > Integer.MIN_VALUE) {
                assertFalse(rule.validate(rule.min() - 1), BuiltInJavaRegistries.GAME_RULE.getKeyOrThrow(rule) + " accepts a value below its minimum");
            }
            if (rule.max() < Integer.MAX_VALUE) {
                assertFalse(rule.validate(rule.max() + 1), BuiltInJavaRegistries.GAME_RULE.getKeyOrThrow(rule) + " accepts a value above its maximum");
            }
        }
    }

    @Test
    void generatedValuesLandInTheRightFields() {
        // random_tick_speed is generated as (0, Integer.MAX_VALUE, 3)
        assertEquals(3, GameRules.RANDOM_TICK_SPEED.defaultValue());
        assertTrue(GameRules.RANDOM_TICK_SPEED.validate(0));

        // players_sleeping_percentage is generated as (0, Integer.MAX_VALUE, 100)
        assertEquals(100, GameRules.PLAYERS_SLEEPING_PERCENTAGE.defaultValue());
        assertTrue(GameRules.PLAYERS_SLEEPING_PERCENTAGE.validate(0));

        // max_minecart_speed is generated as (1, 1000, 8)
        assertEquals(8, GameRules.MAX_MINECART_SPEED.defaultValue());
        assertTrue(GameRules.MAX_MINECART_SPEED.validate(1));
        assertFalse(GameRules.MAX_MINECART_SPEED.validate(0));
    }

    private static List<GameRule.Int> integerRules() {
        List<GameRule.Int> rules = new ArrayList<>();
        for (GameRule<?> rule : BuiltInJavaRegistries.GAME_RULE) {
            if (rule instanceof GameRule.Int intRule) {
                rules.add(intRule);
            }
        }
        return rules;
    }
}
