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

package org.geysermc.geyser.session;

import org.cloudburstmc.protocol.bedrock.codec.v2259.Bedrock_v2259;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.geysermc.geyser.entity.type.player.SessionPlayerEntity;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.InventoryHolder;
import org.geysermc.geyser.inventory.PlayerInventory;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.session.cache.BookEditCache;
import org.geysermc.geyser.session.cache.WorldCache;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.MetadataTypes;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.ByteEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.Consumer;

import static org.geysermc.geyser.scoreboard.network.util.GeyserMockContext.mockContext;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Item uses of a 26.70 client whose shield is raised, before the Java server's update of the player's flags arrives.
 */
class ItemUseAfterBlockingTest {
    private static final int FIRST_HOTBAR_SLOT = 36;
    private static final int LIVING_ENTITY_FLAGS = 8;
    private static final byte USING_MAIN_HAND = 0x01;
    private static final byte USING_OFFHAND = 0x01 | 0x02;

    @Test
    void switchingAwayFromTheShieldAllowsTheNextUse() {
        blockWith(FIRST_HOTBAR_SLOT, USING_MAIN_HAND, session -> {
            assertFalse(session.useItem(Hand.MAIN_HAND));
            session.switchHeldSlot(1);
            assertTrue(session.useItem(Hand.MAIN_HAND));
        });
    }

    @Test
    void switchingSlotsKeepsTheOffhandShieldRaised() {
        blockWith(PlayerInventory.OFFHAND_SLOT, USING_OFFHAND, session -> {
            session.switchHeldSlot(1);
            assertTrue(session.getPlayerEntity().getFlag(EntityFlag.BLOCKING));
            assertFalse(session.useItem(Hand.MAIN_HAND));
        });
    }

    @Test
    void endingAUseClearsTheFlagsOfThatUse() {
        assertEquals(Set.of(), flagsAfterStopping(Bedrock_v2259.CODEC.getProtocolVersion()));
        // Older clients block by sneaking, which goes on
        assertEquals(Set.of(EntityFlag.BLOCKING, EntityFlag.TRANSITION_BLOCKING), flagsAfterStopping(Bedrock_v2259.CODEC.getProtocolVersion() - 1));
    }

    private static Set<EntityFlag> flagsAfterStopping(int protocolVersion) {
        Set<EntityFlag> flags = EnumSet.of(EntityFlag.USING_ITEM, EntityFlag.BLOCKING, EntityFlag.TRANSITION_BLOCKING);
        mockContext(() -> {
            GeyserSession session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
            when(session.protocolVersion()).thenReturn(protocolVersion);
            SessionPlayerEntity player = new SessionPlayerEntity(session);
            flags.forEach(flag -> player.setFlag(flag, true));
            player.stopUsingItem();
            flags.removeIf(flag -> !player.getFlag(flag));
        });
        return flags;
    }

    private static void blockWith(int shieldSlot, byte javaFlags, Consumer<GeyserSession> test) {
        mockContext(() -> {
            GeyserSession session = mock(GeyserSession.class, RETURNS_DEEP_STUBS);
            when(session.protocolVersion()).thenReturn(Bedrock_v2259.CODEC.getProtocolVersion());
            when(session.getMouseoverEntity()).thenReturn(null);
            PlayerInventory inventory = new PlayerInventory(session);
            when(session.getPlayerInventory()).thenReturn(inventory);
            SessionPlayerEntity player = new SessionPlayerEntity(session);
            when(session.getPlayerEntity()).thenReturn(player);

            @SuppressWarnings("unchecked")
            InventoryHolder<PlayerInventory> holder = mock(InventoryHolder.class);
            when(holder.inventory()).thenReturn(inventory);
            setField(session, "playerEntity", player);
            setField(session, "playerInventoryHolder", holder);
            setField(session, "bookEditCache", mock(BookEditCache.class));
            setField(session, "worldCache", mock(WorldCache.class));
            setField(session, "spawned", true);
            doCallRealMethod().when(session).switchHeldSlot(anyInt());
            when(session.useItem(any())).thenCallRealMethod();
            when(session.useItem(any(), any())).thenCallRealMethod();

            inventory.setItem(shieldSlot, GeyserItemStack.of(session, Items.SHIELD.javaId(), 1), session);
            player.setLivingEntityFlags(new ByteEntityMetadata(LIVING_ENTITY_FLAGS, MetadataTypes.BYTE, javaFlags));
            assertTrue(player.getFlag(EntityFlag.BLOCKING));

            test.accept(session);
        });
    }

    private static void setField(GeyserSession session, String name, Object value) {
        try {
            Field field = GeyserSession.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(session, value);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
