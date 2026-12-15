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

package org.geysermc.geyser.gametest.client;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.UpdateInterval;
import net.minecraft.world.entity.animal.equine.AbstractChestedHorse;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.geysermc.geyser.gametest.util.ClickSetup;
import org.geysermc.geyser.gametest.util.GameTestSession;
import org.geysermc.geyser.gametest.util.NetworkUtil;
import org.geysermc.geyser.gametest.util.PredictionTally;
import org.geysermc.geyser.gametest.util.PredictionTally.KnownMismatch;
import org.geysermc.geyser.registry.Registries;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.protocol.PacketTranslator;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;

import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * Checks Geyser's prediction of a Java client's entity click (Entity#predictInteractionHand and each hand's
 * Entity#interactAt/#interact) against Player#interactOn and the hand order of Minecraft#startUseItem, run by a real
 * client. Both sides learn about each entity from the packets a server sends when a client starts tracking it.
 */
public class EntityInteractionClientTest implements FabricClientGameTest {
    private static final List<GameType> GAME_TYPES = List.of(GameType.SURVIVAL, GameType.CREATIVE, GameType.ADVENTURE);

    /**
     * Disagreements where Geyser is wrong, until its entity interactions are fixed.
     */
    private static final List<KnownMismatch> KNOWN_MISMATCHES = List.of();

    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksDownload();
            TestServerContext server = world.getServer();
            Checker checker = context.computeOnClient(Checker::new);
            for (Variant variant : server.computeOnServer(EntityInteractionClientTest::variants)) {
                List<Packet<ClientGamePacketListener>> packets = server.computeOnServer(minecraftServer -> pairingPackets(variant, minecraftServer.overworld()));
                context.runOnClient(_ -> checker.check(variant, packets));
                // Clears the particles of the interactions
                context.waitTick();
            }
            String failure = checker.tally.report("EntityInteraction");
            if (failure != null) {
                throw new AssertionError(failure);
            }
        }
    }

    /**
     * What the server tells a client about the entity when the client starts tracking it.
     */
    private static List<Packet<ClientGamePacketListener>> pairingPackets(Variant variant, ServerLevel level) {
        Entity entity = variant.type().create(level, EntitySpawnReason.COMMAND);
        variant.setup().accept(entity, new ClickSetup(GameType.SURVIVAL, ItemStack.EMPTY, ItemStack.EMPTY, false, 20).javaPlayer(level));
        List<Packet<ClientGamePacketListener>> packets = new ObjectArrayList<>();
        // The update interval, synchronizer and player aren't used for these packets
        new ServerEntity(level, entity, UpdateInterval.NEVER, false, null).sendPairingData(null, packets::add);
        return packets;
    }

    private record Variant(String name, EntityType<?> type, BiConsumer<Entity, Player> setup) {
        @Override
        public String toString() {
            return BuiltInRegistries.ENTITY_TYPE.getKey(type) + (name.isEmpty() ? "" : "[" + name + "]");
        }
    }

    /**
     * Every entity type, plus the states its interactions branch on: baby, tamed by the player or someone else,
     * saddled, with a chest, sheared.
     */
    private static List<Variant> variants(MinecraftServer server) {
        ServerLevel level = server.overworld();
        List<Variant> variants = new ObjectArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            // A range of 0: never sent to clients (markers)
            if (!type.isEnabled(level.enabledFeatures()) || type.clientTrackingRange() == 0) {
                continue;
            }
            Entity sample = type.create(level, EntitySpawnReason.COMMAND);
            if (sample == null) {
                continue;
            }
            variants.add(new Variant("", type, (_, _) -> {}));
            if (sample instanceof AgeableMob) {
                variants.add(new Variant("baby", type, (entity, _) -> ((AgeableMob) entity).setBaby(true)));
            }
            if (sample instanceof TamableAnimal) {
                variants.add(new Variant("tamed", type, (entity, player) -> ((TamableAnimal) entity).tame(player)));
                variants.add(new Variant("tamed_by_other", type, (entity, _) -> {
                    ((TamableAnimal) entity).setTame(true, false);
                    ((TamableAnimal) entity).setOwnerReference(EntityReference.of(UUID.randomUUID()));
                }));
            }
            if (sample instanceof AbstractHorse) {
                variants.add(new Variant("tamed", type, (entity, player) -> tameHorse(entity, player)));
            }
            if (sample instanceof AbstractChestedHorse) {
                variants.add(new Variant("tamed_chested", type, (entity, player) -> {
                    tameHorse(entity, player);
                    ((AbstractChestedHorse) entity).setChest(true);
                }));
            }
            if (sample instanceof LivingEntity living && living.isEquippableInSlot(new ItemStack(Items.SADDLE), EquipmentSlot.SADDLE)) {
                variants.add(new Variant("saddled", type, (entity, player) -> {
                    if (entity instanceof AbstractHorse) {
                        tameHorse(entity, player);
                    }
                    ((LivingEntity) entity).setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
                }));
            }
            if (sample instanceof Sheep) {
                variants.add(new Variant("sheared", type, (entity, _) -> ((Sheep) entity).setSheared(true)));
            }
            sample.discard();
        }
        return variants;
    }

    private static void tameHorse(Entity entity, Player player) {
        ((AbstractHorse) entity).setTamed(true);
        ((AbstractHorse) entity).setOwner(player);
    }

    private static List<ItemStack> itemsToTest() {
        ItemStack nameTag = new ItemStack(Items.NAME_TAG);
        nameTag.set(DataComponents.CUSTOM_NAME, Component.literal("Name"));
        return List.of(ItemStack.EMPTY, new ItemStack(Items.WHEAT), new ItemStack(Items.WHEAT_SEEDS), new ItemStack(Items.BUCKET),
            new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.SHEARS), new ItemStack(Items.SADDLE), new ItemStack(Items.LEAD),
            nameTag, new ItemStack(Items.NAME_TAG), new ItemStack(Items.DYE.red()), new ItemStack(Items.PIG_SPAWN_EGG),
            new ItemStack(Items.COOKED_BEEF), new ItemStack(Items.GOLDEN_APPLE), new ItemStack(Items.GOLDEN_CARROT),
            new ItemStack(Items.COD), new ItemStack(Items.BONE), new ItemStack(Items.GLASS_BOTTLE), new ItemStack(Items.BOWL),
            new ItemStack(Items.IRON_INGOT), new ItemStack(Items.CHEST), new ItemStack(Items.IRON_HORSE_ARMOR),
            new ItemStack(Items.CARPET.white()), new ItemStack(Items.CARROT_ON_A_STICK), new ItemStack(Items.SNOWBALL),
            new ItemStack(Items.STICK), new ItemStack(Items.BRUSH), new ItemStack(Items.DIRT), new ItemStack(Items.POPPY));
    }

    /**
     * What the offhand holds while the main hand holds each item.
     */
    private static List<ItemStack> offhandItems() {
        return List.of(ItemStack.EMPTY, new ItemStack(Items.WHEAT), new ItemStack(Items.LEAD), new ItemStack(Items.SHEARS),
            new ItemStack(Items.SADDLE));
    }

    private static final class Checker {
        private static final Method PREDICT_INTERACTION_HAND;

        static {
            try {
                PREDICT_INTERACTION_HAND = org.geysermc.geyser.entity.type.Entity.class.getDeclaredMethod("predictInteractionHand");
                PREDICT_INTERACTION_HAND.setAccessible(true);
            } catch (NoSuchMethodException exception) {
                throw new IllegalStateException(exception);
            }
        }

        private final ClientLevel level;
        private final ClientGamePacketListener connection;
        private final MinecraftServer server;
        private final GeyserSession session;
        private final ProtocolInfo<ClientGamePacketListener> protocol;
        private final PredictionTally tally = new PredictionTally(KNOWN_MISMATCHES);
        private final List<ItemStack> items = itemsToTest();
        private final List<ItemStack> offhandItems = offhandItems();

        private Checker(Minecraft client) {
            this.level = client.level;
            this.connection = client.getConnection();
            this.server = client.getSingleplayerServer();
            this.session = GameTestSession.create(server);
            this.protocol = GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(level.registryAccess()));
        }

        private void check(Variant variant, List<Packet<ClientGamePacketListener>> packets) {
            String subject = variant.toString();
            org.geysermc.geyser.entity.type.Entity geyserEntity = null;
            try {
                Entity sample = spawn(packets);
                packets.forEach(this::translate);
                geyserEntity = session.getEntityCache().getEntityByJavaId(sample.getId());
                sample.discard();
                if (geyserEntity == null) {
                    tally.skip(subject, "Geyser doesn't spawn it");
                    return;
                }
                for (ItemStack main : items) {
                    for (ItemStack off : offhandItems) {
                        boolean anyFood = main.has(DataComponents.FOOD);
                        for (GameType gameType : GAME_TYPES) {
                            for (boolean sneaking : new boolean[] {false, true}) {
                                for (int food : anyFood ? new int[] {20, 10} : new int[] {20}) {
                                    checkClick(variant, packets, geyserEntity, new ClickSetup(gameType, main, off, sneaking, food));
                                }
                            }
                        }
                    }
                    // The item in the offhand only
                    for (GameType gameType : GAME_TYPES) {
                        for (boolean sneaking : new boolean[] {false, true}) {
                            checkClick(variant, packets, geyserEntity, new ClickSetup(gameType, ItemStack.EMPTY, main, sneaking, 20));
                        }
                    }
                }
            } catch (RuntimeException exception) {
                tally.skip(subject, exception);
            } finally {
                if (geyserEntity != null) {
                    session.getEntityCache().removeEntity(geyserEntity);
                }
            }
        }

        /**
         * Spawns the entity on the client, with the client's own packet handling.
         */
        private Entity spawn(List<Packet<ClientGamePacketListener>> packets) {
            packets.forEach(packet -> packet.handle(connection));
            return level.getEntity(((ClientboundAddEntityPacket) packets.getFirst()).getId());
        }

        @SuppressWarnings("unchecked")
        private void translate(Packet<?> mojang) {
            org.geysermc.mcprotocollib.network.packet.Packet packet = NetworkUtil.mojangToGeyserPacket(protocol, mojang);
            ((PacketTranslator<org.geysermc.mcprotocollib.network.packet.Packet>) Registries.JAVA_PACKET_TRANSLATORS.get(packet.getClass())).translate(session, packet);
        }

        private void checkClick(Variant variant, List<Packet<ClientGamePacketListener>> packets, org.geysermc.geyser.entity.type.Entity geyserEntity, ClickSetup setup) {
            try {
                compareClick(variant, packets, geyserEntity, setup);
            } catch (RuntimeException exception) {
                tally.skip(variant + " with " + ClickSetup.describe(setup.mainHand()) + " + " + ClickSetup.describe(setup.offhand()), exception);
            }
        }

        private void compareClick(Variant variant, List<Packet<ClientGamePacketListener>> packets, org.geysermc.geyser.entity.type.Entity geyserEntity, ClickSetup setup) {
            String subject = variant.toString();
            boolean main = javaInteracts(packets, setup, InteractionHand.MAIN_HAND);
            boolean off = javaInteracts(packets, setup, InteractionHand.OFF_HAND);

            setup.applyTo(session, server);
            Supplier<String> context = () -> subject + " " + setup;
            String mainItem = ClickSetup.describe(setup.mainHand());
            String offItem = ClickSetup.describe(setup.offhand());
            tally.compare("interact", subject, mainItem + " main", geyserInteracts(geyserEntity, Hand.MAIN_HAND), String.valueOf(main), context);
            tally.compare("interact", subject, offItem + " off", geyserInteracts(geyserEntity, Hand.OFF_HAND), String.valueOf(off), context);

            // Minecraft#startUseItem: the first hand whose entity click succeeds. The main hand's item use, which comes
            // before the offhand's entity click, isn't part of the prediction: the Bedrock client takes that step itself.
            String javaHand = main ? "MAIN_HAND" : off ? "OFF_HAND" : "none";
            Hand predicted = predictInteractionHand(geyserEntity);
            tally.compare("predictInteractionHand", subject,
                mainItem + " + " + offItem, predicted == null ? "none" : predicted.name(), javaHand, context);
        }

        private boolean javaInteracts(List<Packet<ClientGamePacketListener>> packets, ClickSetup setup, InteractionHand hand) {
            Entity entity = spawn(packets);
            try {
                Player player = setup.javaPlayer(level);
                player.snapTo(entity.position().add(0, 0, 2), 180, 0);
                Vec3 location = new Vec3(0, entity.getBbHeight() / 2, 0);
                // MultiPlayerGameMode#interact; Minecraft#startUseItem stops only on a success
                return player.interactOn(entity, hand, location) instanceof InteractionResult.Success;
            } finally {
                entity.discard();
            }
        }

        private String geyserInteracts(org.geysermc.geyser.entity.type.Entity entity, Hand hand) {
            session.setPredictingInteraction(true);
            try {
                return String.valueOf(entity.interactAt(hand).consumesAction() || entity.interact(hand).consumesAction());
            } finally {
                session.setPredictingInteraction(false);
            }
        }

        private static @Nullable Hand predictInteractionHand(org.geysermc.geyser.entity.type.Entity entity) {
            try {
                return (Hand) PREDICT_INTERACTION_HAND.invoke(entity);
            } catch (ReflectiveOperationException exception) {
                throw new IllegalStateException(exception);
            }
        }
    }
}
