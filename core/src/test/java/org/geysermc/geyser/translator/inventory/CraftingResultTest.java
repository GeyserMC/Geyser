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

package org.geysermc.geyser.translator.inventory;

import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequestSlotData;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.PlaceAction;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.PlayerInventory;
import org.geysermc.geyser.inventory.click.Click;
import org.geysermc.geyser.util.InventoryUtils;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.ItemStackSlotDisplay;
import org.junit.jupiter.api.Test;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CraftingResultTest {
    @Test
    void takeOneResultIntoRequestedHotbarSlot() {
        mockContext(() -> {
            PlayerInventory inventory = mock(PlayerInventory.class);
            when(inventory.getOffsetForHotbar(2)).thenReturn(38);
            when(inventory.getItem(38)).thenReturn(GeyserItemStack.EMPTY);

            var result = new ItemStackSlotDisplay(new ItemStack(1, 4));
            var from = slot(ContainerSlotType.CREATED_OUTPUT, 50);
            var to = slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 2);
            var place = new PlaceAction(4, from, to);
            assertEquals(Click.SWAP_TO_HOTBAR_3, InventoryUtils.getCraftingResultClick(inventory, result, place));
            assertEquals(Click.LEFT_SHIFT, InventoryUtils.getCraftingResultClick(inventory, result, new PlaceAction(2, from, to)));
            assertEquals(Click.LEFT_SHIFT, InventoryUtils.getCraftingResultClick(inventory, result,
                    new PlaceAction(4, from, slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 9))));
            assertEquals(Click.LEFT_SHIFT, InventoryUtils.getCraftingResultClick(inventory, result,
                    new PlaceAction(4, from, slot(ContainerSlotType.INVENTORY, 2))));

            var occupied = mock(GeyserItemStack.class);
            when(inventory.getItem(38)).thenReturn(occupied);
            assertEquals(Click.LEFT_SHIFT, InventoryUtils.getCraftingResultClick(inventory, result, place));
        });
    }

    private static ItemStackRequestSlotData slot(ContainerSlotType type, int slot) {
        return new ItemStackRequestSlotData(type, slot, 1, new FullContainerName(type, null));
    }
}
