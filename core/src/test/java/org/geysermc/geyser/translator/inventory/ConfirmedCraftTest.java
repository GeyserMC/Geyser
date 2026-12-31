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

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerId;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerSlotType;
import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequest;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.ItemStackRequestSlotData;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.request.action.*;
import org.cloudburstmc.protocol.bedrock.data.inventory.itemstack.response.ItemStackResponseStatus;
import org.cloudburstmc.protocol.bedrock.packet.ItemStackResponsePacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventoryContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventorySlotPacket;
import org.geysermc.geyser.inventory.*;
import org.geysermc.geyser.GeyserBootstrap;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.inventory.recipe.GeyserRecipe;
import org.geysermc.geyser.inventory.recipe.GeyserShapedRecipe;
import org.geysermc.geyser.inventory.recipe.GeyserShapelessRecipe;
import org.geysermc.geyser.inventory.recipe.TrimRecipes;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.BundleCache;
import org.geysermc.geyser.session.cache.registry.JavaRegistryTagCache;
import org.geysermc.geyser.translator.protocol.java.JavaFinishConfigurationTranslator;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.translator.protocol.java.JavaRecipeBookAddTranslator;
import org.geysermc.geyser.translator.protocol.java.JavaUpdateRecipesTranslator;
import org.geysermc.geyser.translator.protocol.java.inventory.JavaContainerSetContentTranslator;
import org.geysermc.geyser.translator.protocol.java.inventory.JavaContainerSetSlotTranslator;
import org.geysermc.geyser.translator.protocol.java.inventory.JavaSetCursorItemTranslator;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.text.GeyserLocale;
import org.geysermc.geyser.translator.item.ItemTranslator;
import org.geysermc.geyser.util.MinecraftKey;
import org.geysermc.mcprotocollib.protocol.data.game.inventory.ClickItemAction;
import org.geysermc.mcprotocollib.protocol.data.game.item.ItemStack;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.CompositeSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.ItemSlotDisplay;
import org.geysermc.mcprotocollib.protocol.data.game.recipe.display.slot.ItemStackSlotDisplay;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundRecipeBookAddPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.ClientboundUpdateRecipesPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.clientbound.inventory.*;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClickPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundPlaceRecipePacket;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SuppressWarnings({"deprecation", "rawtypes", "unchecked"})
class ConfirmedCraftTest {
    private final ArrayDeque<String> sent = new ArrayDeque<>();
    private final ArrayDeque<ItemStackResponseStatus> replies = new ArrayDeque<>();
    private final GeyserItemStack[] slots = new GeyserItemStack[46];
    private GeyserItemStack carried;
    private int state;
    private int expectedReplyId = -49;
    private GeyserSession session;
    private Inventory inv;
    private InventoryTranslator translator;
    private ConfirmedCraft<?> pending;
    private ScheduledFuture<?> timer;
    private Runnable expire;
    private final ItemData sticks = ItemData.builder().definition(new SimpleItemDefinition("minecraft:stick", 323, false)).count(4).build();

    private static ItemStackRequestSlotData slot(ContainerSlotType type, int slot) {
        return new ItemStackRequestSlotData(type, slot, slot == 4 || slot == 6 || slot == 0 ? 37 : 0, new FullContainerName(type, null));
    }

    private static ItemStackRequest request(ItemData product, int from, int out) {
        var source = slot(ContainerSlotType.HOTBAR_AND_INVENTORY, from);
        var result = slot(ContainerSlotType.CREATED_OUTPUT, out);
        return new ItemStackRequest(-49, new ItemStackRequestAction[] {
                new AutoCraftRecipeAction(401, 16, List.of(), 16),
                new CraftResultsDeprecatedAction(new ItemData[]{product}, 16),
                new ConsumeAction(16, source), new ConsumeAction(16, source),
                new PlaceAction(56, result, slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 0)),
                new PlaceAction(8, result, slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 1))
        }, new String[0]);
    }

    private static GeyserItemStack item(ItemStack stack) {
        if (stack == null) {
            return GeyserItemStack.EMPTY;
        }
        var mock = mock(GeyserItemStack.class);
        when(mock.getJavaId()).thenReturn(stack.getId());
        when(mock.getAmount()).thenReturn(stack.getAmount());
        when(mock.getNetId()).thenReturn(37);
        when(mock.getMaxStackSize()).thenReturn(64);
        when(mock.getItemStack()).thenReturn(stack);
        return mock;
    }

    private void open(int menu) {
        assertNull(pending);
        session = mock(GeyserSession.class);
        var player = mock(PlayerInventory.class);
        when(session.getPlayerInventory()).thenReturn(player);
        inv = menu == 0 ? player : mock(Container.class);
        try (var locale = mockStatic(GeyserLocale.class)) {
            locale.when(() -> GeyserLocale.getLocaleStringLog(anyString())).thenAnswer(call -> call.getArgument(0));
            translator = spy((InventoryTranslator) (menu == 0 ? InventoryTranslator.PLAYER_INVENTORY_TRANSLATOR : new CraftingInventoryTranslator()));
            doNothing().when(translator).updateInventory(session, inv);
            doNothing().when(translator).updateSlot(eq(session), eq(inv), anyInt());
        }
        var holder = new InventoryHolder<>(session, inv, translator);
        doReturn(holder).when(session).getInventoryHolder();
        if (menu == 0) {
            doReturn(holder).when(session).getPlayerInventoryHolder();
        } else {
            when(player.getItem(anyInt())).thenAnswer(call -> {
                int index = call.getArgument(0);
                return index >= 9 && index <= 44 ? slots[index + 1] : GeyserItemStack.EMPTY;
            });
        }
        when(session.getBundleCache()).thenReturn(mock(BundleCache.class));
        when(inv.getSize()).thenReturn(46);
        when(inv.getJavaId()).thenReturn(menu);
        when(inv.getItem(anyInt())).thenAnswer(call -> slots[(int) call.getArgument(0)]);
        when(player.getCursor()).thenAnswer(call -> carried);
        when(inv.getStateId()).thenAnswer(call -> state);
        doAnswer(call -> { state = call.getArgument(0); return null; }).when(inv).setStateId(anyInt());
        doAnswer(call -> { carried = call.getArgument(0); return null; }).when(player).setCursor(any(), eq(session));
        doAnswer(call -> { slots[(int) call.getArgument(0)] = call.getArgument(1); return null; })
                .when(inv).setItem(anyInt(), any(), eq(session));
        when(session.getConfirmedCraft()).thenAnswer(call -> pending);
        doAnswer(call -> { pending = call.getArgument(0); return call.callRealMethod(); }).when(session).setConfirmedCraft(any());
        when(session.takeInventoryClick()).thenReturn(true);
        doAnswer(call -> {
            if (timer != null) {
                verify(timer).cancel(false);
            }
            expire = call.getArgument(0);
            timer = mock(ScheduledFuture.class);
            return timer;
        }).when(session).scheduleInEventLoop(any(Runnable.class), eq(5L), eq(TimeUnit.SECONDS));
        doAnswer(call -> {
            ByteBuf bytes = Unpooled.buffer();
            try {
                Object packet = call.getArgument(0);
                if (packet instanceof ServerboundPlaceRecipePacket place) {
                    place.serialize(bytes);
                } else {
                    ((ServerboundContainerClickPacket) packet).serialize(bytes);
                }
                sent.add(ByteBufUtil.hexDump(bytes));
            } finally {
                bytes.release();
            }
            return null;
        }).when(session).sendDownstreamGamePacket(any());
        doAnswer(call -> {
            if (call.getArgument(0) instanceof InventoryContentPacket) {
                assertNull(pending, "Bedrock received intermediate crafting contents");
                return null;
            }
            if (call.getArgument(0) instanceof InventorySlotPacket) {
                assertNull(pending, "Bedrock received an intermediate crafting slot or cursor");
                return null;
            }
            ItemStackResponsePacket reply = call.getArgument(0);
            assertEquals(1, reply.getEntries().size());
            assertEquals(expectedReplyId, reply.getEntries().getFirst().getRequestId());
            replies.add(reply.getEntries().getFirst().getResult());
            return null;
        }).when(session).sendUpstreamPacket(any());
    }

    private ItemStackRequest split(int first) {
        var source = slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 4);
        var other = slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 6);
        var actions = new java.util.ArrayList<ItemStackRequestAction>();
        var original = request(sticks, 4, 50).getActions();
        actions.add(original[0]);
        actions.add(original[1]);
        actions.add(new ConsumeAction(first, source));
        if (first < 16) {
            actions.add(new ConsumeAction(16 - first, other));
        }
        actions.add(new ConsumeAction(16, other));
        actions.add(original[4]);
        actions.add(original[5]);
        return new ItemStackRequest(-49, actions.toArray(ItemStackRequestAction[]::new), new String[0]);
    }

    private void request(int first) {
        var result = new ItemStackSlotDisplay(new ItemStack(1083, 4));
        var product = item(new ItemStack(1083, 4));
        var recipes = new Int2ObjectOpenHashMap<GeyserRecipe>();
        recipes.put(401, new GeyserShapedRecipe(1473, 401, 1, 2,
                List.of(new ItemSlotDisplay(75), new ItemSlotDisplay(75)), result));
        when(session.getCraftingRecipes()).thenReturn(recipes);
        try (var stacks = mockStatic(GeyserItemStack.class); var mapper = mockStatic(ItemTranslator.class)) {
            stacks.when(() -> GeyserItemStack.from(session, result)).thenReturn(product);
            mapper.when(() -> ItemTranslator.translateToBedrock(session, product)).thenReturn(sticks);
            int donor = inv.getJavaId() + 40;
            var actual = slots[donor];
            when(actual.getNetId()).thenReturn(38);
            reject(request(sticks, 4, 50));
            when(actual.getNetId()).thenReturn(37);
            var wrong = ItemData.builder().definition(new SimpleItemDefinition("minecraft:stone", 1, false)).count(4).build();
            reject(request(wrong, 4, 50));
            reject(request(sticks, 4, 49));
            slots[donor] = item(new ItemStack(1, 60));
            reject(request(sticks, 4, 50));
            slots[donor] = actual;
            when(actual.asItem()).thenReturn(Items.HONEY_BOTTLE);
            reject(request(sticks, 4, 50));
            when(actual.asItem()).thenReturn(null);
            var auto = first == 32 ? request(sticks, 4, 50) : split(first);
            if (first < 16) {
                reject(request(sticks, 4, 50));
            }
            translator.translateRequests(session, inv, List.of(auto));
            assertNotNull(pending);
            assertTrue(replies.isEmpty());
            assertEquals(1, sent.size());
        }
    }

    @Test
    void directFillUsesOnlyOfferedStacks() {
        mockContext(() -> {
            for (int menu = 0; menu <= 1; menu++) {
                var out = slot(ContainerSlotType.CREATED_OUTPUT, 50);
                var target = slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 0);
                var six = slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 6);
                var four = slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 4);
                directSticks(menu, request(sticks, 4, 50), 64, 76, 16, 32, 16, 16);
                directSticks(menu, new ItemStackRequest(-49, new ItemStackRequestAction[]{
                        new AutoCraftRecipeAction(401, 8, List.of(), 8),
                        new CraftResultsDeprecatedAction(new ItemData[]{sticks}, 8),
                        new ConsumeAction(8, six), new ConsumeAction(8, six), new PlaceAction(32, out, target)
                }, new String[0]), 32, 75, 16, 32, 0, 8);
                directSticks(menu, split(1), 2, 75, 31, 1, 0, 16);
                directSticks(menu, split(1), 2, 76, 31, 1, 0, 16);
                directSticks(menu, new ItemStackRequest(-49, new ItemStackRequestAction[]{
                        new AutoCraftRecipeAction(401, 17, List.of(), 17),
                        new CraftResultsDeprecatedAction(new ItemData[]{sticks}, 17),
                        new ConsumeAction(17, four), new ConsumeAction(17, four), new PlaceAction(56, out, target),
                        new PlaceAction(12, out, slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 1))
                }, new String[0]), 64, 75, 0, 30, 0, 17);
                directHoney(menu);
                directBuckets(menu);
                directSplit(menu);
                mixedIntoDonor(menu);
                for (boolean oneEmpty : List.of(false, true)) {
                    directIntoDonor(menu, oneEmpty);
                }
            }
        });
    }

    private static GeyserShapedRecipe stickRecipe() {
        var choice = new CompositeSlotDisplay(List.of(new ItemSlotDisplay(75), new ItemSlotDisplay(76)));
        var result = new ItemStackSlotDisplay(new ItemStack(1083, 4));
        return new GeyserShapedRecipe(1473, 401, 1, 2, List.of(choice, choice), result);
    }

    private void directSticks(int menu, ItemStackRequest request, int first, int type, int second, int left, int other, int crafts) {
        open(menu);
        java.util.Arrays.fill(slots, GeyserItemStack.EMPTY);
        carried = GeyserItemStack.EMPTY;
        slots[36 + menu] = item(new ItemStack(1083, 8));
        slots[40 + menu] = item(new ItemStack(75, first));
        slots[42 + menu] = stack(type, second);
        direct(request, stickRecipe(), sticks, 0, List.of(1 + menu, 3 + 2 * menu));
        assertSlot(40 + menu, 75, left);
        assertSlot(42 + menu, type, other);
        assertSlot(36 + menu, 1083, Math.min(64, 8 + 4 * crafts));
        assertSlot(37 + menu, 1083, Math.max(0, 4 * crafts - 56));
    }

    private ItemStackRequest twoCrafts(int id, int destination) {
        var four = slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 4);
        return new ItemStackRequest(id, new ItemStackRequestAction[]{
                new AutoCraftRecipeAction(401, 2, List.of(), 2),
                new CraftResultsDeprecatedAction(new ItemData[]{sticks}, 2),
                new ConsumeAction(2, four), new ConsumeAction(2, four),
                new PlaceAction(8, slot(ContainerSlotType.CREATED_OUTPUT, 50), slot(ContainerSlotType.HOTBAR_AND_INVENTORY, destination))
        }, new String[0]);
    }

    private void directIntoDonor(int menu, boolean oneEmpty) {
        open(menu);
        java.util.Arrays.fill(slots, GeyserItemStack.EMPTY);
        java.util.Arrays.fill(slots, 9 + menu, 45 + menu, stack(1, 64));
        if (oneEmpty) {
            slots[37 + menu] = GeyserItemStack.EMPTY;
        }
        carried = GeyserItemStack.EMPTY;
        slots[40 + menu] = stack(75, 4);
        slots[42 + menu] = stack(76, 16);
        direct(twoCrafts(-49, 4), stickRecipe(), sticks, 0, List.of(1 + menu, 3 + 2 * menu));
        assertSlot(40 + menu, 1083, 8);
        assertSlot(42 + menu, 76, 16);
    }

    private void directSplit(int menu) {
        open(menu);
        java.util.Arrays.fill(slots, GeyserItemStack.EMPTY);
        carried = GeyserItemStack.EMPTY;
        slots[36 + menu] = stack(1083, 8);
        slots[40 + menu] = stack(75, 4);
        var four = slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 4);
        var out = slot(ContainerSlotType.CREATED_OUTPUT, 50);
        var request = new ItemStackRequest(-49, new ItemStackRequestAction[]{
                new AutoCraftRecipeAction(401, 2, List.of(), 2),
                new CraftResultsDeprecatedAction(new ItemData[]{sticks}, 2),
                new ConsumeAction(2, four), new ConsumeAction(2, four),
                new PlaceAction(3, out, slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 0)),
                new PlaceAction(5, out, slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 1))
        }, new String[0]);
        direct(request, stickRecipe(), sticks, 0, List.of(1 + menu, 3 + 2 * menu));
        assertSlot(40 + menu, 75, 0);
        assertSlot(36 + menu, 1083, 11);
        assertSlot(37 + menu, 1083, 5);
    }

    private void mixedIntoDonor(int menu) {
        open(menu);
        java.util.Arrays.fill(slots, GeyserItemStack.EMPTY);
        java.util.Arrays.fill(slots, 9 + menu, 45 + menu, stack(1, 64));
        carried = GeyserItemStack.EMPTY;
        slots[37 + menu] = GeyserItemStack.EMPTY;
        slots[40 + menu] = stack(75, 1);
        slots[42 + menu] = stack(76, 3);
        var four = slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 4);
        var six = slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 6);
        // The second set still needs two planks from the destination after the first pickup.
        var request = new ItemStackRequest(-49, new ItemStackRequestAction[]{
                new AutoCraftRecipeAction(401, 2, List.of(), 2),
                new CraftResultsDeprecatedAction(new ItemData[]{sticks}, 2),
                new ConsumeAction(1, four), new ConsumeAction(1, six), new ConsumeAction(2, six),
                new PlaceAction(8, slot(ContainerSlotType.CREATED_OUTPUT, 50), six)
        }, new String[0]);
        direct(request, stickRecipe(), sticks, 0, List.of(1 + menu, 3 + 2 * menu), 37 + menu);
        assertSlot(37 + menu, 0, 0);
        assertSlot(40 + menu, 75, 0);
        assertSlot(42 + menu, 1083, 8);
    }

    @Test
    void confirmedBatchIsAppliedOnceInOrder() {
        mockContext(() -> {
            for (int menu = 0; menu <= 1; menu++) {
                open(menu);
                java.util.Arrays.fill(slots, GeyserItemStack.EMPTY);
                carried = GeyserItemStack.EMPTY;
                slots[36 + menu] = stack(1083, 8);
                slots[40 + menu] = stack(75, 32);
                slots[42 + menu] = stack(76, 16);
                var cells = List.of(1 + menu, 3 + 2 * menu);
                var recipe = stickRecipe();
                var recipes = new Int2ObjectOpenHashMap<GeyserRecipe>();
                recipes.put(401, recipe);
                when(session.getCraftingRecipes()).thenReturn(recipes);
                doCallRealMethod().when(session).getLastConfirmedCraft();
                doCallRealMethod().when(session).setLastConfirmedCraft(any());
                var ids = new java.util.ArrayList<Integer>();
                doAnswer(call -> {
                    var packet = call.getArgument(0, ItemStackResponsePacket.class);
                    for (var entry : packet.getEntries()) {
                        ids.add(entry.getRequestId());
                        replies.add(entry.getResult());
                    }
                    return null;
                }).when(session).sendUpstreamPacket(isA(ItemStackResponsePacket.class));
                var product = stack(1083, 4);
                try (var stacks = mockStatic(GeyserItemStack.class); var mapper = mockStatic(ItemTranslator.class)) {
                    stacks.when(() -> GeyserItemStack.from(session, recipe.result())).thenReturn(product);
                    mapper.when(() -> ItemTranslator.translateToBedrock(session, product)).thenReturn(sticks);
                    var a = twoCrafts(-49, 0);
                    var b = twoCrafts(-51, 0);
                    var batch = List.of(a, b);
                    translator.translateRequests(session, inv, batch);
                    for (var current : batch) {
                        var active = pending;
                        translator.translateRequests(session, inv, List.of(twoCrafts(-49, 0), twoCrafts(-51, 0)));
                        assertSame(active, pending);
                        applyClicks(current, product, 0, cells);
                        assertEquals(current.getRequestId(), ids.getLast().intValue());
                    }
                    translator.translateRequests(session, inv, batch);
                    assertNull(pending);
                    assertTrue(sent.isEmpty() && replies.isEmpty());
                    assertEquals(List.of(-49, -51), ids);
                    assertSlot(40 + menu, 75, 24);
                    assertSlot(36 + menu, 1083, 24);

                    var c = twoCrafts(-53, 0);
                    translator.translateRequests(session, inv, List.of(a, b, c));
                    var active = pending;
                    assertNotNull(active);
                    var replay = List.of(twoCrafts(-49, 0), twoCrafts(-51, 0), twoCrafts(-53, 0));
                    translator.translateRequests(session, inv, replay);
                    assertSame(active, pending);
                    assertEquals(1, sent.size());
                    assertTrue(replies.isEmpty());
                    assertEquals(List.of(-49, -51), ids);
                    applyClicks(c, product, 0, cells);
                    translator.translateRequests(session, inv, replay);
                    assertNull(pending);
                    assertTrue(sent.isEmpty() && replies.isEmpty());
                    assertEquals(List.of(-49, -51, -53), ids);
                    assertSlot(40 + menu, 75, 20);
                    assertSlot(36 + menu, 1083, 32);
                    var d = twoCrafts(-55, 0);
                    translator.translateRequests(session, inv, List.of(d, twoCrafts(-55, 0)));
                    applyClicks(d, product, 0, cells);
                    assertNull(pending);
                    assertEquals(List.of(-49, -51, -53, -55), ids);
                    assertSlot(40 + menu, 75, 16);
                    assertSlot(36 + menu, 1083, 40);

                    var interrupted = List.of(twoCrafts(-57, 0), twoCrafts(-59, 0));
                    translator.translateRequests(session, inv, interrupted);
                    assertNotNull(pending);
                    assertEquals(1, sent.size());
                    sent.remove();
                    expire.run();
                    assertNull(pending);
                    assertEquals(List.of(-49, -51, -53, -55, -57, -59), ids);
                    assertEquals(List.of(ItemStackResponseStatus.ERROR, ItemStackResponseStatus.ERROR), List.copyOf(replies));
                    replies.clear();
                    assertTrue(sent.isEmpty());
                    assertSlot(42 + menu, 76, 16);
                    assertSlot(40 + menu, 75, 16);
                    assertSlot(36 + menu, 1083, 40);
                }
            }
        });
    }

    private void directHoney(int menu) {
        open(menu);
        java.util.Arrays.fill(slots, GeyserItemStack.EMPTY);
        carried = GeyserItemStack.EMPTY;
        int honey = Items.HONEY_BOTTLE.javaId();
        int sugar = Items.SUGAR.javaId();
        int bottle = Items.GLASS_BOTTLE.javaId();
        slots[36 + menu] = stack(sugar, 58);
        slots[37 + menu] = stack(bottle, 62);
        slots[40 + menu] = stack(honey, 16);
        when(slots[40 + menu].asItem()).thenReturn(Items.HONEY_BOTTLE);
        when(slots[40 + menu].getMaxStackSize()).thenReturn(16);
        var result = new ItemStackSlotDisplay(new ItemStack(sugar, 3));
        var recipe = new GeyserShapelessRecipe(1514, 401, List.of(new ItemSlotDisplay(honey)), result, "crafting_table");
        var product = ItemData.builder().definition(new SimpleItemDefinition("minecraft:sugar", 353, false)).count(3).build();
        var request = new ItemStackRequest(-49, new ItemStackRequestAction[]{
                new AutoCraftRecipeAction(401, 2, List.of(), 2),
                new CraftResultsDeprecatedAction(new ItemData[]{product}, 2),
                new ConsumeAction(2, slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 4)),
                new PlaceAction(6, slot(ContainerSlotType.CREATED_OUTPUT, 50), slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 0))
        }, new String[0]);
        direct(request, recipe, product, bottle, List.of(1));
        assertSlot(40 + menu, honey, 14);
        assertSlot(36 + menu, sugar, 64);
        assertSlot(37 + menu, bottle, 64);
    }

    private void directBuckets(int menu) {
        // A synthetic plain ingredient display isolates the container return from the recipe shape.
        for (var filled : List.of(Items.WATER_BUCKET, Items.LAVA_BUCKET, Items.MILK_BUCKET)) {
            open(menu);
            java.util.Arrays.fill(slots, GeyserItemStack.EMPTY);
            carried = GeyserItemStack.EMPTY;
            int bucket = Items.BUCKET.javaId();
            int stone = Items.STONE.javaId();
            slots[36 + menu] = stack(stone, 62);
            slots[37 + menu] = stack(bucket, 14);
            when(slots[37 + menu].getMaxStackSize()).thenReturn(16);
            for (int source : List.of(40 + menu, 42 + menu)) {
                slots[source] = stack(filled.javaId(), 1);
                when(slots[source].asItem()).thenReturn(filled);
                when(slots[source].getMaxStackSize()).thenReturn(1);
            }
            var recipe = new GeyserShapelessRecipe(1515, 401, List.of(new ItemSlotDisplay(filled.javaId())),
                    new ItemStackSlotDisplay(new ItemStack(stone, 1)), "crafting_table");
            var product = ItemData.builder().definition(new SimpleItemDefinition("minecraft:stone", 1, false)).count(1).build();
            var request = new ItemStackRequest(-49, new ItemStackRequestAction[]{
                    new AutoCraftRecipeAction(401, 2, List.of(), 2),
                    new CraftResultsDeprecatedAction(new ItemData[]{product}, 2),
                    new ConsumeAction(1, slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 4)),
                    new ConsumeAction(1, slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 6)),
                    new PlaceAction(2, slot(ContainerSlotType.CREATED_OUTPUT, 50), slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 0))
            }, new String[0]);
            direct(request, recipe, product, bucket, List.of(1));
            assertSlot(40 + menu, filled.javaId(), 0);
            assertSlot(42 + menu, filled.javaId(), 0);
            assertSlot(36 + menu, stone, 64);
            assertSlot(37 + menu, bucket, 16);
        }
    }

    private static GeyserItemStack stack(int id, int count) {
        assertTrue(count >= 0 && count <= 64);
        return count == 0 ? GeyserItemStack.EMPTY : item(new ItemStack(id, count));
    }

    private void assertSlot(int slot, int id, int amount) {
        assertEquals(amount, slots[slot].getAmount(), "slot " + slot);
        assertEquals(amount == 0 ? 0 : id, slots[slot].getJavaId(), "slot " + slot);
    }

    private void direct(ItemStackRequest request, GeyserRecipe<?> recipe, ItemData data, int remainder, List<Integer> cells, int... scratch) {
        var recipes = new Int2ObjectOpenHashMap<GeyserRecipe>();
        recipes.put(401, recipe);
        when(session.getCraftingRecipes()).thenReturn(recipes);
        if (!(recipe.result() instanceof ItemStackSlotDisplay(ItemStack result))) {
            throw new AssertionError(recipe.result());
        }
        var product = item(result);
        var before = slots.clone();
        try (var stacks = mockStatic(GeyserItemStack.class); var mapper = mockStatic(ItemTranslator.class)) {
            stacks.when(() -> GeyserItemStack.from(session, recipe.result())).thenReturn(product);
            mapper.when(() -> ItemTranslator.translateToBedrock(session, product)).thenReturn(data);
            if (remainder == Items.GLASS_BOTTLE.javaId()) {
                int menu = inv.getJavaId();
                var full = stack(1, 64);
                for (int i = 9 + menu; i < 45 + menu; i++) {
                    if (slots[i].isEmpty()) {
                        slots[i] = full;
                    }
                }
                // Enough room for all six sugar, but only one returned bottle.
                slots[37 + menu] = stack(remainder, 63);
                reject(request);
                System.arraycopy(before, 0, slots, 0, slots.length);
            }
            translator.translateRequests(session, inv, List.of(request));
        }
        applyClicks(request, product, remainder, cells, scratch);
        assertNull(pending);
        assertTrue(sent.isEmpty());
    }

    private void applyClicks(ItemStackRequest request, GeyserItemStack product, int remainder, List<Integer> cells, int... scratch) {
        assertNotNull(pending);
        var current = pending;
        var before = slots.clone();
        var permitted = new java.util.HashSet<>(cells);
        for (int slot : scratch) {
            permitted.add(slot);
        }
        var inputs = new java.util.ArrayList<Integer>();
        permitted.add(0);
        for (var action : request.getActions()) {
            if (action instanceof ConsumeAction take) {
                int source = translator.bedrockSlotToJava(take.getSource());
                permitted.add(source);
                inputs.addAll(java.util.Collections.nCopies(take.getCount(), slots[source].getJavaId()));
            } else if (action instanceof PlaceAction place) {
                permitted.add(translator.bedrockSlotToJava(place.getDestination()));
            }
        }
        if (remainder != 0) {
            permitted.add(37 + inv.getJavaId());
        }
        int crafts = ((AutoCraftRecipeAction) request.getActions()[0]).getNumberOfRequestedCrafts();
        int completed = 0;
        // Apply only the Java clicks actually sent. Each snapshot must unlock at most one more click.
        for (int i = 0; pending == current; i++) {
            assertTrue(i < 256);
            assertTrue(replies.isEmpty());
            assertEquals(1, sent.size());
            ByteBuf buf = Unpooled.wrappedBuffer(ByteBufUtil.decodeHexDump(sent.remove()));
            try {
                var click = new ServerboundContainerClickPacket(buf);
                assertFalse(buf.isReadable());
                int index = click.getSlot();
                assertTrue(permitted.contains(index), "click on unauthorized slot " + index);
                boolean right = assertInstanceOf(ClickItemAction.class, click.getParam()) == ClickItemAction.RIGHT_CLICK;
                var target = slots[index];
                if (index == 0) {
                    assertFalse(right);
                    assertSame(product, target);
                    assertTrue(carried.isEmpty() || carried.getJavaId() == product.getJavaId());
                    carried = stack(product.getJavaId(), carried.getAmount() + product.getAmount());
                    for (int j = 0; j < cells.size(); j++) {
                        int cell = cells.get(j);
                        int input = inputs.get(j * crafts + completed);
                        assertEquals(input, slots[cell].getJavaId());
                        int count = slots[cell].getAmount();
                        if (remainder != 0) {
                            assertEquals(1, count);
                        }
                        slots[cell] = remainder == 0 ? stack(input, count - 1) : stack(remainder, 1);
                    }
                    completed++;
                } else if (carried.isEmpty()) {
                    assertFalse(target.isEmpty());
                    int take = right ? (target.getAmount() + 1) / 2 : target.getAmount();
                    carried = stack(target.getJavaId(), take);
                    slots[index] = stack(target.getJavaId(), target.getAmount() - take);
                } else {
                    assertTrue(target.isEmpty() || target.getJavaId() == carried.getJavaId());
                    int put = right ? 1 : Math.min(carried.getAmount(), 64 - target.getAmount());
                    slots[index] = stack(carried.getJavaId(), target.getAmount() + put);
                    carried = stack(carried.getJavaId(), carried.getAmount() - put);
                }
            } finally {
                buf.release();
            }
            slots[0] = cells.stream().allMatch(c -> inputs.contains(slots[c].getJavaId())) ? product : GeyserItemStack.EMPTY;
            state++;
            pending.observeContent(inv);
        }
        assertEquals(crafts, completed);
        assertEquals(ItemStackResponseStatus.OK, replies.remove());
        assertTrue(replies.isEmpty() && carried.isEmpty());
        for (int i = 0; i < slots.length; i++) {
            if (i <= translator.getGridSize()) {
                assertTrue(slots[i].isEmpty());
            } else if (!permitted.contains(i)) {
                assertSame(before[i], slots[i]);
            }
        }
    }

    private void reject(ItemStackRequest request) {
        clearInvocations(translator);
        translator.translateRequests(session, inv, List.of(request));
        verify(translator).updateInventory(session, inv);
        assertEquals(ItemStackResponseStatus.ERROR, replies.remove());
        assertNull(pending);
        assertTrue(sent.isEmpty());
    }

    private void receive(String type, ByteBuf buf) {
        clearInvocations(translator);
        try (var stacks = mockStatic(GeyserItemStack.class)) {
            stacks.when(() -> GeyserItemStack.from(eq(session), nullable(ItemStack.class))).thenAnswer(call -> item(call.getArgument(1)));
            switch (type) {
                case "container_set_content" -> new JavaContainerSetContentTranslator().translate(session, new ClientboundContainerSetContentPacket(buf));
                case "container_set_slot" -> new JavaContainerSetSlotTranslator().translate(session, new ClientboundContainerSetSlotPacket(buf));
                case "set_cursor_item" -> new JavaSetCursorItemTranslator().translate(session, new ClientboundSetCursorItemPacket(buf));
                default -> fail(type);
            }
        }
        assertFalse(buf.isReadable());
        if (pending != null) {
            verify(translator, never()).updateInventory(session, inv);
            verify(translator, never()).updateSlot(eq(session), eq(inv), anyInt());
        }
    }

    private void interruptTable(int menu, int length) {
        request(32);
        sent.remove();
        clearInvocations(translator);
        var player = session.getPlayerInventory();
        var personal = mock(PlayerInventoryTranslator.class);
        doReturn(new InventoryHolder<>(session, player, personal)).when(session).getPlayerInventoryHolder();
        when(player.getSize()).thenReturn(46);
        doReturn(GeyserImpl.getInstance()).when(session).getGeyser();
        var content = mock(ClientboundContainerSetContentPacket.class);
        when(content.getContainerId()).thenReturn(menu);
        var items = new ItemStack[length];
        for (int i = 0; i < 46; i++) {
            items[i] = slots[i].getItemStack();
        }
        when(content.getItems()).thenReturn(items);
        try (var stacks = mockStatic(GeyserItemStack.class)) {
            stacks.when(() -> GeyserItemStack.from(eq(session), nullable(ItemStack.class))).thenAnswer(call -> item(call.getArgument(1)));
            new JavaContainerSetContentTranslator().translate(session, content);
        }
        assertNull(pending);
        assertEquals(ItemStackResponseStatus.ERROR, replies.remove());
        assertTrue(sent.isEmpty());
        verify(translator).updateInventory(session, inv);
        verify(personal, times(menu == 0 ? 1 : 0)).updateInventory(session, player);
    }

    private void replayDuringCraft() {
        var original = pending;
        var duplicate = request(sticks, 4, 50);
        assertEquals(List.of(duplicate), session.getLastConfirmedCraft());
        translator.translateRequests(session, inv, List.of(duplicate));
        assertTrue(replies.isEmpty());
        var other = new ItemStackRequest(-51, new ItemStackRequestAction[]{
                new PlaceAction(1, slot(ContainerSlotType.CURSOR, 0), slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 1))
        }, new String[0]);
        expectedReplyId = -51;
        translator.translateRequests(session, inv, List.of(duplicate, other));
        assertEquals(ItemStackResponseStatus.ERROR, replies.remove());
        expectedReplyId = -49;
        assertTrue(replies.isEmpty());
        assertSame(original, pending);
        assertEquals(1, sent.size());
    }

    private void replayAfterCraft() {
        translator.translateRequests(session, inv, List.of(request(sticks, 4, 50)));
        assertTrue(replies.isEmpty());
        assertTrue(sent.isEmpty());
        assertNull(pending);
        var manual = new ItemStackRequest(-49, new ItemStackRequestAction[]{
                new PlaceAction(1, slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 0), slot(ContainerSlotType.CURSOR, 0))
        }, new String[0]);
        assertFalse(ConfirmedCraft.handle(session, inv, translator, List.of(manual)));
        var changed = request(sticks, 4, 50);
        changed.getActions()[0] = new AutoCraftRecipeAction(999, 16, List.of(), 16);
        assertFalse(ConfirmedCraft.handle(session, inv, translator, List.of(changed)));
        doCallRealMethod().when(session).setInventoryHolder(any());
        session.setInventoryHolder(session.getInventoryHolder());
        assertNull(session.getLastConfirmedCraft());
    }

    private void reloadDuringCraft(int menu, boolean reconfigure) {
        open(menu);
        java.util.Arrays.fill(slots, GeyserItemStack.EMPTY);
        carried = GeyserItemStack.EMPTY;
        slots[36 + menu] = item(new ItemStack(1083, 8));
        slots[40 + menu] = item(new ItemStack(75, 16));
        slots[42 + menu] = item(new ItemStack(75, 16));
        request(16);
        assertEquals(menu == 0 ? "00c10b00" : "01c10b00", sent.remove());
        slots[0] = item(new ItemStack(1083, 4));
        slots[1 + menu] = item(new ItemStack(75, 1));
        slots[3 + 2 * menu] = item(new ItemStack(75, 1));
        slots[40 + menu] = item(new ItemStack(75, 14));
        var stale = expire;
        var packets = captureRefresh();
        doReturn(GeyserImpl.getInstance()).when(session).getGeyser();
        doCallRealMethod().when(session).isCraftingGridHidden();
        doCallRealMethod().when(session).setCraftingGridHidden(anyBoolean());
        doCallRealMethod().when(translator).updateSlot(eq(session), eq(inv), anyInt());
        when(session.isCleanRecipesRequired()).thenReturn(true);
        when(session.getLastRecipeNetId()).thenReturn(new java.util.concurrent.atomic.AtomicInteger(402));
        when(session.getJavaToBedrockRecipeIds()).thenReturn(new Int2ObjectOpenHashMap<>());
        when(session.getTrimRecipes()).thenReturn(new TrimRecipes());
        var update = mock(ClientboundUpdateRecipesPacket.class);
        when(update.getItemSets()).thenReturn(java.util.Map.of(
                MinecraftKey.key("smithing_base"), new int[0], MinecraftKey.key("smithing_template"), new int[0],
                MinecraftKey.key("smithing_addition"), new int[0]));
        when(update.getStonecutterRecipes()).thenReturn(List.of());
        if (reconfigure) {
            when(session.getEntityCache()).thenReturn(mock());
            when(session.javaRegistries()).thenReturn(mock(JavaRegistryTagCache.class));
            when(session.getWorldCache()).thenReturn(mock());
            when(session.getComponentCache()).thenReturn(mock());
            when(session.getCustomBiomeCache()).thenReturn(mock());
            when(session.getUpstream()).thenReturn(mock());
            when(session.getTrimRecipes()).thenReturn(mock(TrimRecipes.class));
            when(session.isSentSpawnPacket()).thenReturn(true);
            new JavaFinishConfigurationTranslator().translate(session, null);
            verify(session).setCleanRecipesRequired(false);
        } else {
            new JavaUpdateRecipesTranslator().translate(session, update);
        }
        assertNull(pending);
        verify(timer).cancel(false);
        assertTrue(session.getCraftingRecipes().isEmpty());
        verify(session).setCraftingGridHidden(true);
        int count = packets.size();
        stale.run();
        assertEquals(count, packets.size());
        assertTrue(sent.isEmpty());
        var ui = new java.util.HashMap<Integer, ItemData>();
        int errors = 0;
        for (var packet : packets) {
            if (packet instanceof InventorySlotPacket slot && slot.getContainerId() == ContainerId.UI) {
                ui.put(slot.getSlot(), slot.getItem());
            } else if (packet instanceof ItemStackResponsePacket response) {
                assertEquals(1, response.getEntries().size());
                var entry = response.getEntries().getFirst();
                assertEquals(-49, entry.getRequestId());
                assertEquals(ItemStackResponseStatus.ERROR, entry.getResult());
                errors++;
            }
        }
        assertEquals(1, errors);
        int offset = menu == 0 ? 28 : 32;
        for (int i = 0; i < translator.getGridSize(); i++) {
            assertEquals(ItemData.AIR, ui.get(offset + i));
        }
        packets.clear();
        doAnswer(call -> {
            packets.add(call.getArgument(0));
            return null;
        }).when(session).sendUpstreamPacket(any());
        var add = mock(ClientboundRecipeBookAddPacket.class);
        when(add.isReplace()).thenReturn(false);
        new JavaRecipeBookAddTranslator().translate(session, add);
        assertTrue(session.isCraftingGridHidden());
        assertTrue(packets.isEmpty());
        assertEquals(402, session.getLastRecipeNetId().get());
        assertFalse(session.getCraftingRecipes().containsKey(401));

        when(session.getGeyser().config()).thenReturn(mock());
        carried = slots[1 + menu];
        var move = new ItemStackRequest(-53, new ItemStackRequestAction[]{
                new PlaceAction(1, slot(ContainerSlotType.CURSOR, 0), slot(ContainerSlotType.CRAFTING_INPUT, offset + 1 + menu))
        }, new String[0]);
        assertTrue(translator.checkNetId(session, inv, slot(ContainerSlotType.HOTBAR_AND_INVENTORY, 0)));
        translator.translateRequests(session, inv, List.of(move, request(sticks, 4, 50)));
        var refused = assertInstanceOf(ItemStackResponsePacket.class, packets.remove()).getEntries();
        assertEquals(2, refused.size());
        assertTrue(refused.stream().allMatch(r -> r.getResult() == ItemStackResponseStatus.ERROR));
        assertTrue(sent.isEmpty());
        carried = GeyserItemStack.EMPTY;
        translator.updateInventory(session, inv);
        translator.updateSlot(session, inv, 1 + menu);
        assertTrue(packets.stream().anyMatch(p -> p instanceof InventoryContentPacket));
        assertTrue(packets.stream().noneMatch(p -> p instanceof InventorySlotPacket slot
                && slot.getContainerId() == ContainerId.UI && slot.getSlot() >= 28));
        slots[0] = GeyserItemStack.EMPTY;
        when(add.isReplace()).thenReturn(true);
        new JavaRecipeBookAddTranslator().translate(session, add);
        assertFalse(session.isCraftingGridHidden());
        assertTrue(packets.stream().anyMatch(p -> p instanceof InventorySlotPacket slot
                && slot.getContainerId() == ContainerId.UI && slot.getSlot() == offset + menu && slot.getItem().getCount() == 1));
    }

    private ArrayDeque<BedrockPacket> captureRefresh() {
        // Use the existing mocked stacks and let the menu translators build the actual refresh packets.
        for (int i = 0; i <= slots.length; i++) {
            var stack = i == slots.length ? carried : slots[i];
            if (stack.isEmpty()) {
                continue;
            }
            var definition = switch (stack.getJavaId()) {
                case 75 -> new SimpleItemDefinition("minecraft:oak_planks", 5, false);
                case 1083 -> sticks.getDefinition();
                default -> throw new AssertionError(stack.getJavaId());
            };
            var data = ItemData.builder().definition(definition).count(stack.getAmount())
                    .usingNetId(true).netId(stack.getNetId()).build();
            when(stack.getItemData(session)).thenReturn(data);
        }
        doCallRealMethod().when(translator).updateInventory(session, inv);
        var packets = new ArrayDeque<BedrockPacket>();
        doAnswer(call -> {
            if (call.getArgument(0) instanceof ItemStackResponsePacket) {
                assertTrue(session.getCraftingRecipes().containsKey(401), "terminal reply before recipe clear");
            }
            packets.add(call.getArgument(0));
            return null;
        }).when(session).sendUpstreamPacket(any());
        return packets;
    }

    private void assertVetoRefresh(int completed) {
        // Windows cases 5–6 deny the final deposit. Other refusals stop at pickup 2.
        boolean pickup = completed != 4 && completed != 5;
        boolean windows = completed < 6;
        int planksLeft = switch (completed) {
            case 2, 3, 4, 5 -> 28;
            case 16, 17 -> 16; // 32 + 16, consumed 16 + 16
            case 14, 15, 18, 19, 20, 21 -> 0;
            default -> throw new AssertionError(completed);
        };
        var packets = captureRefresh();
        expire.run();
        expire.run();
        assertNull(pending);
        var reply = assertInstanceOf(ItemStackResponsePacket.class, packets.remove()).getEntries();
        assertEquals(1, reply.size());
        assertEquals(-49, reply.getFirst().getRequestId());
        assertEquals(ItemStackResponseStatus.ERROR, reply.getFirst().getResult());

        var ui = new java.util.HashMap<Integer, ItemData>();
        var contents = new java.util.HashMap<Integer, List<ItemData>>();
        for (var packet : packets) {
            if (packet instanceof InventorySlotPacket slot) {
                assertEquals(ContainerId.UI, slot.getContainerId());
                assertNull(ui.put(slot.getSlot(), slot.getItem()));
            } else {
                var full = assertInstanceOf(InventoryContentPacket.class, packet);
                assertNull(contents.put(full.getContainerId(), full.getContents()));
            }
        }
        boolean player = inv.getJavaId() == 0;
        assertRefreshItem(ui.remove(0), 323, pickup ? 4 : 8);
        for (int slot = player ? 28 : 32; slot <= (player ? 31 : 40); slot++) {
            boolean filled = player ? slot == 28 || slot == 30 : slot == 33 || slot == 36;
            assertRefreshItem(ui.remove(slot), 5, pickup && filled ? 15 : 0);
        }
        assertTrue(ui.isEmpty());
        var bag = contents.remove(ContainerId.INVENTORY);
        assertEquals(36, bag.size());
        assertRefreshItem(bag.get(0), 323, pickup ? 8 : 64);
        for (int slot = 1; slot < bag.size(); slot++) {
            assertRefreshItem(bag.get(slot), 5, switch (slot) {
                case 4 -> planksLeft;
                case 6, 8 -> windows ? 1 : 0;
                case 7 -> windows ? 2 : 0;
                default -> 0;
            });
        }
        if (player) {
            assertEquals(java.util.Collections.nCopies(4, ItemData.AIR), contents.remove(ContainerId.ARMOR));
            assertEquals(List.of(ItemData.AIR), contents.remove(ContainerId.OFFHAND));
        }
        assertTrue(contents.isEmpty());
        // Synthetic late correction after timeout. It must still reach UI slot 0 without restarting the craft.
        packets.clear();
        ByteBuf emptyCursor = Unpooled.wrappedBuffer(new byte[]{0});
        try {
            receive("set_cursor_item", emptyCursor);
        } finally {
            emptyCursor.release();
        }
        assertNull(pending);
        var correction = assertInstanceOf(InventorySlotPacket.class, packets.remove());
        assertEquals(ContainerId.UI, correction.getContainerId());
        assertEquals(0, correction.getSlot());
        assertEquals(ItemData.AIR, correction.getItem());
        assertTrue(packets.isEmpty());
        assertTrue(sent.isEmpty());
    }

    private static void assertRefreshItem(ItemData item, int runtimeId, int count) {
        assertNotNull(item);
        if (count == 0) {
            assertEquals(ItemData.AIR, item);
        } else {
            assertEquals(runtimeId, item.getDefinition().getRuntimeId());
            assertEquals(count, item.getCount());
            assertEquals(37, item.getNetId());
        }
    }

    @Test
    void reproducePaperPackets() throws IOException {
        String trace;
        try (var in = getClass().getResourceAsStream("/confirmed-wire.trace")) {
            trace = new String(in.readAllBytes(), StandardCharsets.US_ASCII);
        }
        mockContext(() -> {
            if (!Registries.BLOCK_ENTITIES.loaded()) {
                var bootstrap = mock(GeyserBootstrap.class);
                when(GeyserImpl.getInstance().getBootstrap()).thenReturn(bootstrap);
                when(bootstrap.getResourceOrThrow(anyString())).thenAnswer(call ->
                        getClass().getClassLoader().getResourceAsStream(call.getArgument(0)));
                Registries.BLOCK_ENTITIES.load();
            }
            int cases = 0;
            int clicks = 0;
            int inMenu = 0;
            for (String line : trace.lines().toList()) {
                String[] op = line.split(" ");
                switch (op[0]) {
                    case "start" -> open(Integer.parseInt(op[1]));
                    case "go" -> {
                        inMenu = 0;
                        if (cases == 1) {
                            interruptTable(0, 46);
                            interruptTable(0, 47);
                            interruptTable(1, 47);
                            doCallRealMethod().when(session).setInventoryHolder(any());
                            session.setInventoryHolder(session.getInventoryHolder());
                            request(32);
                            sent.remove();
                            var stale = expire;
                            clearInvocations(translator);
                            var original = session.getInventoryHolder();
                            doReturn(null).when(session).getInventoryHolder();
                            clearInvocations(session);
                            session.setInventoryHolder(null);
                            verify(session).sendUpstreamPacket(argThat(packet ->
                                    packet instanceof InventoryContentPacket content && content.getContainerId() == ContainerId.INVENTORY));
                            verify(session, never()).sendUpstreamPacket(isA(InventorySlotPacket.class));
                            doReturn(original).when(session).getInventoryHolder();
                            assertEquals(ItemStackResponseStatus.ERROR, replies.remove());
                            stale.run();
                            assertNull(pending);
                            assertTrue(replies.isEmpty());
                            verify(translator, never()).updateInventory(session, inv);
                            request(32);
                            sent.remove();
                            stale.run();
                            assertNotNull(pending);
                            pending.playerWrite(40);
                            assertNull(pending);
                            assertEquals(ItemStackResponseStatus.ERROR, replies.remove());
                            assertTrue(sent.isEmpty());
                        }
                        if (cases == 0) {
                            // Other traces intentionally reuse -49 to exercise holder retirement.
                            doCallRealMethod().when(session).getLastConfirmedCraft();
                            doCallRealMethod().when(session).setLastConfirmedCraft(any());
                            session.setLastConfirmedCraft(null);
                        }
                        request(op.length == 1 ? 32 : Integer.parseInt(op[1]));
                        if (cases == 0) {
                            replayDuringCraft();
                        }
                    }
                    case "place_recipe", "container_click" -> {
                        assertEquals(1, sent.size(), line);
                        assertEquals(op[1], sent.remove());
                        assertTrue(replies.isEmpty());
                        if (op[0].equals("container_click")) {
                            clicks++;
                            if (++inMenu == 1 && cases < 2) {
                                slots[20] = item(new ItemStack(1, 1));
                                pending.observeSlot(inv, 20);
                                assertTrue(sent.isEmpty());
                            }
                        }
                    }
                    case "finish" -> {
                        if (op[1].equals("ok")) {
                            assertNull(pending);
                            assertEquals(ItemStackResponseStatus.OK, replies.remove());
                            if (cases == 0) {
                                replayAfterCraft();
                            }
                        } else {
                            assertNotNull(pending);
                            assertVetoRefresh(cases);
                        }
                        assertTrue(sent.isEmpty());
                        assertTrue(replies.isEmpty());
                        verify(timer).cancel(false);
                        cases++;
                    }
                    default -> {
                        ByteBuf buf = Unpooled.wrappedBuffer(ByteBufUtil.decodeHexDump(op[1]));
                        try {
                            receive(op[0], buf);
                        } finally {
                            buf.release();
                        }
                    }
                }
            }
            assertEquals(22, cases);
            assertEquals(464, clicks);
            for (int menu = 0; menu <= 1; menu++) {
                reloadDuringCraft(menu, false);
                reloadDuringCraft(menu, true);
            }
        });
    }
}
