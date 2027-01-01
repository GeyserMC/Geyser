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

package org.geysermc.geyser.registry.populator;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.item.GeyserCustomMappingData;
import org.geysermc.geyser.item.custom.GeyserCustomItemDefinition;
import org.geysermc.geyser.item.exception.InvalidItemComponentsException;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.registry.type.GeyserMappingItem;
import org.geysermc.geyser.scoreboard.network.util.GeyserMockContext;
import org.geysermc.mcprotocollib.protocol.data.game.entity.type.EntityType;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.TypedEntityData;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;

import java.util.HashMap;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

class CustomItemRegistryPopulatorTest {
    private static final int PROTOCOL_VERSION = 712;

    @Test
    void removedEntityDataRemovesTheVanillaEntityPlacer() {
        assertFalse(hasEntityPlacer(register(true, true)));
    }

    @Test
    void keptEntityDataKeepsTheVanillaEntityPlacer() {
        assertTrue(hasEntityPlacer(register(true, false)));
    }

    @Test
    void entityPlacersWithoutEntityDataAreUnaffected() {
        // Boats and minecarts place entities without an entity_data component. Removing nothing must not
        // drop their entity_placer component, which stops the client from placing the entity twice.
        assertTrue(hasEntityPlacer(register(false, false)));
    }

    private static boolean hasEntityPlacer(NbtMap componentData) {
        return componentData.getCompound("components").containsKey("minecraft:entity_placer");
    }

    private NbtMap register(boolean includeEntityData, boolean removeEntityData) {
        AtomicReference<NbtMap> registered = new AtomicReference<>();
        GeyserMockContext.mockContext(context -> {
            // The default stub only matches provider calls with two varargs; builders are requested without any.
            GeyserImpl geyser = context.mockOrSpy(GeyserImpl.class);
            doAnswer(InvocationOnMock::callRealMethod).when(geyser).provider(any(Class.class), any(Object[].class));

            DataComponents javaComponents = new DataComponents(new HashMap<>());
            javaComponents.put(DataComponentTypes.MAX_STACK_SIZE, 64);
            if (includeEntityData) {
                javaComponents.put(DataComponentTypes.ENTITY_DATA, new TypedEntityData<>(EntityType.PIG, NbtMap.EMPTY));
            }

            Item javaItem = new Item("test:test_item", Item.builder()
                .components(javaComponents)
                .resolvableComponents(List.of()));

            GeyserMappingItem vanillaMapping = new GeyserMappingItem("minecraft:piglin_spawn_egg", 0, null, null, true);

            GeyserCustomItemDefinition.Builder definition = new GeyserCustomItemDefinition.Builder(
                Identifier.of("test:custom_item"), Identifier.of("minecraft:piglin_spawn_egg"));
            if (removeEntityData) {
                definition.removeComponent(Identifier.of("minecraft:entity_data"));
            }

            try {
                GeyserCustomMappingData mappingData = CustomItemRegistryPopulator.registerCustomItem(
                    javaItem, vanillaMapping, definition.build(), 1, PROTOCOL_VERSION, false);
                registered.set(((SimpleItemDefinition) mappingData.itemDefinition()).getComponentData());
            } catch (InvalidItemComponentsException exception) {
                throw new AssertionError(exception);
            }
        });
        return registered.get();
    }
}
