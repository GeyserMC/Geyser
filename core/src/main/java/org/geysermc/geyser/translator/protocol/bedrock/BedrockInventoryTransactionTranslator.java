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

package org.geysermc.geyser.translator.protocol.bedrock;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3d;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.math.vector.Vector3i;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.SoundEvent;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerType;
import org.cloudburstmc.protocol.bedrock.data.inventory.HandSlot;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryActionData;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventorySource;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.InventoryTransactionType;
import org.cloudburstmc.protocol.bedrock.data.inventory.transaction.LegacySetItemSlotData;
import org.cloudburstmc.protocol.bedrock.packet.AnimatePacket;
import org.cloudburstmc.protocol.bedrock.packet.ContainerOpenPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventoryTransactionPacket;
import org.cloudburstmc.protocol.bedrock.packet.LevelSoundEventPacket;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.entity.type.FishingHookEntity;
import org.geysermc.geyser.entity.type.InteractionEntity;
import org.geysermc.geyser.entity.type.ItemFrameEntity;
import org.geysermc.geyser.entity.type.player.SessionPlayerEntity;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.inventory.Inventory;
import org.geysermc.geyser.inventory.PlayerInventory;
import org.geysermc.geyser.inventory.click.Click;
import org.geysermc.geyser.inventory.item.GeyserInstrument;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.item.hashing.DataComponentHashers;
import org.geysermc.geyser.item.type.BlockItem;
import org.geysermc.geyser.item.type.BoatItem;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.item.type.SpawnEggItem;
import org.geysermc.geyser.level.block.Blocks;
import org.geysermc.geyser.level.block.property.Properties;
import org.geysermc.geyser.level.block.type.BedBlock;
import org.geysermc.geyser.level.block.type.Block;
import org.geysermc.geyser.level.block.type.BlockState;
import org.geysermc.geyser.level.block.type.ButtonBlock;
import org.geysermc.geyser.level.block.type.CauldronBlock;
import org.geysermc.geyser.level.block.type.DoorBlock;
import org.geysermc.geyser.level.block.type.FlowerPotBlock;
import org.geysermc.geyser.level.physics.Direction;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.geysermc.geyser.registry.BlockRegistries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.cache.BlockClick;
import org.geysermc.geyser.session.cache.ItemUseHandLoop;
import org.geysermc.geyser.skin.FakeHeadProvider;
import org.geysermc.geyser.translator.item.ItemTranslator;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.geyser.translator.protocol.Translator;
import org.geysermc.geyser.util.BlockUtils;
import org.geysermc.geyser.util.ChunkUtils;
import org.geysermc.geyser.util.CooldownUtils;
import org.geysermc.geyser.util.EntityUtils;
import org.geysermc.geyser.util.InteractionResult;
import org.geysermc.geyser.util.InventoryUtils;
import org.geysermc.geyser.util.SoundUtils;
import org.geysermc.mcprotocollib.protocol.data.game.Holder;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PlayerAction;
import org.geysermc.mcprotocollib.protocol.data.game.entity.type.EntityType;
import org.geysermc.mcprotocollib.protocol.data.game.item.HashedStack;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.DataComponentTypes;
import org.geysermc.mcprotocollib.protocol.data.game.item.component.Instrument;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.inventory.ServerboundContainerClickPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundAttackPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundInteractPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundPlayerActionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundPunchPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundSpectatorActionPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundUseItemOnPacket;

import java.util.List;
import java.util.OptionalInt;

/**
 * BedrockInventoryTransactionTranslator handles most interactions between the client and the world,
 * or the client and their inventory.
 */
@Translator(packet = InventoryTransactionPacket.class)
public class BedrockInventoryTransactionTranslator extends PacketTranslator<InventoryTransactionPacket> {

    @Override
    public void translate(GeyserSession session, InventoryTransactionPacket packet) {
        if (packet.getTransactionType() == InventoryTransactionType.NORMAL && packet.getActions().size() == 3) {
            InventoryActionData containerAction = packet.getActions().getFirst();
            if (containerAction.getSource().getType() == InventorySource.Type.CONTAINER &&
                    session.getPlayerInventory().getHeldItemSlot() == containerAction.getSlot() &&
                    containerAction.getFromItem().getDefinition() == session.getItemMappings().getStoredItems().writableBook().getBedrockDefinition()) {
                // Ignore InventoryTransactions related to editing books as that is handled in BedrockBookEditTranslator
                return;
            }
        }
        // Send book updates before opening inventories
        session.getBookEditCache().checkForSend();

        // For some reason bedrock decides to send InventoryTransactionPacket before BedrockMobEquipmentTranslator
        // which means that if the player quickly switch to an item then drop it/use it within a single tick,
        // we will receive the use item first, causing Geyser to send use item/drop item for the wrong item.
        // which is pretty important for thing like attribute swapping, so we have to check if the slot has changed.
        // Only `ITEM_USE`, `ITEM_USE_ON_ENTITY`, and `ITEM_RELEASE` carry the selected hotbar slot; offhand transactions always send slot 0.
        if (packet.getHand() == HandSlot.MAINHAND) {
            switch (packet.getTransactionType()) {
                case ITEM_USE, ITEM_USE_ON_ENTITY, ITEM_RELEASE -> session.switchHeldSlot(packet.getHotbarSlot());
            }
        }

        switch (packet.getTransactionType()) {
            case NORMAL:
                if (packet.getActions().size() == 2) {
                    InventoryActionData worldAction = packet.getActions().get(1);
                    InventoryActionData containerAction = packet.getActions().get(0);
                    if (worldAction.getSource().getType() == InventorySource.Type.WORLD_INTERACTION
                            && worldAction.getSource().getFlag() == InventorySource.Flag.DROP_ITEM) {
                        boolean dropAll = worldAction.getToItem().getCount() > 1;

                        if (session.getPlayerInventory().getHeldItemSlot() != containerAction.getSlot()) {
                            // Dropping an item that you don't have selected isn't supported in Java, but we can workaround it with an inventory hack
                            PlayerInventory inventory = session.getPlayerInventory();
                            int hotbarSlot = inventory.getOffsetForHotbar(containerAction.getSlot());
                            Click clickType = dropAll ? Click.DROP_ALL : Click.DROP_ONE;
                            Int2ObjectMap<HashedStack> changedItem;
                            if (dropAll) {
                                inventory.setItem(hotbarSlot, GeyserItemStack.EMPTY, session);
                                changedItem = Int2ObjectMaps.singleton(hotbarSlot, null);
                            } else {
                                GeyserItemStack itemStack = inventory.getItem(hotbarSlot);
                                if (itemStack.isEmpty()) {
                                    return;
                                }
                                itemStack.sub(1);
                                changedItem = Int2ObjectMaps.singleton(hotbarSlot, DataComponentHashers.hashStack(session.javaRegistries(), itemStack.getItemStack()));
                            }
                            ServerboundContainerClickPacket dropPacket = new ServerboundContainerClickPacket(
                                    inventory.getJavaId(), inventory.getStateId(), hotbarSlot, clickType.actionType, clickType.action,
                                    DataComponentHashers.hashStack(session.javaRegistries(), inventory.getCursor().getItemStack()), changedItem);
                            session.sendDownstreamGamePacket(dropPacket);
                            return;
                        }
                        if (session.getPlayerInventory().getItemInHand().isEmpty()) {
                            return;
                        }

                        ServerboundPlayerActionPacket dropPacket = new ServerboundPlayerActionPacket(
                                dropAll ? PlayerAction.DROP_ALL_ITEMS : PlayerAction.DROP_ITEM,
                                Vector3i.ZERO,
                                Direction.DOWN.mcpl(),
                                0
                        );
                        session.sendDownstreamGamePacket(dropPacket);

                        if (dropAll) {
                            session.getPlayerInventory().setItemInHand(GeyserItemStack.EMPTY);
                        } else {
                            session.getPlayerInventory().getItemInHand().sub(1);
                        }
                    }
                }
                break;
            case INVENTORY_MISMATCH:
                break;
            case ITEM_USE:
                // Using a rod on a block or in the air reels the client's own bobber in right away;
                // see FishingHookEntity#markRetrievedByClient
                FishingHookEntity fishingHook = session.getFishingHook();
                if (fishingHook != null && packet.getActionType() <= 1 && packet.getItemInHand() != null
                        && session.getItemMappings().getMapping(packet.getItemInHand()).getJavaItem() == Items.FISHING_ROD) {
                    fishingHook.markRetrievedByClient();
                }
                switch (packet.getActionType()) {
                    case 0 -> {
                        final Vector3i packetBlockPosition = packet.getBlockPosition();
                        Direction face = Direction.getUntrusted(packet, InventoryTransactionPacket::getBlockFace);
                        Vector3i blockPos = BlockUtils.getBlockPosition(packetBlockPosition, face);
                        ItemUseHandLoop handLoop = session.getItemUseHandLoop();

                        if (session.getGeyser().config().gameplay().disableBedrockScaffolding()) {
                            float yaw = session.getPlayerEntity().getYaw();
                            boolean isGodBridging = switch (packet.getBlockFace()) {
                                case 2 -> yaw <= -135f || yaw > 135f;
                                case 3 -> yaw <= 45f && yaw > -45f;
                                case 4 -> yaw > 45f && yaw <= 135f;
                                case 5 -> yaw <= -45f && yaw > -135f;
                                default -> false;
                            };
                            if (isGodBridging) {
                                BlockUtils.restoreCorrectBlock(session, blockPos, packet.getHotbarSlot(), packet.getHand());
                                return;
                            }
                        }

                        // Check to make sure the client isn't spamming interaction
                        // Based on Nukkit 1.0, with changes to ensure holding down still works
                        // 26.70+ clients click with both hands in one press, so each hand is checked on its own
                        BlockClick lastClick = session.getLastBlockClicks().get(packet.getHand());
                        boolean hasAlreadyClicked = lastClick != null &&
                                System.currentTimeMillis() - lastClick.time() < 110.0 &&
                                packetBlockPosition.equals(lastClick.position()) &&
                                packet.getBlockFace() == lastClick.face();
                        session.setLastInteractionBlockPosition(packetBlockPosition);
                        session.setLastInteractionPlayerPosition(session.getPlayerEntity().position());

                        if (hasAlreadyClicked) {
                            if (packet.getHand() == HandSlot.MAINHAND) {
                                session.getPlayerInventoryHolder().updateSlot(session.getPlayerInventory().getOffsetForHotbar(packet.getHotbarSlot()));
                            } else {
                                session.getPlayerInventoryHolder().updateSlot(PlayerInventory.OFFHAND_SLOT);
                            }
                            break;
                        } else {
                            // Only update the interaction time if it's valid - that way holding down still works.
                            session.getLastBlockClicks().put(packet.getHand(), new BlockClick(packetBlockPosition, packet.getBlockFace(), System.currentTimeMillis()));
                        }

                        if (isIncorrectHeldItem(session, packet)) {
                            BlockUtils.restoreCorrectBlock(session, blockPos, packet.getHotbarSlot(), packet.getHand());
                            return;
                        }

                        // Bedrock sends block interact code for a Java entity so we send entity code back to Java
                        if (session.getBlockMappings().isItemFrame(packet.getBlockDefinition())) {
                            Entity itemFrameEntity = ItemFrameEntity.getItemFrameEntity(session, packet.getBlockPosition());
                            if (itemFrameEntity != null) {
                                processEntityInteraction(session, packet, itemFrameEntity);
                                if (session.isSneaking()) {
                                    // The client places the block it holds in front of the item frame (1.26.71)
                                    ChunkUtils.updateBlockClientSide(session, session.getGeyser().getWorldManager().blockAt(session, blockPos), blockPos);
                                    session.getPlayerInventoryHolder().updateSlot(packet.getHand() == HandSlot.OFFHAND
                                        ? PlayerInventory.OFFHAND_SLOT : session.getPlayerInventory().getOffsetForHotbar(packet.getHotbarSlot()));
                                }
                                break;
                            }
                        }

                        /*
                        Checks to ensure that the range will be accepted by the server.
                        "Not in range" doesn't refer to how far a vanilla client goes (that's a whole other mess),
                        but how much a server will accept from the client maximum
                         */
                        // Blocks cannot be placed or destroyed outside of the world border
                        if (!session.getWorldBorder().isInsideBorderBoundaries()) {
                            BlockUtils.restoreCorrectBlock(session, blockPos, packet.getHotbarSlot(), packet.getHand());
                            return;
                        }

                        // As of 1.21, Paper does not have any additional range checks that would inconvenience normal players.
                        Vector3f playerPosition = session.getPlayerEntity().position().up(session.getEyeHeight());
                        if (!canInteractWithBlock(session, playerPosition, packetBlockPosition)) {
                            BlockUtils.restoreCorrectBlock(session, blockPos, packet.getHotbarSlot(), packet.getHand());
                            return;
                        }

                        float cursorX = fixCursorValue(packet.getClickPosition().getX());
                        float cursorY = fixCursorValue(packet.getClickPosition().getY());
                        float cursorZ = fixCursorValue(packet.getClickPosition().getZ());

                        double clickPositionFullX = (double) packetBlockPosition.getX() + (double) cursorX;
                        double clickPositionFullY = (double) packetBlockPosition.getY() + (double) cursorY;
                        double clickPositionFullZ = (double) packetBlockPosition.getZ() + (double) cursorZ;

                        Vector3f blockCenter = Vector3f.from(packetBlockPosition.getX() + 0.5f, packetBlockPosition.getY() + 0.5f, packetBlockPosition.getZ() + 0.5f);

                        double clickDistanceX = clickPositionFullX - blockCenter.getX();
                        double clickDistanceY = clickPositionFullY - blockCenter.getY();
                        double clickDistanceZ = clickPositionFullZ - blockCenter.getZ();
                        if (!(Math.abs(clickDistanceX) < 1.0000001D && Math.abs(clickDistanceY) < 1.0000001D && Math.abs(clickDistanceZ) < 1.0000001D)) {
                            BlockUtils.restoreCorrectBlock(session, blockPos, packet.getHotbarSlot(), packet.getHand());
                            return;
                        }

                        /*
                        Block place checks end - client is good to go
                         */

                        BlockState blockState = session.getGeyser().getWorldManager().blockAt(session, packet.getBlockPosition());

                        // Clear any pending bed interactions as we are interacting with a new block now - see the bed check below as well
                        session.getPlayerEntity().setPendingBedInteraction(null);

                        // Buttons on Java Edition cannot be interacted with when they are powered
                        if (blockState.block() instanceof ButtonBlock && blockState.getValue(Properties.POWERED)
                            && !sneakSkipsBlock(session)) {
                            return;
                        } else if (blockState.block() instanceof DoorBlock) {
                            // See DoorBlock#updateBlock: ensure server-side lower-half door updates are translated
                            session.setLastLowerDoorPosition(null);
                        } else if (blockState.block() instanceof BedBlock || blockState.block() == Blocks.STRAW_BED) {
                            // See the Javadocs over at SessionPlayerEntity#pendingBedInteraction

                            // This is hardcoded by extracting player position packets from Java 26.3.
                            double yOffset = blockState.block() == Blocks.STRAW_BED ? 0.375 : 0.6875;
                            String part = blockState.getValue(Properties.BED_PART);
                            if (!part.equals("head")) {
                                // Need to offset by 1 to get the head position
                                Direction facing = blockState.getValue(Properties.HORIZONTAL_FACING);
                                session.getPlayerEntity().setPendingBedInteraction(new SessionPlayerEntity.PendingBedInteraction(packetBlockPosition.add(facing.getUnitVector()), yOffset));
                            } else {
                                session.getPlayerEntity().setPendingBedInteraction(new SessionPlayerEntity.PendingBedInteraction(packetBlockPosition, yOffset));
                            }
                        }

                        if (packet.getItemInHand() != null && session.getItemMappings().getMapping(packet.getItemInHand()).getJavaItem() instanceof SpawnEggItem) {
                            if (blockState.is(Blocks.WATER) && blockState.getValue(Properties.LEVEL) == 0) {
                                // Otherwise causes multiple mobs to spawn - just send a use item packet
                                useItem(session, packet, blockState.javaId(), null);
                                break;
                            }
                        }

                        Hand hand = packet.getHand() == HandSlot.MAINHAND ? Hand.MAIN_HAND : Hand.OFF_HAND;

                        Item item = session.getPlayerInventory().getItemInHand(hand).asItem();

                        // 26.70+ clients try the main hand, then the offhand, and send one transaction per hand tried,
                        // in the same order as a Java client sends its packets. So each transaction maps to one packet for its own hand.
                        // Storing the block position allows inconsistencies in block place checking from post-1.19 - pre-1.20.5 to be resolved.
                        int sequence = session.getWorldCache().nextPredictionSequence();
                        session.getWorldCache().markPositionInSequence(blockPos);
                        if (sneakSkipsBlock(session) && BlockRegistries.INTERACTIVE.get().get(blockState.javaId())) {
                            // The client may use the block itself, such as a door, where Java uses the held item
                            session.getWorldCache().markPositionInSequence(packet.getBlockPosition());
                        }
                        ServerboundUseItemOnPacket blockPacket = new ServerboundUseItemOnPacket(
                            packet.getBlockPosition(),
                            face.mcpl(),
                            hand,
                            cursorX, cursorY, cursorZ,
                            false,
                            false,
                            sequence);
                        session.sendDownstreamGamePacket(blockPacket);

                        if (packet.getItemInHand() != null) {
                            // Java uses these items with a ray of its own, so aim it at the point the client clicked
                            Vector2f aim = rotationTowards(playerPosition, packetBlockPosition, cursorX, cursorY, cursorZ);
                            ItemDefinition definition = packet.getItemInHand().getDefinition();
                            // Otherwise boats will not be able to be placed in survival and buckets, lily pads, frogspawn, and glass bottles won't work on mobile
                            if (item instanceof BoatItem || item == Items.LILY_PAD || item == Items.FROGSPAWN) {
                                // The item use transaction the client sends next for this hand would repeat this use
                                if (session.getGameMode() != GameMode.SPECTATOR && useItem(session, packet, blockState.javaId(), aim)) {
                                    handLoop.itemUsedByBlockClick(packet.getHand());
                                }
                            } else if (item == Items.GLASS_BOTTLE) {
                                Block block = blockState.block();
                                if (!session.isSneaking() && block instanceof CauldronBlock && block != Blocks.WATER_CAULDRON) {
                                    // ServerboundUseItemPacket is not sent for water cauldrons and glass bottles
                                    return;
                                }
                                if (useItem(session, packet, blockState.javaId(), aim)) {
                                    handLoop.itemUsedByBlockClick(packet.getHand());
                                }
                            } else if (session.getItemMappings().getBuckets().contains(definition)) {
                                // Don't send ServerboundUseItemPacket for powder snow buckets
                                if (definition != session.getItemMappings().getStoredItems().powderSnowBucket().getBedrockDefinition()) {
                                    if (!session.isSneaking() && blockState.block() instanceof CauldronBlock) {
                                        // ServerboundUseItemPacket is not sent for cauldrons and buckets
                                        return;
                                    }
                                    boolean used = useItem(session, packet, blockState.javaId(), aim);
                                    session.setPlacedBucket(used);
                                    if (used) {
                                        handLoop.itemUsedByBlockClick(packet.getHand());
                                    }
                                } else {
                                    session.setPlacedBucket(true);
                                }
                            }

                            // Fix https://github.com/GeyserMC/Geyser/issues/5295
                            // This is not an issue on 1.21.8, as there the Java server matches the client prediction
                            // However, plugins might change that, so, let's always stop Bedrock shenanigans
                            if (blockState.block() instanceof FlowerPotBlock flowerPotBlock && flowerPotBlock.flower() != Blocks.AIR) {
                                // Java stacks the flower onto the selected slot or the offhand before the rest
                                session.getPlayerInventoryHolder().updateSlot(session.getPlayerInventory().getOffsetForHotbar(session.getPlayerInventory().getHeldItemSlot()));
                                session.getPlayerInventoryHolder().updateSlot(PlayerInventory.OFFHAND_SLOT);
                                Item mightStackHere = flowerPotBlock.flower().asItem();
                                for (int i = 0; i < 36; i++) {
                                    int slot = i;
                                    if (i < 9) {
                                        slot = session.getPlayerInventory().getOffsetForHotbar(slot);
                                    }
                                    GeyserItemStack stack = session.getPlayerInventory().getItem(slot);
                                    if (stack.isEmpty() || stack.is(mightStackHere)) {
                                        session.getPlayerInventoryHolder().updateSlot(slot);
                                        break;
                                    }
                                }
                            }
                        }

                        if (packet.getActions().isEmpty()) {
                            if (session.getOpPermissionLevel() >= 2 && session.getGameMode() == GameMode.CREATIVE) {
                                // Otherwise insufficient permissions
                                if (session.getBlockMappings().getJigsawStates().contains(packet.getBlockDefinition())) {
                                    ContainerOpenPacket openPacket = new ContainerOpenPacket();
                                    openPacket.setBlockPosition(packet.getBlockPosition());
                                    openPacket.setId((byte) 1);
                                    openPacket.setType(ContainerType.JIGSAW_EDITOR);
                                    openPacket.setUniqueEntityId(-1);
                                    session.sendUpstreamPacket(openPacket);
                                } else if (session.getBlockMappings().getStructureBlockStates().containsValue(packet.getBlockDefinition())) {
                                    ContainerOpenPacket openPacket = new ContainerOpenPacket();
                                    openPacket.setBlockPosition(packet.getBlockPosition());
                                    openPacket.setId((byte) 1);
                                    openPacket.setType(ContainerType.STRUCTURE_EDITOR);
                                    openPacket.setUniqueEntityId(-1);
                                    session.sendUpstreamPacket(openPacket);
                                }
                            }
                        }
                        if (item instanceof BlockItem blockItem) {
                            session.setLastBlockPlacePosition(blockPos);
                            session.setLastBlockPlaced(blockItem);
                        }
                        if (hand == Hand.MAIN_HAND) {
                            session.getPendingInteractions().clear();
                        }
                        session.getPendingInteractions().put(hand, packetBlockPosition);
                    }
                    case 1 -> {
                        PlayerInventory inventory = session.getPlayerInventory();
                        boolean offhand = packet.getHand() == HandSlot.OFFHAND;
                        GeyserItemStack usedItem = offhand ? inventory.getOffhand() : inventory.getItemInHand();

                        if (!session.getItemUseHandLoop().itemUseStep(packet.getHand())) {
                            session.getPlayerInventoryHolder().updateSlot(offhand ? PlayerInventory.OFFHAND_SLOT : inventory.getOffsetForHotbar(packet.getHotbarSlot()));
                            break;
                        }
                        if (session.getGameMode() == GameMode.SPECTATOR) {
                            // Java sends no item use for spectators
                            break;
                        }

                        // MCBE: while the client is holding interact, it can send another `InventoryTransactionPacket` + `InventoryTransactionType.ITEM_USE` before receiving `EntityEventType.FINISHED_CHARGING_ITEM` (due to latency).
                        // A `ServerboundUseItemPacket` would fire MCJE's loaded crossbow, so Geyser resends the held slot with an `InventorySlotPacket`.
                        if (isIncorrectHeldItem(session, packet) || isStaleCrossbowUse(usedItem, packet.getItemInHand())) {
                            session.getPlayerInventoryHolder().updateSlot(offhand ? PlayerInventory.OFFHAND_SLOT : inventory.getOffsetForHotbar(packet.getHotbarSlot()));
                            break;
                        }

                        // Handled when sneaking, but 26.70+ gets offhand benefits
                        if (!GameProtocol.is26_70orHigher(session.protocolVersion())) {
                            if (session.getPlayerInventory().getItemInHand().is(Items.SHIELD)) {
                                break;
                            }
                        }

                        // Handled in ITEM_USE if the item is not milk
                        if (packet.getItemInHand() != null) {
                            if (session.getItemMappings().getBuckets().contains(packet.getItemInHand().getDefinition()) &&
                                    packet.getItemInHand().getDefinition() != session.getItemMappings().getStoredItems().milkBucket().getBedrockDefinition()) {
                                // Handled in case 0 if the item is not milk
                                break;
                            } else if (session.getItemMappings().getMapping(packet.getItemInHand()).getJavaItem() instanceof SpawnEggItem) {
                                // Handled in case 0
                                break;
                            } else if (!GameProtocol.is26_70orHigher(session.protocolVersion()) && packet.getItemInHand().getDefinition() == session.getItemMappings().getStoredItems().glassBottle().getBedrockDefinition()) {
                                // Handled in case 0. A Java client also uses a glass bottle on air, which fills it from
                                // dragon's breath, so 26.70+ clients only skip the use the block click already sent.
                                break;
                            } else if (packet.getItemInHand().getDefinition() == session.getItemMappings().getStoredItems().writtenBook().getBedrockDefinition()) {
                                session.setCurrentBook(packet.getItemInHand());
                            } else if (usedItem.is(Items.GOAT_HORN)) {
                                // Temporary workaround while we don't have full item/block use tracking.
                                if (!session.getWorldCache().hasCooldown(usedItem)) {
                                    Holder<Instrument> component = usedItem.getComponent(DataComponentTypes.INSTRUMENT);
                                    if (component != null) {
                                        GeyserInstrument instrument = GeyserInstrument.fromComponent(session.javaRegistries(), component);
                                        if (instrument.bedrockInstrument() != null) {
                                            // BDS uses a LevelSoundEvent2Packet, but that doesn't work here... (as of 1.21.20)
                                            LevelSoundEventPacket soundPacket = new LevelSoundEventPacket();
                                            soundPacket.setSound(SoundEvent.valueOf("GOAT_CALL_" + instrument.bedrockInstrument().ordinal()));
                                            soundPacket.setPosition(session.getPlayerEntity().bedrockPosition());
                                            soundPacket.setIdentifier("minecraft:player");
                                            soundPacket.setExtraData(-1);
                                            session.sendUpstreamPacket(soundPacket);
                                        } else {
                                            instrument.soundEvent()
                                                .ifPresent(event -> SoundUtils.playSound(session, event, session.getPlayerEntity().bedrockPosition(),
                                                    instrument.range() / 16.0F, 1.0F));
                                        }
                                    }
                                }
                            }
                        }

                        Hand hand = packet.getHand() == HandSlot.MAINHAND ? Hand.MAIN_HAND : Hand.OFF_HAND;
                        boolean used = session.useItem(hand);
                        if (used && usedItem.is(Items.GOAT_HORN)) {
                            // Java holds a goat horn's use until the button is released; Bedrock uses it instantly and
                            // sends no release, which would block every other use for the instrument's duration
                            session.releaseItem();
                        }

                        session.getBundleCache().awaitRelease(hand);

                        List<LegacySetItemSlotData> legacySlots = packet.getLegacySlots();
                        if (packet.getActions().size() == 1 && !legacySlots.isEmpty()) {
                            InventoryActionData actionData = packet.getActions().getFirst();
                            LegacySetItemSlotData slotData = legacySlots.getFirst();
                            if (slotData.getContainerId() == 6 && !actionData.getFromItem().isNull()) {
                                // The player is trying to swap out an armor piece that already has an item in it
                                // 1.19.4 brings this natively, but we need this specific case for custom head rendering to work
                                int bedrockHotbarSlot = packet.getHand() == HandSlot.MAINHAND ? packet.getHotbarSlot() : PlayerInventory.OFFHAND_SLOT;
                                Click click = InventoryUtils.getClickForHotbarSwap(bedrockHotbarSlot);
                                if (click != null && slotData.getSlots().length != 0) {
                                    Inventory playerInventory = session.getPlayerInventory();
                                    // Bedrock sends us the index of the slot in the armor container; armor in Java
                                    // Edition is offset by 5 in the player inventory
                                    int armorSlot = slotData.getSlots()[0] + 5;
                                    if (armorSlot == 5) {
                                        GeyserItemStack armorSlotItem = playerInventory.getItem(armorSlot);
                                        if (armorSlotItem.is(Items.PLAYER_HEAD)) {
                                            FakeHeadProvider.restoreOriginalSkin(session, session.getPlayerEntity());
                                        }
                                    }
                                }
                            }
                        }
                    }

                    case 3 -> {
                        if (session.getPlayerInventory().getItemInHand().getComponent(DataComponentTypes.PIERCING_WEAPON) != null && session.getGameMode() != GameMode.SPECTATOR) {
                            session.sendDownstreamPacket(new ServerboundPlayerActionPacket(PlayerAction.STAB, Vector3i.ZERO, org.geysermc.mcprotocollib.protocol.data.game.entity.object.Direction.DOWN, 0));
                            session.sendDownstreamPacket(ServerboundPunchPacket.INSTANCE);
                            CooldownUtils.setCooldownHitTime(session);
                        }
                    }
                }
                break;
            case ITEM_RELEASE:
                if (packet.getActionType() == 0) {
                    session.getPlayerEntity().stopUsingItem();
                    session.releaseItem();
                    session.getBundleCache().markRelease();
                }
                break;
            case ITEM_USE_ON_ENTITY:
                // The player can only stab in this case, not attack!
                if (packet.getActionType() == 1 && session.getPlayerInventory().getItemInHand().getComponent(DataComponentTypes.PIERCING_WEAPON) != null && session.getGameMode() != GameMode.SPECTATOR) {
                    return;
                }

                Entity entity = session.getEntityCache().getEntityByGeyserId(packet.getRuntimeEntityId());
                // Spectators attack by spectating; they interact as other players do
                boolean spectatorAttack = packet.getActionType() == 1 && session.getGameMode() == GameMode.SPECTATOR;
                if (entity == null) {
                    if (spectatorAttack) {
                        session.sendDownstreamGamePacket(new ServerboundSpectatorActionPacket(OptionalInt.empty()));
                    }
                    return;
                }

                if (spectatorAttack) {
                    session.sendDownstreamGamePacket(new ServerboundSpectatorActionPacket(OptionalInt.of(entity.getEntityId())));
                    return;
                }

                //https://wiki.vg/Protocol#Interact_Entity
                switch (packet.getActionType()) {
                    case 0 -> processEntityInteraction(session, packet, entity); // Interact
                    case 1 -> { // Attack
                        if (session.isHandsBusy()) {
                            // See Minecraft#startAttack and LocalPlayer#isHandsBusy
                            return;
                        }

                        int entityId;
                        if (entity.getJavaDefinition().is(EntityType.ENDER_DRAGON)) {
                            // Redirects the attack to its body entity, this only happens when
                            // attacking the underbelly of the ender dragon
                            entityId = entity.getEntityId() + 3;
                        } else {
                            entityId = entity.getEntityId();
                        }
                        ServerboundAttackPacket attackPacket = new ServerboundAttackPacket(entityId);
                        session.sendDownstreamGamePacket(attackPacket);

                        // Even though it is true that we already send this in BedrockAnimateTranslator, the behaviour is a bit inconsistent and
                        // beside we want to ensure that this should be sent right away after we send interact packet or else the order will
                        // be weird eg: interact - some packet - swing, which is not vanilla behaviour and might flag some anticheats.
                        session.sendDownstreamGamePacket(ServerboundPunchPacket.INSTANCE);

                        // Since 1.19.10, LevelSoundEventPackets are no longer sent by the client when attacking entities
                        CooldownUtils.setCooldownHitTime(session);
                    }
                }
                break;
        }
    }

    private void processEntityInteraction(GeyserSession session, InventoryTransactionPacket packet, Entity entity) {
        if (!session.getItemUseHandLoop().entityClickStep()) {
            session.getPlayerInventoryHolder().updateSlot(packet.getHand() == HandSlot.OFFHAND
                ? PlayerInventory.OFFHAND_SLOT : session.getPlayerInventory().getOffsetForHotbar(packet.getHotbarSlot()));
            return;
        }

        Vector3f entityPosition = entity.position();
        if (!session.getWorldBorder().isInsideBorderBoundaries(entityPosition)) {
            // No transaction is able to go through (as of Java Edition 1.18.1)
            return;
        }

        Vector3f clickPosition = packet.getClickPosition().sub(entity.bedrockPosition());
        boolean isSpectator = session.getGameMode() == GameMode.SPECTATOR;
        if (GameProtocol.is26_70orHigher(session.protocolVersion())) {
            // The client sends one transaction per hand it tries, main hand first
            if (interactWithEntity(session, entity, packet.getHand(), clickPosition).consumesAction()) {
                session.getItemUseHandLoop().entityInteracted();
            }
            return;
        }

        for (Hand hand : EntityUtils.HANDS) {
            session.sendDownstreamGamePacket(new ServerboundInteractPacket(entity.getEntityId(),
                hand, Vector3d.from(clickPosition.getX(), clickPosition.getY(), clickPosition.getZ()),
                session.isSneaking()));

            if (!isSpectator) {
                InteractionResult result = entity.interactAt(hand);
                if (!result.consumesAction()) {
                    result = entity.interact(hand);
                }

                // TODO 26.3: pretty sure the server swings for us now, but:
                // TODO Note here to look into sending the animation packet back to Bedrock (SwingSource.PREDICTED)
                if (result.consumesAction()) {
                    return;
                }
            }
        }
    }

    /**
     * Interacts with an entity using one hand, as a 26.70+ client tries each hand separately.
     *
     * @param clickPosition the position clicked, relative to the entity
     */
    private static InteractionResult interactWithEntity(GeyserSession session, Entity entity, HandSlot handSlot, Vector3f clickPosition) {
        Hand hand = handSlot == HandSlot.MAINHAND ? Hand.MAIN_HAND : Hand.OFF_HAND;
        session.sendDownstreamGamePacket(new ServerboundInteractPacket(entity.getEntityId(),
            hand, Vector3d.from(clickPosition.getX(), clickPosition.getY(), clickPosition.getZ()),
            session.isSneaking()));

        if (session.getGameMode() == GameMode.SPECTATOR) {
            return InteractionResult.PASS;
        }

        // Client-side effects of the interaction, such as sounds
        InteractionResult result = entity.interactAt(hand);
        if (!result.consumesAction()) {
            result = entity.interact(hand);
        }

        // Java leaves this swing to the client, which 26.70 clients don't play for entities.
        // Interaction entities send their own.
        if (result.shouldSwing() && !(entity instanceof InteractionEntity)) {
            AnimatePacket animatePacket = new AnimatePacket();
            animatePacket.setRuntimeEntityId(session.getPlayerEntity().geyserId());
            animatePacket.setAction(AnimatePacket.Action.SWING_ARM);
            animatePacket.setHand(handSlot);
            session.sendUpstreamPacket(animatePacket);
        }
        return result;
    }

    public static boolean canInteractWithBlock(GeyserSession session, Vector3f playerPosition, Vector3i packetBlockPosition) {
        // ViaVersion sends this 1.20.5+ attribute also, so older servers will have correct range checks.
        double blockInteractionRange = session.getPlayerEntity().getBlockInteractionRange();

        // Mojmap Player#canInteractWithBlock
        double additionalRangeCheck = blockInteractionRange + 1.0d;

        // AABB.<init>(BlockPos)
        float minX = packetBlockPosition.getX();
        float minY = packetBlockPosition.getY();
        float minZ = packetBlockPosition.getZ();
        float maxX = packetBlockPosition.getX() + 1;
        float maxY = packetBlockPosition.getY() + 1;
        float maxZ = packetBlockPosition.getZ() + 1;

        // AABB#distanceToSqr
        float diffX = Math.max(Math.max(minX - playerPosition.getX(), playerPosition.getX() - maxX), 0);
        float diffY = Math.max(Math.max(minY - playerPosition.getY(), playerPosition.getY() - maxY), 0);
        float diffZ = Math.max(Math.max(minZ - playerPosition.getZ(), playerPosition.getZ() - maxZ), 0);
        return ((diffX * diffX) + (diffY * diffY) + (diffZ * diffZ)) < (additionalRangeCheck * additionalRangeCheck);
    }

    /**
     * Java skips the block's own reaction to a click when the player sneaks with an item in either hand.
     */
    public static boolean sneakSkipsBlock(GeyserSession session) {
        return session.isSneaking()
            && (!session.getPlayerInventory().getItemInHand().isEmpty() || !session.getPlayerInventory().getOffhand().isEmpty());
    }

    private boolean isIncorrectHeldItem(GeyserSession session, InventoryTransactionPacket packet) {
        int javaSlot = packet.getHand() == HandSlot.OFFHAND ? PlayerInventory.OFFHAND_SLOT : session.getPlayerInventory().getOffsetForHotbar(packet.getHotbarSlot());
        ItemDefinition expectedItem = ItemTranslator.getBedrockItemDefinition(session, session.getPlayerInventory().getItem(javaSlot));
        ItemDefinition heldItemId = packet.getItemInHand() == null ? ItemData.AIR.getDefinition() : packet.getItemInHand().getDefinition();

        if (!expectedItem.equals(heldItemId)) {
            session.getGeyser().getLogger().debug(session.bedrockUsername() + "'s held item has desynced! Expected: " + expectedItem + " Received: " + heldItemId);
            session.getGeyser().getLogger().debug("Packet: " + packet);
            return true;
        }

        return false;
    }

    private static boolean isStaleCrossbowUse(GeyserItemStack heldItem, ItemData reportedItem) {
        if (!heldItem.is(Items.CROSSBOW) || !heldItem.hasChargedProjectiles()) {
            return false;
        }

        // If we have no charged item, the MCBE client still saw an unloaded crossbow.
        NbtMap tag = (reportedItem == null) ? null : reportedItem.getTag();
        return (tag == null) || (tag.getCompound("chargedItem").getByte("Count") == 0);
    }

    private boolean useItem(GeyserSession session, InventoryTransactionPacket packet, int blockState, @Nullable Vector2f rotation) {
        // Update the player's inventory to remove any items added by the client itself
        PlayerInventory playerInventory = session.getPlayerInventory();
        int heldItemSlot = packet.getHand() == HandSlot.OFFHAND ? PlayerInventory.OFFHAND_SLOT : playerInventory.getOffsetForHotbar(packet.getHotbarSlot());
        session.getPlayerInventoryHolder().updateSlot(heldItemSlot);
        GeyserItemStack itemStack = playerInventory.getItem(heldItemSlot);
        if (itemStack.getAmount() > 1) {
            if (itemStack.is(Items.BUCKET) || itemStack.is(Items.GLASS_BOTTLE)) {
                // Using a stack of buckets or glass bottles will result in an item being added to the first empty slot.
                // We need to revert the item in case the interaction fails. The order goes from left to right in the
                // hotbar. Then left to right and top to bottom in the inventory.
                for (int i = 0; i < 36; i++) {
                    int slot = i;
                    if (i < 9) {
                        slot = playerInventory.getOffsetForHotbar(slot);
                    }
                    if (playerInventory.getItem(slot).isEmpty()) {
                        session.getPlayerInventoryHolder().updateSlot(slot);
                        break;
                    }
                }
            }
        }
        // Check if the player is interacting with a block
        if (!session.isSneaking()) {
            if (BlockRegistries.INTERACTIVE.get().get(blockState)) {
                return false;
            }

            boolean mayBuild = session.getGameMode() == GameMode.SURVIVAL || session.getGameMode() == GameMode.CREATIVE;
            if (mayBuild && BlockRegistries.INTERACTIVE_MAY_BUILD.get().get(blockState)) {
                return false;
            }
        }

        session.useItem(packet.getHand() == HandSlot.MAINHAND ? Hand.MAIN_HAND : Hand.OFF_HAND, rotation);
        return true;
    }

    /**
     * The rotation that looks from the eye at the clicked point, pulled slightly into the block. A Java server traces the
     * ray of an item use from its own player position, which lags the client by up to a tick, and from the rotation it is
     * sent, so aiming from that position makes the ray hit the block the client clicked.
     *
     * @return the rotation as (pitch, yaw)
     */
    static Vector2f rotationTowards(Vector3f eyePosition, Vector3i blockPosition, float cursorX, float cursorY, float cursorZ) {
        double dx = blockPosition.getX() + Math.clamp(cursorX, 0.01f, 0.99f) - eyePosition.getX();
        double dy = blockPosition.getY() + Math.clamp(cursorY, 0.01f, 0.99f) - eyePosition.getY();
        double dz = blockPosition.getZ() + Math.clamp(cursorZ, 0.01f, 0.99f) - eyePosition.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(Math.atan2(-dy, Math.sqrt(dx * dx + dz * dz)));
        return Vector2f.from(pitch, yaw);
    }

    /*
     * In Bedrock Edition behavior(scaffolding-style bridging), the cursor position (packet.getClickPosition())
     * is based on the player's foot position.
     *
     * When performing speed bridging (running/jumping while placing blocks), if there is a wall ahead,
     * and the last 1–3 blocks are about to touch or are already touching the wall, the click position
     * in that direction may become values like -1, -1.5, -2, 2, or 3.
     *
     * However, the normal max range should be between -0.5 and 1.5 (in java server that will not cancel place), so a temporary restriction is applied.
     *
     * This is a temporary fix, but I don’t have a better idea for now...
     *
     * Test with client version: 1.21.5x, 1.21.9x, 26.21.
     */
    private float fixCursorValue(float value) {
        if (value <= -0.5f) {
            return -0.25f;
        } else if (value >= 2.0f) {
            return 1.25f;
        } else {
            return value;
        }
    }
}
