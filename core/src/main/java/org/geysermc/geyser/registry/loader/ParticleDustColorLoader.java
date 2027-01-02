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

package org.geysermc.geyser.registry.loader;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.geysermc.geyser.util.ColorUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ParticleDustColorLoader extends EffectRegistryLoader<List<List<Float>>> {

    @Override
    public List<List<Float>> load(String input) {
        List<List<Float>> colours = new ArrayList<>();
        JsonArray array = loadFile(input).getAsJsonArray();

        for (JsonElement state : array) {
            int argb = state.getAsInt();
            List<Float> stateColours = new ObjectArrayList<>();
            stateColours.add(ColorUtils.argbRed(argb) / 255.0F);
            stateColours.add(ColorUtils.argbGreen(argb) / 255.0F);
            stateColours.add(ColorUtils.argbBlue(argb) / 255.0F);
            colours.add(Collections.unmodifiableList(stateColours));
        }

        return Collections.unmodifiableList(colours);
    }
}
