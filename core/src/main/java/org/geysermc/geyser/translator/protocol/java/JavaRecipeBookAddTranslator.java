/*
 * Copyright (c) 2019-2026 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.translator.protocol.java;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntLinkedOpenHashSet;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.ShapedRecipeData;
import org.cloudburstmc.protocol.bedrock.data.inventory.crafting.recipe.ShapelessRecipeData;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.UnlockedRecipesPacket;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.inventory.recipe.GeyserRecipe;
import org.geysermc.geyser.inventory.recipe.GeyserShapedRecipe;
import org.geysermc.geyser.inventory.recipe.GeyserShapelessRecipe;
import org.geysermc.geyser.inventory.InventoryHolder;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.geyser.translator.inventory.SmithingInventoryTranslator;
import org.geysermc.geyser.translator.protocol.Translator;
import org.geysermc.geyser.translator.protocol.java.inventory.JavaContainerSetSlotTranslator;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.FurnaceRecipeDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.RecipeDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.RecipeDisplayEntry;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.ShapedCraftingRecipeDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.ShapelessCraftingRecipeDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.SmithingRecipeDisplay;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundRecipeBookAddPacket;

import java.util.ArrayList;
import java.util.List;

@Translator(packet = ClientboundRecipeBookAddPacket.class)
public class JavaRecipeBookAddTranslator extends PacketTranslator<ClientboundRecipeBookAddPacket> {

    @Override
    public void translate(GeyserSession session, ClientboundRecipeBookAddPacket packet) {
        int netId = session.getLastRecipeNetId().get();
        Int2ObjectMap<List<String>> javaToBedrockRecipeIds = session.getJavaToBedrockRecipeIds();
        Int2ObjectMap<GeyserRecipe> geyserRecipes = session.getCraftingRecipes();
        CraftingDataPacket craftingDataPacket = new CraftingDataPacket();

        UnlockedRecipesPacket recipesPacket = new UnlockedRecipesPacket();
        recipesPacket.setAction(packet.isReplace() ? UnlockedRecipesPacket.ActionType.INITIALLY_UNLOCKED : UnlockedRecipesPacket.ActionType.NEWLY_UNLOCKED);

        // A retained definition may be active, temporarily locked, or missing from a new book.
        IntLinkedOpenHashSet replacement = packet.isReplace() && !javaToBedrockRecipeIds.isEmpty() ? new IntLinkedOpenHashSet() : null;
        for (ClientboundRecipeBookAddPacket.Entry entry : packet.getEntries()) {
            RecipeDisplayEntry contents = entry.contents();
            if (replacement != null && !replacement.add(contents.id())) {
                continue;
            }
            List<String> known = javaToBedrockRecipeIds.get(contents.id());
            if (known != null) {
                if (known instanceof LockedRecipeIds locked) {
                    javaToBedrockRecipeIds.put(contents.id(), locked.unlocked());
                    recipesPacket.getUnlockedRecipes().addAll(locked);
                }
                continue;
            }

            RecipeDisplay display = contents.display();
            // Hacky fix: on 26.20 and above, the client crashes when there are no furnace recipes. Furnace recipes also have to be shapeless.
            // Before this fix, Geyser did not translate furnace recipes at all.
            // TODO rewrite this, but properly
            if (display instanceof FurnaceRecipeDisplay furnaceRecipe) {
                GeyserShapelessRecipe geyserRecipe = new GeyserShapelessRecipe(contents.id(), netId, furnaceRecipe, contents.category());

                List<ShapelessRecipeData> recipeData = geyserRecipe.asRecipeData(session);
                craftingDataPacket.getShapelessData().addAll(recipeData);

                List<String> bedrockRecipeIds = new ArrayList<>();
                for (int i = 0; i < recipeData.size(); i++) {
                    String recipeId = contents.id() + "_" + i;
                    recipesPacket.getUnlockedRecipes().add(recipeId);
                    bedrockRecipeIds.add(recipeId);
                    geyserRecipes.put(netId++, geyserRecipe);
                }
                javaToBedrockRecipeIds.put(contents.id(), List.copyOf(bedrockRecipeIds));
                continue;
            }

            switch (display) {
                case ShapedCraftingRecipeDisplay shapedRecipe -> {
                    GeyserShapedRecipe geyserRecipe = new GeyserShapedRecipe(contents.id(), netId, shapedRecipe);

                    List<ShapedRecipeData> recipeData = geyserRecipe.asRecipeData(session);
                    craftingDataPacket.getShapedData().addAll(recipeData);

                    List<String> bedrockRecipeIds = new ArrayList<>();
                    for (int i = 0; i < recipeData.size(); i++) {
                        String recipeId = contents.id() + "_" + i;
                        recipesPacket.getUnlockedRecipes().add(recipeId);
                        bedrockRecipeIds.add(recipeId);
                        geyserRecipes.put(netId++, geyserRecipe);
                    }
                    javaToBedrockRecipeIds.put(contents.id(), List.copyOf(bedrockRecipeIds));
                }
                case ShapelessCraftingRecipeDisplay shapelessRecipe -> {
                    GeyserShapelessRecipe geyserRecipe = new GeyserShapelessRecipe(contents.id(), netId, shapelessRecipe);

                    List<ShapelessRecipeData> recipeData = geyserRecipe.asRecipeData(session);
                    craftingDataPacket.getShapelessData().addAll(recipeData);

                    List<String> bedrockRecipeIds = new ArrayList<>();
                    for (int i = 0; i < recipeData.size(); i++) {
                        String recipeId = contents.id() + "_" + i;
                        recipesPacket.getUnlockedRecipes().add(recipeId);
                        bedrockRecipeIds.add(recipeId);
                        geyserRecipes.put(netId++, geyserRecipe);
                    }
                    javaToBedrockRecipeIds.put(contents.id(), List.copyOf(bedrockRecipeIds));
                }
                case SmithingRecipeDisplay smithingRecipe -> {
                    netId += session.getTrimRecipes().addSmithingRecipe(contents, smithingRecipe, netId).addToPacket(session, craftingDataPacket);
                    // Smithing recipes can't be locked on Bedrock; this only stops a repeated unlock from adding it twice
                    javaToBedrockRecipeIds.put(contents.id(), List.of());
                }
                default -> GeyserImpl.getInstance().getLogger().debug("Ignoring unknown recipe display type! " + entry);
            }
        }

        if (replacement != null) {
            int[] omitted = javaToBedrockRecipeIds.keySet().intStream().filter(id -> !replacement.contains(id)).toArray();
            JavaRecipeBookRemoveTranslator.remove(session, omitted);
            if (!recipesPacket.getUnlockedRecipes().isEmpty()) {
                // Include unchanged recipes in a replacement, even if only one definition was added.
                recipesPacket.getUnlockedRecipes().clear();
                for (int id : replacement) {
                    recipesPacket.getUnlockedRecipes().addAll(javaToBedrockRecipeIds.getOrDefault(id, List.of()));
                }
            }
        }

        if (!craftingDataPacket.getShapedData().isEmpty() || !craftingDataPacket.getShapelessData().isEmpty()
                || !craftingDataPacket.getSmithingTransformData().isEmpty() || !craftingDataPacket.getSmithingTrimData().isEmpty()) {
            session.sendUpstreamPacket(craftingDataPacket);
        }
        if (!recipesPacket.getUnlockedRecipes().isEmpty()) {
            // Sending an empty list here will crash the client as of 1.20.60
            session.sendUpstreamPacket(recipesPacket);
        }
        session.getLastRecipeNetId().set(netId);

        if (packet.isReplace() && session.getInventoryHolder() instanceof InventoryHolder<?> holder) {
            if (session.isCraftingGridHidden() && holder.translator().getGridSize() != -1) {
                for (int i = 1; i <= holder.translator().getGridSize(); i++) {
                    holder.updateSlot(i);
                }
            }
            // Recipes learned from a result aren't in the recipe book, so learn the open inventory's result again
            JavaContainerSetSlotTranslator.updateCraftingGrid(0, holder.inventory().getItem(0).getItemStack(), holder);
            if (holder.translator() instanceof SmithingInventoryTranslator) {
                JavaContainerSetSlotTranslator.updateSmithingTableOutput(SmithingInventoryTranslator.OUTPUT,
                    holder.inventory().getItem(SmithingInventoryTranslator.OUTPUT).getItemStack(), holder);
            }
        }
        session.setCraftingGridHidden(false);
    }
}
