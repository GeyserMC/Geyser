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

package org.geysermc.geyser.registry.populator.conversion;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.geysermc.geyser.entity.BedrockEntityDefinition;
import org.geysermc.geyser.entity.EntityTypeDefinition;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.level.block.type.Block;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

// A variety of methods to help with re-mapping blocks and items to older versions.
public abstract class ConversionHelper implements BlockRemapper, JavaItemRemapper, EntityRemapper {
    public static final ConversionHelper NOOP = new ConversionHelper(null) {

        @Override
        public NbtMap remapBlock(NbtMap tag) {
            return tag;
        }

        @Override
        public Item remapItem(Item item) {
            return item;
        }

        @Override
        public boolean isJavaOnly(Item item) {
            return false;
        }

        @Override
        public BedrockEntityDefinition remapEntity(EntityTypeDefinition<?> entityType) {
            return entityType.defaultBedrockDefinition();
        }
    };

    private final @Nullable ConversionHelper parent;
    private final Map<String, String> blockMappings = new Object2ObjectOpenHashMap<>();
    private final List<CustomBlockMapper> customBlockMappers = new ObjectArrayList<>();
    private final Set<String> clearBlockStates = new ObjectOpenHashSet<>();

    private final Map<Item, Item> itemMappings = new Reference2ObjectOpenHashMap<>();
    private final Map<EntityTypeDefinition<?>, BedrockEntityDefinition> entityMappings = new Object2ObjectOpenHashMap<>();

    protected ConversionHelper(@Nullable ConversionHelper parent) {
        this.parent = parent;
        while (parent != null) {
            assert parent.parent != this : "Parent may not reference back to this helper";
            parent = parent.parent;
        }
    }

    @Override
    public NbtMap remapBlock(NbtMap tag) {
        if (parent != null) {
            tag = parent.remapBlock(tag);
        }

        String name = tag.getString("name");
        String replacement = blockMappings.getOrDefault(name, name);
        if (clearBlockStates.contains(tag.getString("name"))) {
            tag = ConversionHelper.withoutStates(replacement);
        } else {
            tag = ConversionHelper.withId(tag, replacement);
        }

        for (CustomBlockMapper custom : customBlockMappers) {
            if (custom.idPredicate.test(replacement)) {
                tag = custom.remapper.remapBlock(tag);
            }
        }

        return tag;
    }

    @Override
    public Item remapItem(Item item) {
        if (parent != null) {
            item = parent.remapItem(item);
        }
        return itemMappings.getOrDefault(item, item);
    }

    @Override
    public boolean isJavaOnly(Item item) {
        return itemMappings.containsKey(item) || (parent != null && parent.isJavaOnly(item));
    }

    @Override
    public BedrockEntityDefinition remapEntity(EntityTypeDefinition<?> entityType) {
        BedrockEntityDefinition mapped = entityMappings.get(entityType);
        if (mapped != null) {
            return mapped;
        } else if (parent != null) {
            return parent.remapEntity(entityType);
        }
        return entityType.defaultBedrockDefinition();
    }

    protected final void addBlock(Block newBlock, Block fallback) {
        addBlock(newBlock, fallback, false);
    }

    protected final void addBlock(Block newBlock, Block fallback, boolean clearBlockStates) {
        addBlock(newBlock.javaIdentifier().asString(), fallback.javaIdentifier().asString(), newBlock.asItem(), fallback.asItem(), clearBlockStates);
    }

    protected final void addBlock(String newBlock, String blockFallback, Item newItem, Item itemFallback, boolean clearStates) {
        addBlockOnly(newBlock, blockFallback, clearStates);
        // Explicit item mapping might've already been made
        if (!itemMappings.containsKey(newItem)) {
            addItem(newItem, itemFallback);
        }
    }

    protected final void addBlockOnly(String newBlock, String fallback) {
        addBlockOnly(newBlock, fallback, false);
    }

    protected final void addBlockOnly(String newBlock, String fallback, boolean clearStates) {
        assert !blockMappings.containsKey(newBlock) : "duplicate fallback registered for " + newBlock;
        blockMappings.put(newBlock, fallback);
        if (clearStates) {
            clearBlockStates.add(newBlock);
        }
    }

    protected final void addBlockCustom(String block, BlockRemapper remapper) {
        addBlockCustom(Predicate.isEqual(block), remapper);
    }

    protected final void addBlockCustom(Predicate<String> idPredicate, BlockRemapper remapper) {
        customBlockMappers.add(new CustomBlockMapper(idPredicate, remapper));
    }

    protected final void addItem(Item newItem, Item fallback) {
        assert !itemMappings.containsKey(newItem) : "duplicate fallback registered for " + newItem;
        itemMappings.put(newItem, fallback);
    }

    protected final void addEntity(EntityTypeDefinition<?> entityType, EntityTypeDefinition<?> replacement) {
        assert entityType != replacement : "replacement for an entity must be a different entity";
        addEntity(entityType, replacement.defaultBedrockDefinition());
    }

    protected final void addEntity(EntityTypeDefinition<?> entityType, BedrockEntityDefinition replacement) {
        assert !entityMappings.containsKey(entityType) : "duplicate entity mapping registered for " + entityType;
        entityMappings.put(entityType, replacement);
    }

    protected static NbtMap removeStates(NbtMap map, String firstState, String... otherStates) {
        NbtMapBuilder builder = map.toBuilder();
        NbtMapBuilder states = map.getCompound("states").toBuilder();
        states.remove(firstState);
        for (String otherState : otherStates) {
            states.remove(otherState);
        }
        builder.putCompound("states", states.build());
        return builder.build();
    }

    protected static NbtMap withId(NbtMap tag, String id) {
        NbtMapBuilder builder = tag.toBuilder();
        builder.replace("name", id);
        return builder.build();
    }

    private static NbtMap withoutStates(String id) {
        NbtMapBuilder tagBuilder = NbtMap.builder();
        tagBuilder.putString("name", id);
        tagBuilder.putCompound("states", NbtMap.EMPTY);
        return tagBuilder.build();
    }

    private record CustomBlockMapper(Predicate<String> idPredicate, BlockRemapper remapper) {}
}
