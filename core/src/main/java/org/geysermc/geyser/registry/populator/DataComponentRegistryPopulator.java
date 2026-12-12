/*
 * Copyright (c) 2024 GeyserMC. http://geysermc.org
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

import com.google.common.collect.ImmutableMap;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.GeyserResources;
import org.geysermc.geyser.item.components.resolvable.ResolvableComponent;
import org.geysermc.geyser.item.components.resolvable.ResolvableHolderComponent;
import org.geysermc.geyser.item.components.resolvable.ResolvableHolderReferenceComponent;
import org.geysermc.geyser.item.components.resolvable.ResolvableHolderSetComponent;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.registry.java.JavaRegistries;
import org.geysermc.geyser.util.MinecraftKey;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftTypes;
import org.geysermc.mcprotocollib.protocol.data.game.Holder;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponent;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentType;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponents;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.HolderSet;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads default item components for all Java items.
 */
public final class DataComponentRegistryPopulator {

    public static void load(GeyserResources resources) {
        List<DataComponents> defaultComponents;
        try (InputStream stream = resources.getResourceOrThrow("mappings/item_data_components.json")) {
            //noinspection deprecation - 1.16.5 breaks otherwise
            JsonElement rootElement = new JsonParser().parse(new InputStreamReader(stream));
            JsonArray jsonArray = rootElement.getAsJsonArray();

            defaultComponents = new ObjectArrayList<>(jsonArray.size());

            for (JsonElement element : jsonArray) {
                JsonObject entryObject = element.getAsJsonObject();
                JsonObject components = entryObject.getAsJsonObject("components");

                Map<DataComponentType<?>, DataComponent<?, ?>> map = new HashMap<>();

                for (Map.Entry<String, JsonElement> componentEntry : components.entrySet()) {
                    String encodedValue = componentEntry.getValue().getAsString();
                    byte[] bytes = Base64.getDecoder().decode(encodedValue);
                    ByteBuf buf = Unpooled.wrappedBuffer(bytes);
                    int varInt = MinecraftTypes.readVarInt(buf);
                    DataComponentType<?> dataComponentType = DataComponentTypes.from(varInt);
                    DataComponent<?, ?> dataComponent = dataComponentType.readDataComponent(buf);

                    map.put(dataComponentType, dataComponent);
                }

                defaultComponents.add(new DataComponents(ImmutableMap.copyOf(map)));
            }
        } catch (Exception e) {
            throw new AssertionError("Unable to load or parse components", e);
        }

        List<List<ResolvableComponent<?>>> resolvableComponents;
        try (InputStream stream = resources.getResourceOrThrow("mappings/resolvable_item_data_components.json")) {
            //noinspection deprecation
            JsonElement rootElement = new JsonParser().parse(new InputStreamReader(stream));
            JsonArray items = rootElement.getAsJsonObject().get("value").getAsJsonArray();

            resolvableComponents = new ObjectArrayList<>(items.size());

            for (JsonElement item : items) {
                JsonArray itemComponentArray = item.getAsJsonArray();
                List<ResolvableComponent<?>> itemComponents = new ObjectArrayList<>(itemComponentArray.size());
                for (JsonElement component : itemComponentArray) {
                    ResolvableComponent<?> parsed = parseComponent(component.getAsJsonObject());
                    if (parsed != null) {
                        itemComponents.add(parsed);
                    }
                }
                resolvableComponents.add(itemComponents);
            }
        } catch (Exception e) {
            throw new AssertionError("Unable to load or parse resolvable components", e);
        }

        Registries.DEFAULT_DATA_COMPONENTS.set(defaultComponents);
        Registries.RESOLVABLE_DEFAULT_DATA_COMPONENTS.set(resolvableComponents);
    }

    private static @Nullable ResolvableComponent<?> parseComponent(JsonObject object) {
        String type = object.get("type").getAsString();
        // Skip components that point at registries Geyser does not track, such as minecraft:dispense_behavior (added in 26.4).
        // Resolving them would fail and abort resolving every other item component.
        if (object.has("registry") && JavaRegistries.fromKey(MinecraftKey.key(object.get("registry").getAsString())) == null) {
            return null;
        }
        DataComponentType<?> component = DataComponentTypes.fromKey(MinecraftKey.key(object.get("component").getAsString()));
        return switch (type) {
            case "holder" -> {
                boolean allowsDirectOverNetwork = object.get("allows_direct_over_network").getAsBoolean();
                yield allowsDirectOverNetwork ? ResolvableHolderComponent.parse((DataComponentType<Holder<?>>) component, object)
                    : ResolvableHolderReferenceComponent.parse((DataComponentType<Integer>) component, object);
            }
            case "holder_set" -> ResolvableHolderSetComponent.parse((DataComponentType<HolderSet>) component, object);
            default -> throw new IllegalStateException("Don't know how to parse resolvable component of type " + type);
        };
    }
}
