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
import org.geysermc.geyser.entity.VanillaEntities;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.level.block.Blocks;

final class Bedrock26_60 extends ConversionHelper {

    Bedrock26_60(@Nullable ConversionHelper parent) {
        super(parent);

        // Deep Freeze content
        addBlock(Blocks.BRITTLE_ICE, Blocks.FROSTED_ICE);

        addBlock(Blocks.PACKED_ICE_BRICKS, Blocks.PRISMARINE_BRICKS);
        addBlock(Blocks.PACKED_ICE_BRICK_SLAB, Blocks.PRISMARINE_BRICK_SLAB);
        addBlockOnly("minecraft:packed_ice_brick_double_slab", "minecraft:prismarine_brick_double_slab");
        addBlock("minecraft:packed_ice_brick_stairs", "minecraft:prismarine_bricks_stairs",
            Items.PACKED_ICE_BRICK_STAIRS, Items.PRISMARINE_BRICK_STAIRS, false);
        addBlock(Blocks.PACKED_ICE_BRICK_WALL, Blocks.PRISMARINE_WALL);
        addBlock(Blocks.CHISELED_PACKED_ICE, Blocks.PACKED_ICE);

        addBlock(Blocks.SNOW_BRICKS, Blocks.QUARTZ_BRICKS);
        addBlock(Blocks.SNOW_BRICK_SLAB, Blocks.QUARTZ_SLAB);
        addBlockOnly("minecraft:snow_brick_double_slab", "minecraft:quartz_double_slab");
        addBlock(Blocks.SNOW_BRICK_STAIRS, Blocks.QUARTZ_STAIRS);
        addBlock(Blocks.SNOW_BRICK_WALL, Blocks.DIORITE_WALL);

        addBlock(Blocks.CALCITE_SLAB, Blocks.DIORITE_SLAB);
        addBlockOnly("minecraft:calcite_double_slab", "minecraft:diorite_double_slab");
        addBlock(Blocks.CALCITE_STAIRS, Blocks.DIORITE_STAIRS);
        addBlock(Blocks.CALCITE_PILLAR, Blocks.QUARTZ_PILLAR);
        addBlock(Blocks.CALCITE_WALL, Blocks.DIORITE_WALL);

        addBlock(Blocks.POLISHED_CALCITE, Blocks.POLISHED_DIORITE);
        addBlock(Blocks.POLISHED_CALCITE_SLAB, Blocks.POLISHED_DIORITE_SLAB);
        addBlockOnly("minecraft:polished_calcite_double_slab", "minecraft:polished_diorite_double_slab");
        addBlock(Blocks.POLISHED_CALCITE_STAIRS, Blocks.POLISHED_DIORITE_STAIRS);
        addBlock(Blocks.POLISHED_CALCITE_WALL, Blocks.DIORITE_WALL);

        addBlock(Blocks.POLISHED_CALCITE_BRICKS, Blocks.QUARTZ_BRICKS);
        addBlock(Blocks.POLISHED_CALCITE_BRICK_SLAB, Blocks.QUARTZ_SLAB);
        addBlockOnly("minecraft:polished_calcite_brick_double_slab", "minecraft:quartz_double_slab");
        addBlock(Blocks.POLISHED_CALCITE_BRICK_STAIRS, Blocks.QUARTZ_STAIRS);
        addBlock(Blocks.POLISHED_CALCITE_BRICK_WALL, Blocks.DIORITE_WALL);

        addBlock(Blocks.CHISELED_SOULSHALE, Blocks.WARPED_PLANKS);

        addItem(Items.MUSIC_DISC_FLURRY, Items.MUSIC_DISC_WAIT);
        addItem(Items.ICE_BALL, Items.SNOWBALL);

        // New block states in Bedrock
        addBlockCustom("minecraft:unpowered_repeater", tag -> removeStates(tag, "locked"));
        addBlockCustom("minecraft:powered_repeater", tag -> removeStates(tag, "locked"));
        addBlockCustom("minecraft:scaffolding", tag -> removeStates(tag, "bottom"));

        addEntity(VanillaEntities.FROSTBITE, VanillaEntities.ZOMBIE);
        addEntity(VanillaEntities.ICE_BALL, VanillaEntities.SNOWBALL);
    }
}
