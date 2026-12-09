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

import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.level.block.Blocks;

final class Bedrock26_50 extends ConversionHelper {

    Bedrock26_50(@Nullable ConversionHelper parent) {
        super(parent);

        // Deep Freeze content
        addBlock(Blocks.ICE_CRYSTAL, Blocks.SMALL_AMETHYST_BUD);
        addBlockCustom("minecraft:icicle", tag -> {
            tag = withId(tag, "minecraft:pointed_dripstone");
            return removeStates(tag, "attached_bit");
        });

        addItem(Items.ICICLE, Items.POINTED_DRIPSTONE);
        addItem(Items.FROSTBITE_SPAWN_EGG, Items.ZOMBIE_SPAWN_EGG);

        // New block states in Bedrock
        addBlockCustom("minecraft:fire", tag -> removeStates(tag,
            "minecraft:connection_north", "minecraft:connection_east",
            "minecraft:connection_south", "minecraft:connection_west", "minecraft:connection_up"));
        addBlockCustom("minecraft:chorus_plant", tag -> removeStates(tag,
            "minecraft:connection_north", "minecraft:connection_east",
            "minecraft:connection_south", "minecraft:connection_west", "minecraft:connection_up",
            "minecraft:connection_down"));
        addBlockCustom("minecraft:redstone_wire", tag -> removeStates(tag, "redstone_north",
            "redstone_east", "redstone_south", "redstone_west"));
    }
}
