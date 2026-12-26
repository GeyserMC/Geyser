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

package org.geysermc.geyser.inventory.recipe;

import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.MultiRecipeData;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.util.InventoryUtils;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class RecipeNetIdTest {

    @Test
    public void sessionRecipesStartAfterCartographyRecipes() {
        // Reads InventoryUtils first, like the first session after startup does
        int last = InventoryUtils.LAST_RECIPE_NET_ID;
        assertEquals(RecipeUtil.CARTOGRAPHY_RECIPES.size(), last);
        assertEquals(last, RecipeUtil.CARTOGRAPHY_RECIPES.stream().mapToInt(MultiRecipeData::getNetId).max().orElseThrow());
    }

    @Test
    public void discoveredRecipeLeavesTheNextIdFree() {
        mockContext(() -> {
            AtomicInteger nextNetId = new AtomicInteger(5);
            GeyserSession session = mock(GeyserSession.class);
            when(session.getLastRecipeNetId()).thenReturn(nextNetId);
            GeyserItemStack template = mock(GeyserItemStack.class, RETURNS_DEEP_STUBS);
            when(template.asItem().javaKey().value()).thenReturn("coast_armor_trim_smithing_template");

            GeyserSmithingRecipe<?> recipe = new TrimRecipes().addDiscoveredRecipe(session, template,
                mock(GeyserItemStack.class), mock(GeyserItemStack.class), mock(ItemStack.class)).orElseThrow();

            // Newly unlocked recipes start at the counter's current value
            assertEquals(5, ((GeyserSmithingRecipe.Trim) recipe).netId());
            assertEquals(6, nextNetId.get());
        });
    }
}
