/*
 * Copyright (c) 2019-2022 GeyserMC. http://geysermc.org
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

package org.geysermc.geyser.translator.protocol.bedrock.entity.player;

import org.cloudburstmc.math.vector.Vector3d;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityLinkData;
import org.cloudburstmc.protocol.bedrock.packet.InteractPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetEntityLinkPacket;
import org.geysermc.geyser.entity.type.ChestBoatEntity;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.entity.type.living.animal.horse.AbstractHorseEntity;
import org.geysermc.geyser.entity.type.living.animal.nautilus.AbstractNautilusEntity;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.geyser.translator.protocol.Translator;
import org.geysermc.geyser.util.InventoryUtils;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PlayerState;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundAttackPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundInteractPacket;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.player.ServerboundPlayerCommandPacket;

import java.util.concurrent.TimeUnit;

@Translator(packet = InteractPacket.class)
public class BedrockInteractTranslator extends PacketTranslator<InteractPacket> {

    @Override
    public void translate(GeyserSession session, InteractPacket packet) {
        Entity entity;
        if (packet.getRuntimeEntityId() == session.getPlayerEntity().geyserId()) {
            //Player is not in entity cache
            entity = session.getPlayerEntity();
        } else {
            entity = session.getEntityCache().getEntityByGeyserId(packet.getRuntimeEntityId());
        }
        if (entity == null)
            return;

        switch (packet.getAction()) {
            case INTERACT:
                if (GameProtocol.is26_70orHigher(session.protocolVersion())) {
                    // We need to know if an item can or cannot be used
                    Hand[] handsUsed;
                    GeyserItemStack mainStack = session.getPlayerInventory().getItemInHand();
                    if (!session.getWorldCache().hasCooldown(mainStack) && entity.interact(Hand.MAIN_HAND).consumesAction()) {
                        handsUsed = new Hand[]{Hand.MAIN_HAND};
                    } else {
                        // A java client sends both if it fails or the offhand succeeded, so we don't need to check
                        handsUsed = new Hand[]{Hand.MAIN_HAND, Hand.OFF_HAND};
                    }

                    for (Hand hand : handsUsed) {
                        ServerboundInteractPacket interactPacket = new ServerboundInteractPacket(entity.getEntityId(),
                            hand, Vector3d.ZERO, session.isSneaking());
                        session.sendDownstreamGamePacket(interactPacket);
                    }
                } else {
                    if (session.getPlayerInventory().getItemInHand().is(Items.SHIELD)) {
                        break;
                    }
                    ServerboundInteractPacket interactPacket = new ServerboundInteractPacket(entity.getEntityId(),
                        Vector3d.ZERO, session.isSneaking());
                    session.sendDownstreamGamePacket(interactPacket);
                }
                break;
            case DAMAGE:
                ServerboundAttackPacket attackPacket = new ServerboundAttackPacket(entity.getEntityId());
                session.sendDownstreamGamePacket(attackPacket);
                break;
            case LEAVE_VEHICLE:
                // Reset steering to avoid these accidentally triggering session#isHandsBusy
                session.setSteeringLeft(false);
                session.setSteeringRight(false);

                Entity currentVehicle = session.getPlayerEntity().getVehicle();
                if (currentVehicle != null) {
                    session.setShouldSendSneak(true);

                    session.setMountVehicleScheduledFuture(session.scheduleInEventLoop(() -> {
                        if (session.getPlayerEntity().getVehicle() == null) {
                            return;
                        }

                        long vehicleBedrockId = currentVehicle.geyserId();
                        if (session.getPlayerEntity().getVehicle().geyserId() == vehicleBedrockId) {
                            // The Bedrock client, as of 1.19.51, dismounts on its end. The server may not agree with this.
                            // If the server doesn't agree with our dismount (sends a packet saying we dismounted),
                            // then remount the player.
                            SetEntityLinkPacket linkPacket = new SetEntityLinkPacket();
                            linkPacket.setEntityLink(new EntityLinkData(vehicleBedrockId, session.getPlayerEntity().geyserId(), EntityLinkData.Type.PASSENGER, true, false, 0f));
                            session.sendUpstreamPacket(linkPacket);
                        }
                    }, 1, TimeUnit.SECONDS));
                }
                break;
            case MOUSEOVER:
                // Handle the buttons for mobile - "Mount", etc; and the suggestions for console - "ZL: Mount", etc
                if (packet.getRuntimeEntityId() != 0) {
                    Entity interactEntity = session.getEntityCache().getEntityByGeyserId(packet.getRuntimeEntityId());
                    session.setMouseoverEntity(interactEntity);
                    if (interactEntity == null) {
                        return;
                    }

                    interactEntity.updateInteractiveTag();
                } else {
                    if (session.getMouseoverEntity() != null) {
                        session.setMouseoverEntity(null);
                        // 26.70+ clients set the interactive tag and the interaction hand themselves while they aim at
                        // nothing. They also send this when another player's held item changes, while still aiming
                        // at an entity, so clearing them here could hide the hand of an interaction that is possible.
                        if (!GameProtocol.is26_70orHigher(session.protocolVersion())) {
                            // No interactive tag should be sent
                            session.getPlayerEntity().getMetadata().put(EntityDataTypes.INTERACT_TEXT, "");
                            session.getPlayerEntity().updateBedrockMetadata();
                        }
                    }
                }
                break;
            case OPEN_INVENTORY:
                if (session.getInventoryHolder() == null) {
                    Entity ridingEntity = session.getPlayerEntity().getVehicle();
                    if (ridingEntity instanceof AbstractHorseEntity || ridingEntity instanceof AbstractNautilusEntity || ridingEntity instanceof ChestBoatEntity) {
                        // This mob has an inventory of its own that we should open instead.
                        ServerboundPlayerCommandPacket openVehicleWindowPacket = new ServerboundPlayerCommandPacket(session.getPlayerEntity().getEntityId(), PlayerState.OPEN_VEHICLE_INVENTORY);
                        session.sendDownstreamGamePacket(openVehicleWindowPacket);
                    } else {
                        InventoryUtils.openInventory(session.getPlayerInventoryHolder());
                    }
                }
        }
    }
}
