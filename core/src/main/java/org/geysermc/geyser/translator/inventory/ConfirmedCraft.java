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

package org.geysermc.geyser.translator.inventory;

import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequest;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequestSlotData;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.AutoCraftRecipeAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.ConsumeAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.CraftResultsDeprecatedAction;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.TransferItemStackRequestAction;
import org.cloudburstmc.protocol.bedrock.packet.ItemStackResponsePacket;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.Inventory;
import org.geysermc.geyser.inventory.click.Click;
import org.geysermc.geyser.inventory.click.ClickPlan;
import org.geysermc.geyser.inventory.recipe.GeyserRecipe;
import org.geysermc.geyser.inventory.recipe.GeyserShapedRecipe;
import org.geysermc.geyser.inventory.recipe.GeyserShapelessRecipe;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.item.hashing.DataComponentHashers;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.item.ItemTranslator;
import org.geysermc.geyser.util.InventoryUtils;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.CompositeSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.EmptySlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.ItemSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.ItemStackSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.SlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.TagSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.WithRemainderSlotDisplay;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClickPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundPlaceRecipePacket;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import static org.geysermc.geyser.translator.inventory.InventoryTranslator.acceptRequest;
import static org.geysermc.geyser.translator.inventory.InventoryTranslator.rejectRequest;

// Java recipe placement accepts one or maximum. Advance only on observed inventory changes.
public final class ConfirmedCraft<T extends Inventory> {
    private final GeyserSession session;
    private final T inventory;
    private final InventoryTranslator<T> translator;
    private final ItemStackRequest request;
    private final IntOpenHashSet affected = new IntOpenHashSet();
    private final List<Integer> cells = new ArrayList<>();
    private final ArrayDeque<Step> steps = new ArrayDeque<>();
    private final Stack[] expected;
    private final int[] owed;
    private final ArrayDeque<Step> output = new ArrayDeque<>();
    private GeyserRecipe<?> recipe;
    private List<ItemStackRequest> following = List.of();
    private boolean manualFill;
    private Stack product;
    private int amount;
    private Stack carried = EMPTY;
    private ScheduledFuture<?> timeout;
    private int waitingFor;
    static final Stack EMPTY = new Stack(0, 0);

    record Stack(int item, int amount) {
        static Stack of(GeyserItemStack item) {
            return item.isEmpty() ? EMPTY : new Stack(item.getJavaId(), item.getAmount());
        }

        Stack with(int count) {
            return count == 0 ? EMPTY : new Stack(item, count);
        }
    }

    record Step(int slot, Click button, Stack target, Stack cursor, Stack[] returns) {
        Step(int slot, Click button, Stack target, Stack cursor) {
            this(slot, button, target, cursor, null);
        }
    }

    record Destination(int slot, int count) { }

    private ConfirmedCraft(GeyserSession session, T inventory, InventoryTranslator<T> translator, ItemStackRequest request) {
        this.session = session;
        this.inventory = inventory;
        this.translator = translator;
        this.request = request;
        expected = new Stack[inventory.getSize()];
        owed = new int[expected.length];
        for (int i = 0; i < expected.length; i++) {
            expected[i] = Stack.of(inventory.getItem(i));
        }
    }

    static <T extends Inventory> boolean handle(GeyserSession session, T inventory, InventoryTranslator<T> translator, List<ItemStackRequest> requests) {
        var previous = session.getLastConfirmedCraft();
        var fresh = previous == null ? requests : requests.stream().filter(r -> !previous.contains(r)).toList();
        if (fresh.isEmpty()) {
            return true;
        }
        var active = session.getConfirmedCraft();
        if (active != null) {
            active.refuse(fresh);
            return true;
        }
        if ((translator.getGridSize() == 4 || translator.getGridSize() == 9)
                && start(session, inventory, translator, fresh, requests)) {
            return true;
        }
        if (fresh.size() == requests.size()) {
            return false;
        }
        translator.translateImmediate(session, inventory, fresh);
        return true;
    }

    // Only incoming packets go through replay detection. Continue a batch against fresh slot IDs.
    private static <T extends Inventory> boolean start(GeyserSession session, T inventory, InventoryTranslator<T> translator,
                                                       List<ItemStackRequest> requests, List<ItemStackRequest> incoming) {
        for (int i = 0; i < requests.size(); i++) {
            var request = requests.get(i);
            var actions = request.getActions();
            if (actions.length < 2 || !(actions[0] instanceof AutoCraftRecipeAction auto)
                    || !(actions[1] instanceof CraftResultsDeprecatedAction results)
                    || (results.getTimesCrafted() == 1 && auto.getNumberOfRequestedCrafts() <= 1)) {
                continue;
            }
            var recipe = session.getCraftingRecipes().get(auto.getRecipeNetworkId());
            if (recipe == null || !recipe.hasJavaId()) {
                continue;
            }
            var batch = incoming != null ? requests.stream().distinct().toList() : requests;
            int index = batch.indexOf(request);
            boolean accepted = index == 0 || translator.translateImmediate(session, inventory, batch.subList(0, index));
            var op = new ConfirmedCraft<>(session, inventory, translator, request);
            if (!accepted || auto.getNumberOfRequestedCrafts() != results.getTimesCrafted() || !op.prepare(recipe, results)) {
                op.refuse(batch.subList(index, batch.size()));
                return true;
            }
            if (incoming != null) {
                // A retransmission may contain old requests followed by a new one.
                session.setLastConfirmedCraft(List.copyOf(incoming));
            }
            op.following = batch.subList(index + 1, batch.size());
            session.setConfirmedCraft(op);
            if (op.manualFill) {
                op.waitingFor = -1;
                op.advance();
            } else {
                op.armTimeout();
                session.sendDownstreamGamePacket(new ServerboundPlaceRecipePacket(inventory.getJavaId(), recipe.id(), false));
            }
            return true;
        }
        return false;
    }

    private void refuse(List<ItemStackRequest> requests) {
        var response = new ItemStackResponsePacket();
        for (ItemStackRequest request : requests) {
            response.getEntries().add(rejectRequest(request, false));
        }
        session.sendUpstreamPacket(response);
        // Bedrock predicts the whole request. A busy rejection must not expose a partial Java grid.
        if (session.getConfirmedCraft() != null) {
            return;
        }
        refresh();
    }

    private void refresh() {
        if (session.getInventoryHolder() != null && session.getInventoryHolder().inventory() == inventory) {
            InventoryUtils.updateCursor(session);
            translator.updateInventory(session, inventory);
            inventory.resetNextStateId();
        } else if (session.getInventoryHolder() == null) {
            // A closed table shares its donor slots with the player's inventory.
            PlayerInventoryTranslator.updatePlayerContents(session, session.getPlayerInventory());
        }
    }

    private int slot(ItemStackRequestSlotData data) {
        if (data.getSlot() < 0 || data.getSlot() >= 36 || !switch (data.getContainerName().getContainer()) {
            case HOTBAR_AND_INVENTORY -> true;
            case HOTBAR -> data.getSlot() < 9;
            case INVENTORY -> data.getSlot() >= 9;
            default -> false;
        }) {
            return -1;
        }
        int slot = translator.bedrockSlotToJava(data);
        if (slot <= translator.getGridSize() || slot >= expected.length || !translator.checkNetId(session, inventory, data)
                || inventory.getItem(slot).hasNonBaseComponents()) {
            return -1;
        }
        affected.add(slot);
        return slot;
    }

    private boolean prepare(GeyserRecipe<?> recipe, CraftResultsDeprecatedAction results) {
        this.recipe = recipe;
        amount = results.getTimesCrafted();
        GeyserItemStack item = GeyserItemStack.from(session, recipe.result());
        if (amount < 2 || item.isEmpty() || item.hasNonBaseComponents() || amount > 64 || item.getAmount() > item.getMaxStackSize()
                || results.getResultItems().length != 1 || results.getResultItems()[0].getCount() != item.getAmount()
                || session.isCraftingGridHidden() || !session.getPlayerInventory().getCursor().isEmpty() || session.getInventoryHolder() == null
                || session.getInventoryHolder().inventory() != inventory) {
            return false;
        }
        int dim = translator.getGridSize() == 4 ? 2 : 3;
        var translated = ItemTranslator.translateToBedrock(session, item);
        var reported = results.getResultItems()[0];
        if (!translated.getDefinition().equals(reported.getDefinition()) || translated.getDamage() != reported.getDamage()) {
            return false;
        }
        for (int i = 0; i <= dim * dim; i++) {
            if (!inventory.getItem(i).isEmpty()) {
                return false;
            }
        }
        // Match Java's centered placement, which differs from Bedrock for narrow recipes.
        List<SlotDisplay> inputs;
        if (recipe instanceof GeyserShapedRecipe shaped && shaped.ingredients().size() == shaped.width() * shaped.height()
                && shaped.width() > 0 && shaped.width() <= dim
                && shaped.height() > 0 && shaped.height() <= dim) {
            inputs = shaped.ingredients();
            int start = 1 + (dim - shaped.width()) / 2 + dim * ((dim - shaped.height()) / 2);
            for (int i = 0; i < shaped.ingredients().size(); i++) {
                if (!(shaped.ingredients().get(i) instanceof EmptySlotDisplay)) {
                    cells.add(start + (i / shaped.width()) * dim + i % shaped.width());
                }
            }
        } else if (recipe instanceof GeyserShapelessRecipe shapeless && "crafting_table".equals(shapeless.tag())
                && shapeless.ingredients().size() <= dim * dim) {
            inputs = shapeless.ingredients();
            for (int i = 1; i <= shapeless.ingredients().size(); i++) {
                cells.add(i);
            }
        } else {
            return false;
        }
        var actions = request.getActions();
        int index = 2;
        if (cells.isEmpty()) {
            return false;
        }
        var inputsPerCraft = new DirectCraftPlan.Input[amount][cells.size()];
        manualFill = amount > item.getMaxStackSize() / item.getAmount();
        int ingredientCount = 0;
        for (var ingredient : inputs) {
            if (ingredient instanceof EmptySlotDisplay) {
                continue;
            }
            if (ingredientCount >= cells.size()) {
                return false;
            }
            int cell = cells.get(ingredientCount++);
            int needed = amount;
            while (needed > 0) {
                if (index >= actions.length || !(actions[index++] instanceof ConsumeAction take)
                        || take.getCount() <= 0 || take.getCount() > needed) {
                    return false;
                }
                int from = slot(take.getSource());
                if (from < 0 || owed[from] + take.getCount() > expected[from].amount) {
                    return false;
                }
                var input = inventory.getItem(from);
                if (!InventoryUtils.acceptsAsInput(session, ingredient, input)) {
                    return false;
                }
                var source = source(ingredient, input, from);
                if (source == null) {
                    return false;
                }
                manualFill |= source.remainder() != null || amount > input.getMaxStackSize()
                        || (needed != amount && expected[cell].item != input.getJavaId());
                for (int n = amount - needed; n < amount - needed + take.getCount(); n++) {
                    inputsPerCraft[n][ingredientCount - 1] = source;
                }
                owed[from] += take.getCount();
                needed -= take.getCount();
                expected[cell] = expected[from].with(1);
            }
        }
        if (ingredientCount != cells.size()) {
            return false;
        }
        manualFill = manualFill || !canPlaceFirstSet(inputs);
        product = Stack.of(item);
        int donors = affected.size();
        affected.addAll(cells);
        int remaining = item.getAmount() * amount;
        var destinations = new ArrayList<Destination>();
        var reserved = new IntOpenHashSet();
        for (int i = index; i < actions.length; i++) {
            if (!(actions[i] instanceof TransferItemStackRequestAction move)
                    || move.getSource().getContainerName().getContainer() != ContainerSlotType.CREATED_OUTPUT
                    || move.getSource().getSlot() != 50) {
                return false;
            }
            int to = slot(move.getDestination());
            int count = move.getCount();
            if (to < 0 || !reserved.add(to) || count <= 0 || count > remaining) {
                return false;
            }
            Stack before = expected[to].with(expected[to].amount - owed[to]);
            if ((before != EMPTY && before.item != item.getJavaId())
                    || count > item.getMaxStackSize() - before.amount) {
                return false;
            }
            manualFill |= count != Math.min(remaining, item.getMaxStackSize() - before.amount);
            remaining -= count;
            destinations.add(new Destination(to, count));
        }
        if (remaining != 0) {
            return false;
        }
        int budget;
        if (manualFill) {
            for (int cell : cells) {
                expected[cell] = EMPTY;
            }
            var plan = new DirectCraftPlan(inventory, expected, dim * dim, steps, affected);
            if (!plan.prepare(cells, inputsPerCraft, product, item.getMaxStackSize(), destinations, reserved)) {
                return false;
            }
            budget = steps.size();
        } else {
            expected[0] = product;
            for (int i = amount; i > 0; i--) {
                output.add(new Step(0, Click.LEFT, i > 1 ? product : EMPTY, product.with((amount - i + 1) * item.getAmount())));
            }
            remaining = item.getAmount() * amount;
            for (Destination target : destinations) {
                remaining -= target.count;
                int to = target.slot;
                int after = expected[to].amount - owed[to] + target.count;
                output.add(new Step(to, Click.LEFT, product.with(after), product.with(remaining)));
            }
            budget = output.size() + Math.max(8, (amount - 1) * cells.size() + 2 * donors);
        }
        if (budget > ClickPlan.MAX_CLICKS_PER_TICK) {
            return false;
        }
        for (int i = 0; i < budget; i++) {
            if (!session.takeInventoryClick()) {
                return false;
            }
        }
        return true;
    }

    private DirectCraftPlan.Input source(SlotDisplay match, GeyserItemStack input, int slot) {
        while (match instanceof CompositeSlotDisplay(List<SlotDisplay> choices)) {
            match = choices.stream().filter(choice -> InventoryUtils.acceptsAsInput(session, choice, input)).findFirst().orElse(null);
        }
        if (match instanceof WithRemainderSlotDisplay explicit) {
            var stack = GeyserItemStack.from(session, explicit.remainder());
            if (stack.isEmpty() || stack.hasNonBaseComponents() || stack.getAmount() != 1) {
                return null;
            }
            return new DirectCraftPlan.Input(slot, Stack.of(stack), stack.getMaxStackSize());
        }
        if (!(match instanceof ItemSlotDisplay || match instanceof ItemStackSlotDisplay || match instanceof TagSlotDisplay)) {
            return null;
        }
        // Vanilla also advertises these as plain tags without a crafting remainder.
        var item = input.asItem();
        if (item == Items.HONEY_BOTTLE || item == Items.DRAGON_BREATH || item == Items.WATER_BUCKET
                || item == Items.LAVA_BUCKET || item == Items.MILK_BUCKET) {
            if (input.getJavaId() != item.javaId()) {
                return null;
            }
            var container = item == Items.HONEY_BOTTLE || item == Items.DRAGON_BREATH ? Items.GLASS_BOTTLE : Items.BUCKET;
            return new DirectCraftPlan.Input(slot, new Stack(container.javaId(), 1), container.defaultMaxStackSize());
        }
        return new DirectCraftPlan.Input(slot, null, 0);
    }

    // Java draws from the hotbar first, then the main bag. Never authorize more than Bedrock offered.
    private boolean canPlaceFirstSet(List<SlotDisplay> inputs) {
        int[] used = new int[expected.length];
        int offset = translator.getGridSize() == 4 ? 0 : 1;
        int n = 0;
        for (var ingredient : inputs) {
            if (ingredient instanceof EmptySlotDisplay) {
                continue;
            }
            int cell = cells.get(n++);
            boolean found = false;
            for (int i = 0; i < 36; i++) {
                int slot = offset + (i < 9 ? i + 36 : i);
                if (expected[slot].amount == 0) {
                    continue;
                }
                if (expected[slot].item != expected[cell].item) {
                    // A recipe-book placement cannot name a particular variant.
                    if (InventoryUtils.acceptsAsInput(session, ingredient, inventory.getItem(slot))) {
                        return false;
                    }
                } else if (!found && used[slot] < expected[slot].amount) {
                    if (++used[slot] > owed[slot]) {
                        return false;
                    }
                    found = true;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    // Java chooses the first set. Spend only balances left by that placement.
    private boolean observePlacement() {
        int taken = 0;
        int donors = 0;
        int donor = -1;
        for (int slot = 0; slot < owed.length; slot++) {
            if (owed[slot] == 0) {
                continue;
            }
            Stack actual = Stack.of(inventory.getItem(slot));
            int debit = expected[slot].amount - actual.amount;
            if (debit < 0 || debit > owed[slot] || !actual.equals(expected[slot].with(actual.amount))) {
                return false;
            }
            taken += debit;
            donor = slot;
            donors++;
        }
        if (taken != cells.size()) {
            return false;
        }
        for (int slot = 0; slot < owed.length; slot++) {
            if (owed[slot] != 0) {
                Stack actual = Stack.of(inventory.getItem(slot));
                owed[slot] -= expected[slot].amount - actual.amount;
                expected[slot] = actual;
            }
        }
        if (donors == 1) {
            planFill(donor, expected[donor], amount);
        } else if (!fillFromDonors()) {
            cancel();
            return false;
        }
        steps.addAll(output);
        output.clear();
        return true;
    }

    private boolean fillFromDonors() {
        Stack[] grid = expected.clone();
        for (int from = 0; from < owed.length; from++) {
            int left = owed[from];
            if (left == 0) {
                continue;
            }
            Stack source = expected[from];
            int half = (source.amount + 1) / 2;
            int held = half >= left ? half : source.amount;
            steps.add(new Step(from, held == source.amount ? Click.LEFT : Click.RIGHT,
                    source.with(source.amount - held), source.with(held)));
            for (int cell : cells) {
                if (left == 0) {
                    break;
                }
                if (source.item != grid[cell].item || grid[cell].amount == amount) {
                    continue;
                }
                int move = Math.min(left, amount - grid[cell].amount);
                if (held - move < move && left == move) {
                    while (held > move) {
                        held--;
                        steps.add(new Step(from, Click.RIGHT, source.with(source.amount - held), source.with(held)));
                    }
                }
                left -= move;
                if (held == move) {
                    grid[cell] = source.with(grid[cell].amount + move);
                    held = 0;
                    steps.add(new Step(cell, Click.LEFT, grid[cell], EMPTY));
                } else {
                    for (int i = 0; i < move; i++) {
                        grid[cell] = source.with(grid[cell].amount + 1);
                        steps.add(new Step(cell, Click.RIGHT, grid[cell], source.with(--held)));
                    }
                }
            }
            if (left != 0) {
                return false;
            }
            if (held > 0) {
                steps.add(new Step(from, Click.LEFT, source.with(source.amount - owed[from]), EMPTY));
            }
        }
        return true;
    }

    private void planFill(int donor, Stack source, int amount) {
        int remaining = expected[donor].amount;
        int needed = cells.size() * (amount - 1);
        int half = (remaining + 1) / 2;
        boolean shortOne = cells.size() == 2 && amount > 2 && half == needed - 1;
        int held = half >= needed || shortOne ? half : remaining;
        steps.add(new Step(donor, held == remaining ? Click.LEFT : Click.RIGHT, source.with(remaining - held), source.with(held)));
        if (cells.size() == 2 && held - needed <= 1) {
            // One donor split between two equal cells. Leave one on the first cell from placement.
            if (held > needed) {
                steps.add(new Step(donor, Click.RIGHT, source.with(remaining - needed), source.with(needed)));
            }
            int first = cells.getFirst();
            int second = shortOne ? amount - 1 : amount;
            steps.add(new Step(first, Click.LEFT, source.with(amount + second - 1), EMPTY));
            steps.add(new Step(first, Click.RIGHT, source.with(amount - 1), source.with(second)));
            steps.add(new Step(first, Click.RIGHT, source.with(amount), source.with(second - 1)));
            steps.add(new Step(cells.getLast(), Click.LEFT, source.with(second), EMPTY));
            if (shortOne) {
                int rest = remaining - held;
                int pick = (rest + 1) / 2;
                steps.add(new Step(donor, Click.RIGHT, source.with(rest - pick), source.with(pick)));
                steps.add(new Step(cells.getLast(), Click.RIGHT, source.with(amount), source.with(pick - 1)));
                if (pick > 1) {
                    steps.add(new Step(donor, Click.LEFT, source.with(rest - 1), EMPTY));
                }
            }
            return;
        }
        for (int cell : cells) {
            if (held == amount - 1) {
                steps.add(new Step(cell, Click.LEFT, source.with(amount), EMPTY));
                return;
            }
            for (int i = 2; i <= amount; i++) {
                steps.add(new Step(cell, Click.RIGHT, source.with(i), source.with(--held)));
            }
        }
        if (held > 0) {
            steps.add(new Step(donor, Click.LEFT, source.with(remaining - needed), EMPTY));
        }
    }

    private void armTimeout() {
        if (timeout != null) {
            timeout.cancel(false);
        }
        timeout = session.scheduleInEventLoop(this::cancel, 5, TimeUnit.SECONDS);
    }

    // The table aliases player slots 9–44. An out-of-menu write cannot confirm a table click.
    public void playerWrite(int slot) {
        if (slot >= 9 && slot <= 44 && affected.contains(slot + (inventory == session.getPlayerInventory() ? 0 : 1))) {
            cancel();
        }
    }

    public void observeContent(Inventory changed) {
        if (changed != inventory) {
            cancel();
            return;
        }
        waitingFor = -1;
        advance();
    }

    public void observeSlot(Inventory changed, int slot) {
        if (session.getConfirmedCraft() != this) {
            return;
        }
        if (changed != inventory) {
            playerWrite(slot);
            return;
        }
        if (slot == waitingFor && expected[slot].equals(Stack.of(inventory.getItem(slot)))) {
            waitingFor = -1;
        }
        advance();
    }

    public void advance() {
        if (waitingFor >= 0 || session.getConfirmedCraft() != this) {
            return;
        }
        if (session.isClosed() || session.getInventoryHolder() == null || session.getInventoryHolder().inventory() != inventory) {
            retire();
            return;
        }
        var auto = (AutoCraftRecipeAction) request.getActions()[0];
        if (session.getCraftingRecipes().get(auto.getRecipeNetworkId()) != recipe) {
            cancel();
            return;
        }
        GeyserItemStack cursor = session.getPlayerInventory().getCursor();
        if (!carried.equals(Stack.of(cursor)) || cursor.hasNonBaseComponents()) {
            return;
        }
        for (int i = 0; i < expected.length; i++) {
            if (manualFill && i == 0 && !steps.isEmpty()) {
                // A partial pattern can display a different recipe. Verify the preview before taking it.
                if (steps.getFirst().slot == 0 && (!product.equals(Stack.of(inventory.getItem(0))) || inventory.getItem(0).hasNonBaseComponents())) {
                    return;
                }
                continue;
            }
            if (i > translator.getGridSize() && !affected.contains(i)) {
                continue;
            }
            GeyserItemStack actual = inventory.getItem(i);
            if (((output.isEmpty() || owed[i] == 0) && !expected[i].equals(Stack.of(actual)))
                    || ((i == 0 || affected.contains(i)) && actual.hasNonBaseComponents())) {
                return;
            }
        }
        if (!output.isEmpty() && !observePlacement()) {
            return;
        }
        if (steps.isEmpty()) {
            retire();
            session.completedCraft();
            var response = new ItemStackResponsePacket();
            response.getEntries().add(acceptRequest(request, translator.makeContainerEntries(session, inventory, affected)));
            session.sendUpstreamPacket(response);
            refresh();
            if (!following.isEmpty() && !start(session, inventory, translator, following, null)) {
                translator.translateImmediate(session, inventory, following);
            }
            return;
        }
        Step step = steps.remove();
        if (step.slot == 0) {
            for (int i = 0; i < cells.size(); i++) {
                int cell = cells.get(i);
                Stack old = expected[cell];
                expected[cell] = step.returns == null ? old.with(old.amount - 1) : step.returns[i];
            }
        }
        expected[step.slot] = step.target;
        carried = step.cursor;
        waitingFor = step.slot == 0 ? cells.getFirst() : step.slot;
        armTimeout();
        // Report the last observed cursor. No future step assumes the server accepted this click.
        session.sendDownstreamGamePacket(new ServerboundContainerClickPacket(inventory.getJavaId(), inventory.getStateId(),
                step.slot, step.button.actionType, step.button.action,
                DataComponentHashers.hashStack(session.javaRegistries(), cursor.getItemStack()), Int2ObjectMaps.emptyMap()));
    }

    private void retire() {
        if (timeout != null) {
            timeout.cancel(false);
        }
        if (session.getConfirmedCraft() == this) {
            session.setConfirmedCraft(null);
        }
    }

    public void cancel() {
        if (session.getConfirmedCraft() == this) {
            retire();
            if (!session.isClosed()) {
                var cancelled = new ArrayList<ItemStackRequest>();
                cancelled.add(request);
                cancelled.addAll(following);
                refuse(cancelled);
            }
        }
    }
}
