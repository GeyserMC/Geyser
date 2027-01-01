/*
 * Copyright (c) 2019-2026 GeyserMC. http://geysermc.org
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

import net.kyori.adventure.key.Key;
import org.geysermc.cumulus.component.Component;
import org.geysermc.cumulus.component.InputComponent;
import org.geysermc.cumulus.component.ToggleComponent;
import org.geysermc.geyser.registry.java.BuiltInJavaRegistries;
import org.geysermc.geyser.translator.text.TextTranslator;
import org.geysermc.geyser.util.TypeAdapter;

/**
 * GameRule types, used in the gamerule menu
 */
public sealed interface GameRule<T> {

    /**
     * The category of this gamerule
     */
    GameRuleCategory category();

    /**
     * The {@link TypeAdapter} used for this gamerule
     */
    TypeAdapter<T> adapter();

    /**
     * default value for the gamerule
     */
    T defaultValue();

    /**
     * ensures gamerule values are within range
     */
    boolean validate(T value);

    Component toComponent(TextTranslator translator, String currentValue);

    record Int(GameRuleCategory category, int min, int max, Integer defaultValue) implements GameRule<Integer> {

        @Override
        public TypeAdapter<Integer> adapter() {
            return TypeAdapter.INTEGER;
        }

        @Override
        public boolean validate(Integer value) {
            return value <= max && value >= min;
        }

        @Override
        public Component toComponent(TextTranslator translator, String currentValue) {
            return InputComponent.of(GameRule.translate(translator, this), currentValue, currentValue);
        }
    }

    record Bool(GameRuleCategory category, Boolean defaultValue) implements GameRule<Boolean> {

        @Override
        public TypeAdapter<Boolean> adapter() {
            return TypeAdapter.BOOLEAN;
        }

        @Override
        public boolean validate(Boolean value) {
            return value != null;
        }

        @Override
        public Component toComponent(TextTranslator translator, String currentValue) {
            return ToggleComponent.of(GameRule.translate(translator, this), adapter().parser().apply(currentValue));
        }
    }

    private static String translate(TextTranslator translator, GameRule<?> gameRule) {
        Key key = BuiltInJavaRegistries.GAME_RULE.getKeyOrThrow(gameRule);
        String translatable = "gamerule." + key.namespace() + "." + key.value().replace('/', '.');
        return translator.convertText(net.kyori.adventure.text.Component.translatable(translatable));
    }
}
