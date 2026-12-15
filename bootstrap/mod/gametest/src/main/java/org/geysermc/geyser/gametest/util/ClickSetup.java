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

package org.geysermc.geyser.gametest.util;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import org.geysermc.geyser.entity.attribute.GeyserAttributeType;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;

import java.util.UUID;

/**
 * The same player on both sides: a Java mock player and the Geyser session's player, with the same game mode,
 * items, sneaking and food level.
 */
public record ClickSetup(GameType gameType, ItemStack mainHand, ItemStack offhand, boolean sneaking, int food) {
    public static final UUID PLAYER_UUID = UUID.fromString("5e0d8c3a-6a43-4a43-9b61-6b0b0c1d2e3f");

    public ItemStack item(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? mainHand : offhand;
    }

    /**
     * A fresh player, so nothing (cooldowns, used items) carries over from an earlier case. Like
     * GameTestHelper#makeMockPlayer, but always the same UUID, which the Geyser session shares, so it can own pets.
     */
    public Player javaPlayer(Level level) {
        Player player = new Player(level, new GameProfile(PLAYER_UUID, "test-mock-player")) {
            @Override
            public GameType gameMode() {
                return gameType;
            }

            @Override
            public boolean isClientAuthoritative() {
                return false;
            }
        };
        gameType.updatePlayerAbilities(player.getAbilities());
        player.setItemInHand(InteractionHand.MAIN_HAND, mainHand.copy());
        player.setItemInHand(InteractionHand.OFF_HAND, offhand.copy());
        player.setShiftKeyDown(sneaking);
        player.getFoodData().setFoodLevel(food);
        return player;
    }

    public void applyTo(GeyserSession session, MinecraftServer server) {
        session.setGameMode(GameMode.valueOf(gameType.name()));
        session.getPlayerInventory().setItemInHand(GameTestSession.item(session, server, mainHand));
        session.getPlayerInventory().setItem(45, GameTestSession.item(session, server, offhand), session);
        if (sneaking) {
            session.startSneaking(false);
        } else {
            session.stopSneaking(false);
        }
        session.getPlayerEntity().getAttributes().put(GeyserAttributeType.HUNGER, GeyserAttributeType.HUNGER.getAttribute(food));
    }

    @Override
    public String toString() {
        return "mode=" + gameType.getName() + " main=" + describe(mainHand) + " off=" + describe(offhand)
            + " sneaking=" + sneaking + " food=" + food;
    }

    public static String describe(ItemStack stack) {
        return stack.isEmpty() ? "empty" : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }
}
