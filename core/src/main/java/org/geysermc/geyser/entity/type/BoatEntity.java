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

package org.geysermc.geyser.entity.type;

import lombok.Getter;
import org.cloudburstmc.math.GenericMath;
import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.cloudburstmc.protocol.bedrock.packet.MoveEntityAbsolutePacket;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.vehicle.BoatVehicleComponent;
import org.geysermc.geyser.entity.vehicle.ClientVehicle;
import org.geysermc.geyser.entity.vehicle.VehicleComponent;
import org.geysermc.geyser.level.block.BlockStateValues;
import org.geysermc.geyser.util.InteractionResult;
import org.geysermc.geyser.util.InteractiveTag;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.BooleanEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.packet.ingame.serverbound.level.ServerboundPaddleBoatPacket;

public class BoatEntity extends Entity implements Tickable, Leashable, ClientVehicle {

    /**
     * Required when IS_BUOYANT is sent in order for boats to work in the water. <br>
     *
     * Taken from BDS 1.16.200, with the modification of <code>simulate_waves</code> since Java doesn't bob the boat up and down
     * like Bedrock.
     */
    private static final String BUOYANCY_DATA = "{\"apply_gravity\":true,\"base_buoyancy\":1.0,\"big_wave_probability\":0.02999999932944775," +
            "\"big_wave_speed\":10.0,\"drag_down_on_buoyancy_removed\":0.0,\"liquid_blocks\":[\"minecraft:water\"," +
            "\"minecraft:flowing_water\"],\"simulate_waves\":false}";

    private final BoatVehicleComponent vehicleComponent = new BoatVehicleComponent(this, 0);

    private boolean isPaddlingLeft;
    private float paddleTimeLeft;
    private boolean isPaddlingRight;
    private float paddleTimeRight;
    private boolean doTick;

    /**
     * Saved for using the "pick" functionality on a boat.
     */
    @Getter
    protected final BoatVariant variant;

    private long leashHolderBedrockId = -1;

    /**
     * MojMap AbstractBoat#outOfControlTicks: how long water has covered the top of the boat
     */
    private int outOfControlTicks;

    // This is the best value, I can't really found any value that doesn't look choppy and laggy or that is not too slow, blame bedrock.
    private final float ROWING_SPEED = 0.04f;

    public BoatEntity(EntitySpawnContext context, BoatVariant variant) {
        super(context);
        // Initial rotation is incorrect
        setYaw(yaw + 90);
        setPitch(0);
        setHeadYaw(headYaw + 90);
        this.variant = variant;

        metadata.put(EntityDataTypes.VARIANT, variant.ordinal());

        // Required to be able to move on land 1.16.200+ or apply gravity not in the water 1.16.100+
        metadata.put(EntityDataTypes.IS_BUOYANT, true);
        metadata.put(EntityDataTypes.BUOYANCY_DATA, BUOYANCY_DATA);;
    }

    @Override
    protected void initializeMetadata() {
        super.initializeMetadata();
        // Without this flag you cant stand on boats
        setFlag(EntityFlag.COLLIDABLE, true);
    }

    @Override
    public void moveAbsoluteRaw(Vector3f position, float yaw, float pitch, float headYaw, boolean isOnGround, boolean teleported) {
        // We don't include the rotation (y) as it causes the boat to appear sideways
        setPosition(position);
        setYaw(yaw + 90);
        setHeadYaw(yaw + 90);
        setOnGround(isOnGround);

        MoveEntityAbsolutePacket moveEntityPacket = new MoveEntityAbsolutePacket();
        moveEntityPacket.setRuntimeEntityId(geyserId);
        moveEntityPacket.setPosition(bedrockPosition());
        moveEntityPacket.setRotation(bedrockRotation());
        moveEntityPacket.setOnGround(isOnGround);
        moveEntityPacket.setTeleported(teleported);

        session.sendUpstreamPacket(moveEntityPacket);
    }

    @Override
    public void moveRelativeRaw(double relX, double relY, double relZ, float yaw, float pitch, float headYaw, boolean isOnGround) {
        super.moveRelativeRaw(relX, relY, relZ, yaw, 0, yaw, isOnGround);
    }

    @Override
    public void updatePositionAndRotation(double moveX, double moveY, double moveZ, float yaw, float pitch, boolean isOnGround) {
        moveRelative(moveX, moveY, moveZ, yaw + 90, 0, 0, isOnGround);
    }

    @Override
    public void updateRotation(float yaw, float pitch, boolean isOnGround) {
        moveRelativeRaw(0, 0, 0, yaw + 90, 0, 0, isOnGround);
    }

    public void setPaddlingLeft(BooleanEntityMetadata entityMetadata) {
        isPaddlingLeft = entityMetadata.getPrimitiveValue();
        if (!isPaddlingLeft) {
            paddleTimeLeft = 0.0f;
            metadata.put(EntityDataTypes.ROW_TIME_LEFT, 0.0f);
        }
    }

    public void setPaddlingRight(BooleanEntityMetadata entityMetadata) {
        isPaddlingRight = entityMetadata.getPrimitiveValue();
        if (!isPaddlingRight) {
            paddleTimeRight = 0.0f;
            metadata.put(EntityDataTypes.ROW_TIME_RIGHT, 0.0f);
        }
    }

    @Override
    public void setLeashHolderBedrockId(long bedrockId) {
        this.leashHolderBedrockId = bedrockId;
        metadata.put(EntityDataTypes.LEASH_HOLDER, bedrockId);
    }

    @Override
    protected InteractiveTag testInteraction(Hand hand) {
        InteractiveTag tag = super.testInteraction(hand);
        if (tag != InteractiveTag.NONE) {
            return tag;
        }
        if (session.isSneaking() || isOutOfControl()) {
            return InteractiveTag.NONE;
        } else if (passengers.size() < getMaxPassengers()) {
            return InteractiveTag.RIDE_BOAT;
        } else {
            return InteractiveTag.NONE;
        }
    }

    protected int getMaxPassengers() {
        return 2;
    }

    @Override
    public InteractionResult interact(Hand hand) {
        InteractionResult result = super.interact(hand);
        if (result != InteractionResult.PASS) {
            return result;
        }
        if (session.isSneaking() || isOutOfControl()) {
            return InteractionResult.PASS;
        } else {
            return InteractionResult.SUCCESS;
        }
    }

    /**
     * Players can't board a boat whose top has been under water for 60 ticks
     */
    protected final boolean isOutOfControl() {
        return outOfControlTicks >= 60;
    }

    /**
     * MojMap AbstractBoat#isUnderwater: whether water covers the top of the boat in any column it spans
     */
    private boolean isTopUnderWater() {
        return isWaterAbove(GenericMath.floor(position.getX() - getBoundingBoxWidth() / 2), GenericMath.ceil(position.getX() + getBoundingBoxWidth() / 2),
            GenericMath.floor(position.getZ() - getBoundingBoxWidth() / 2), GenericMath.ceil(position.getZ() + getBoundingBoxWidth() / 2));
    }

    /**
     * Whether water covers the top of the boat in the column of its center, where its eyes are (MojMap
     * AbstractBoat#canAddPassenger checks Entity#isEyeInFluid). Boats' eyes are at the top of the boat.
     */
    protected final boolean isEyeInWater() {
        int x = GenericMath.floor(position.getX());
        int z = GenericMath.floor(position.getZ());
        return isWaterAbove(x, x + 1, z, z + 1);
    }

    private boolean isWaterAbove(int minX, int maxX, int minZ, int maxZ) {
        double top = position.getY() + getBoundingBoxHeight() + 0.001;
        int maxY = GenericMath.ceil(top);
        for (int x = minX; x < maxX; x++) {
            for (int y = GenericMath.floor(position.getY() + getBoundingBoxHeight()); y < maxY; y++) {
                for (int z = minZ; z < maxZ; z++) {
                    double waterHeight = BlockStateValues.getWaterHeight(session.getGeyser().getWorldManager().getBlockAt(session, x, y, z));
                    if (waterHeight < 0) {
                        continue;
                    }
                    // MojMap FluidState#getHeight: a full block below more water, otherwise at most 8/9
                    if (BlockStateValues.getWaterHeight(session.getGeyser().getWorldManager().getBlockAt(session, x, y + 1, z)) >= 0) {
                        waterHeight = 1;
                    } else {
                        waterHeight = Math.min(waterHeight, 8.0 / BlockStateValues.NUM_FLUID_LEVELS);
                    }
                    if (top < y + waterHeight) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public void tick() {
        boolean wasOutOfControl = isOutOfControl();
        // shortcut: a boat that sank far away only starts its 60 ticks once the player is within 16 blocks; count for
        // all boats if that ever shows up as a wrong "Ride" button
        boolean nearby = position.distanceSquared(session.getPlayerEntity().position()) < 16 * 16;
        outOfControlTicks = nearby && isTopUnderWater() ? outOfControlTicks + 1 : 0;
        if (wasOutOfControl != isOutOfControl()) {
            session.updateInteractiveTag(this);
        }

        // Java sends simply "true" and "false" (is_paddling_left), Bedrock keeps sending packets as you're rowing
        if (session.getPlayerEntity().getVehicle() == this) {
            // For packet timing accuracy, we'll send the packets here, as that's what Java Edition 1.21.3 does.
            ServerboundPaddleBoatPacket steerPacket = new ServerboundPaddleBoatPacket(session.isSteeringLeft(), session.isSteeringRight());
            session.sendDownstreamGamePacket(steerPacket);

            // If the vehicle is not controlled by the client, then we will have to send the client the rowing time else the animation won't play!
            if (session.isInClientPredictedVehicle()) {
                return;
            }
        }

        doTick = !doTick; // Run every other tick
        if (!doTick || passengers.isEmpty()) {
            return;
        }

        Entity rower = passengers.getFirst();
        if (rower == null) {
            return;
        }

        if (isPaddlingLeft) {
            paddleTimeLeft += ROWING_SPEED;
            metadata.put(EntityDataTypes.ROW_TIME_LEFT, paddleTimeLeft);
        }
        if (isPaddlingRight) {
            paddleTimeRight += ROWING_SPEED;
            metadata.put(EntityDataTypes.ROW_TIME_RIGHT, paddleTimeRight);
        }

        if (isPaddlingLeft || isPaddlingRight) {
            updateBedrockMetadata();
        }
    }

    @Override
    public long leashHolderBedrockId() {
        return this.leashHolderBedrockId;
    }

    @Override
    public VehicleComponent<?> getVehicleComponent() {
        return this.vehicleComponent;
    }

    @Override
    public Vector3f getRiddenInput(Vector2f input) {
        return Vector3f.ZERO;
    }

    @Override
    public float getVehicleSpeed() {
        return 0;
    }

    @Override
    public boolean canSimulateMovement() {
        return !session.isInClientPredictedVehicle() && !passengers.isEmpty() && this.session.getPlayerEntity() == passengers.getFirst();
    }

    /**
     * Ordered by Bedrock ordinal
     */
    public enum BoatVariant {
        OAK,
        SPRUCE,
        BIRCH,
        JUNGLE,
        ACACIA,
        DARK_OAK,
        MANGROVE,
        BAMBOO,
        CHERRY,
        PALE_OAK,
        POPLAR;

        BoatVariant() {}
    }
}
