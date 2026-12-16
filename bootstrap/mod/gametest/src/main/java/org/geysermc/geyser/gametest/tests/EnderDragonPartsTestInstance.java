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

package org.geysermc.geyser.gametest.tests;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderGetter;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import org.geysermc.geyser.entity.type.living.monster.EnderDragonEntity;

import java.util.List;

/**
 * Ensures Geyser's ender dragon parts match the Java parts in entity ID order and hitbox size,
 * as Java servers expect attacks on a part to use that part's entity ID.
 */
public class EnderDragonPartsTestInstance extends GeyserTestInstance {
    public static final MapCodec<EnderDragonPartsTestInstance> MAP_CODEC = RecordCodecBuilder.mapCodec(instance ->
        commonFields(instance).apply(instance, EnderDragonPartsTestInstance::new)
    );

    public EnderDragonPartsTestInstance(HolderGetter<TestEnvironmentDefinition<?>> testEnvironments, boolean required) {
        super(testEnvironments, required);
    }

    @Override
    public void run(GameTestHelper helper) {
        EnderDragon dragon = EntityTypes.ENDER_DRAGON.create(helper.getLevel(), EntitySpawnReason.COMMAND);
        helper.assertTrue(dragon != null, "Ender dragon could not be created");

        try {
            EnderDragonPart[] javaParts = dragon.getSubEntities();
            List<EnderDragonEntity.PartSize> geyserParts = EnderDragonEntity.PART_SIZES;
            helper.assertValueEqual(geyserParts.size(), javaParts.length, "number of ender dragon parts");

            for (int i = 0; i < javaParts.length; i++) {
                EnderDragonPart javaPart = javaParts[i];
                EnderDragonEntity.PartSize geyserPart = geyserParts.get(i);
                String description = "ender dragon part " + i + " (" + javaPart.name + ")";

                // Geyser assumes the part ID is the dragon ID + index + 1
                helper.assertValueEqual(dragon.getId() + i + 1, javaPart.getId(), "entity ID of " + description);
                helper.assertValueEqual(geyserPart.width(), javaPart.getBbWidth(), "width of " + description);
                helper.assertValueEqual(geyserPart.height(), javaPart.getBbHeight(), "height of " + description);
            }
        } finally {
            dragon.discard();
        }

        helper.succeed();
    }

    @Override
    public MapCodec<EnderDragonPartsTestInstance> codec() {
        return MAP_CODEC;
    }

    @Override
    protected MutableComponent typeDescription() {
        return Component.literal("Geyser Ender Dragon Parts Test");
    }
}
