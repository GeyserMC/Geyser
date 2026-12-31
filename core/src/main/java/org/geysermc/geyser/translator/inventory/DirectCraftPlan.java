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

import it.unimi.dsi.fastutil.ints.IntSet;
import org.geysermc.geyser.inventory.Inventory;
import org.geysermc.geyser.inventory.click.Click;
import org.geysermc.geyser.inventory.click.ClickPlan;
import org.geysermc.geyser.translator.inventory.ConfirmedCraft.Destination;
import org.geysermc.geyser.translator.inventory.ConfirmedCraft.Stack;
import org.geysermc.geyser.translator.inventory.ConfirmedCraft.Step;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;

import static org.geysermc.geyser.translator.inventory.ConfirmedCraft.EMPTY;

// Use the offered slots directly when recipe placement cannot preserve the requested stacks.
final class DirectCraftPlan {
    record Input(int slot, Stack remainder, int limit) { }

    private final Inventory inventory;
    private final Stack[] bag;
    private final int offset;
    private final ArrayDeque<Step> steps;
    private final IntSet affected;

    DirectCraftPlan(Inventory inventory, Stack[] initial, int gridSize, ArrayDeque<Step> steps, IntSet affected) {
        this.inventory = inventory;
        this.bag = initial.clone();
        this.offset = gridSize == 4 ? 0 : 1;
        this.steps = steps;
        this.affected = affected;
    }

    boolean prepare(List<Integer> cells, Input[][] batches, Stack product, int limit, List<Destination> targets, IntSet reserved) {
        int index = 0;
        int left = targets.getFirst().count();
        int[] staged = new int[targets.size()];
        for (int first = 0; first < batches.length; ) {
            Input[] inputs = batches[first];
            int count = 1;
            // One cursor load per group. A container must return to an empty grid cell.
            if (Arrays.stream(inputs).noneMatch(input -> input.remainder != null)) {
                while (count < limit / product.amount() && first + count < batches.length
                        && Arrays.equals(inputs, batches[first + count])) {
                    count++;
                }
            }
            first += count;
            Stack[] returns = new Stack[inputs.length];
            for (int i = 0; i < inputs.length; i++) {
                Input input = inputs[i];
                int from = input.slot();
                Stack held = bag[from];
                if (held.amount() < count) {
                    return false;
                }
                steps.add(new Step(from, Click.LEFT, EMPTY, held));
                bag[from] = held.with(held.amount() - count);
                if (bag[from].amount() == 0) {
                    steps.add(new Step(cells.get(i), Click.LEFT, held, EMPTY));
                } else {
                    for (int n = 1; n <= count; n++) {
                        steps.add(new Step(cells.get(i), Click.RIGHT, held.with(n), held.with(held.amount() - n)));
                    }
                    steps.add(new Step(from, Click.LEFT, bag[from], EMPTY));
                }
                returns[i] = input.remainder() == null ? EMPTY : input.remainder();
            }
            for (int n = 1; n <= count; n++) {
                Stack cursor = product.with(n * product.amount());
                steps.add(new Step(0, Click.LEFT, n == count ? EMPTY : product, cursor, n == count ? returns : null));
            }
            int held = count * product.amount();
            while (held > 0) {
                int target = targets.get(index).slot();
                // A later ingredient group may still need the requested output slot.
                if (staged[index] == 0 && bag[target].amount() > 0 && bag[target].item() != product.item()) {
                    int spare = roomFor(EMPTY, 0, reserved);
                    if (spare < 0) {
                        return false;
                    }
                    reserved.add(spare);
                    affected.add(spare);
                    staged[index] = spare;
                }
                int to = staged[index] == 0 ? target : staged[index];
                Stack existing = bag[to];
                int capacity = Math.min(held, limit - existing.amount());
                if (capacity <= 0) {
                    return false;
                }
                int moved = left >= capacity ? capacity : 1;
                held -= moved;
                left -= moved;
                bag[to] = product.with(existing.amount() + moved);
                steps.add(new Step(to, moved == capacity ? Click.LEFT : Click.RIGHT, bag[to], product.with(held)));
                if (left == 0 && ++index < targets.size()) {
                    left = targets.get(index).count();
                }
            }
            for (int i = 0; i < inputs.length; i++) {
                if (inputs[i].remainder() == null) {
                    continue;
                }
                int to = roomFor(returns[i], inputs[i].limit(), reserved);
                if (to < 0) {
                    return false;
                }
                affected.add(to);
                bag[to] = returns[i].with(bag[to].amount() + 1);
                steps.add(new Step(cells.get(i), Click.LEFT, EMPTY, returns[i]));
                steps.add(new Step(to, Click.LEFT, bag[to], EMPTY));
            }
            if (steps.size() > ClickPlan.MAX_CLICKS_PER_TICK) {
                return false;
            }
        }
        for (int i = 0; i < staged.length; i++) {
            int from = staged[i];
            if (from != 0) {
                int to = targets.get(i).slot();
                if (bag[to].amount() != 0) {
                    return false;
                }
                steps.add(new Step(from, Click.LEFT, EMPTY, bag[from]));
                steps.add(new Step(to, Click.LEFT, bag[from], EMPTY));
            }
        }
        return index == targets.size();
    }

    private int roomFor(Stack item, int limit, IntSet reserved) {
        int empty = -1;
        for (int i = 0; i < 36; i++) {
            int slot = offset + (i < 9 ? i + 36 : i);
            if (reserved.contains(slot) || inventory.getItem(slot).hasNonBaseComponents()) {
                continue;
            }
            if (bag[slot].item() == item.item() && bag[slot].amount() < limit) {
                return slot;
            }
            if (empty == -1 && bag[slot].amount() == 0) {
                empty = slot;
            }
        }
        return empty;
    }
}
