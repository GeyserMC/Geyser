/*
 * Copyright (c) 2025 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.gametest;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import org.geysermc.geyser.gametest.tests.ComponentHashTestInstance;
import org.geysermc.geyser.gametest.tests.EnderDragonPartsTestInstance;
import org.geysermc.geyser.gametest.tests.EntityMetadataTest;
import org.geysermc.geyser.gametest.tests.GeyserHolderSetTestInstance;
import org.geysermc.geyser.gametest.tests.MinecraftVersionTestInstance;
import org.geysermc.geyser.gametest.tests.JavaPacketTranslatorExistenceTest;
import org.geysermc.geyser.gametest.tests.PlayerInventorySlotsTestInstance;
import org.geysermc.geyser.gametest.tests.RequiredComponentsForHashingTestInstance;
import org.geysermc.geyser.gametest.tests.ResolvableComponentLoadingTestInstance;

public interface GeyserGameTestTypes {
    Identifier COMPONENT_HASH = createKey("component_hash");
    SingletonTestType REQUIRED_COMPONENTS_FOR_HASHING = createSingleton("required_components_for_hashing", RequiredComponentsForHashingTestInstance::new);
    Identifier ENTITY_METADATA = createKey("entity_metadata");
    SingletonTestType ENDER_DRAGON_PARTS = createSingleton("ender_dragon_parts", EnderDragonPartsTestInstance::new);
    SingletonTestType MINECRAFT_VERSION = createSingleton("minecraft_version", MinecraftVersionTestInstance::new);
    SingletonTestType PLAYER_INVENTORY_SLOTS = createSingleton("player_inventory_slots", PlayerInventorySlotsTestInstance::new);
    Identifier RESOLVABLE_COMPONENTS = createKey("resolvable_components");
    Identifier PACKET_TRANSLATOR_EXISTENCE = createKey("java_packet_translator_existence");
    Identifier HOLDER_SET = createKey("holder_set");

    private static Identifier createKey(String name) {
        return Identifier.fromNamespaceAndPath("geyser", name);
    }

    private static SingletonTestType createSingleton(String name, SingletonTestType.Constructor constructor) {
        return new SingletonTestType(createKey(name), constructor);
    }

    private static void register(Identifier identifier, MapCodec<? extends GameTestInstance> codec) {
        Registry.register(BuiltInRegistries.TEST_INSTANCE_TYPE, identifier, codec);
    }

    private static void register(SingletonTestType type, MapCodec<? extends GameTestInstance> codec) {
        register(type.type, codec);
    }

    static void bootstrap() {
        register(COMPONENT_HASH, ComponentHashTestInstance.MAP_CODEC);
        register(REQUIRED_COMPONENTS_FOR_HASHING, RequiredComponentsForHashingTestInstance.MAP_CODEC);
        register(ENTITY_METADATA, EntityMetadataTest.MAP_CODEC);
        register(ENDER_DRAGON_PARTS, EnderDragonPartsTestInstance.MAP_CODEC);
        register(MINECRAFT_VERSION, MinecraftVersionTestInstance.MAP_CODEC);
        register(PLAYER_INVENTORY_SLOTS, PlayerInventorySlotsTestInstance.MAP_CODEC);
        register(RESOLVABLE_COMPONENTS, ResolvableComponentLoadingTestInstance.MAP_CODEC);
        register(PACKET_TRANSLATOR_EXISTENCE, JavaPacketTranslatorExistenceTest.MAP_CODEC);
        register(HOLDER_SET, GeyserHolderSetTestInstance.MAP_CODEC);
    }

    record SingletonTestType(Identifier type, Constructor constructor) {

        @FunctionalInterface
        interface Constructor {

            GameTestInstance create(HolderGetter<TestEnvironmentDefinition<?>> testEnvironments, boolean required);
        }
    }
}
