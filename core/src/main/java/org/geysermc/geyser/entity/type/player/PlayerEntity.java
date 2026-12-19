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

package org.geysermc.geyser.entity.type.player;

import lombok.Getter;
import lombok.Setter;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityLinkData;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.packet.PlayerListPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetEntityLinkPacket;
import org.cloudburstmc.protocol.bedrock.packet.UpdateAttributesPacket;
import org.geysermc.geyser.GeyserImpl;
import org.geysermc.geyser.api.entity.type.player.GeyserPlayerEntity;
import org.geysermc.geyser.entity.VanillaEntities;
import org.geysermc.geyser.entity.attribute.GeyserAttributeType;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.type.Entity;
import org.geysermc.geyser.entity.type.living.animal.tameable.ParrotEntity;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.level.physics.Axis;
import org.geysermc.geyser.level.physics.BoundingBox;
import org.geysermc.geyser.scoreboard.Team;
import org.geysermc.geyser.util.GliderUtils;
import org.geysermc.geyser.util.PlayerListUtils;
import org.geysermc.mcprotocollib.auth.GameProfile;
import org.geysermc.mcprotocollib.protocol.data.game.entity.EquipmentSlot;
import org.geysermc.mcprotocollib.auth.texture.Texture;
import org.geysermc.mcprotocollib.auth.texture.TextureType;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.EntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.Pose;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.FloatEntityMetadata;

import java.util.Collections;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Getter @Setter
public class PlayerEntity extends AvatarEntity implements GeyserPlayerEntity {

    /**
     * Saves the parrot currently on the player's left shoulder; otherwise null
     */
    private @Nullable ParrotEntity leftParrot;
    /**
     * Saves the parrot currently on the player's right shoulder; otherwise null
     */
    private @Nullable ParrotEntity rightParrot;

    /**
     * Whether this player is currently listed.
     */
    private boolean listed = false;

    private boolean spectator;

    public PlayerEntity(EntitySpawnContext context, GameProfile profile) {
        super(context, profile.getName());
        this.customNameVisible = true;
        try {
            this.textures = profile.getTextures(true);
        } catch (Exception e) {
            GeyserImpl.getInstance().getLogger().debug("Error loading textures for profile %s! Got: %s", profile, e);
            this.textures = null;
        }
    }

    public PlayerEntity(EntitySpawnContext context, String username, @Nullable Map<TextureType, Texture> textureMap) {
        super(context, username);
        this.customNameVisible = true;
        this.textures = textureMap;
    }

    @Override
    protected void initializeMetadata() {
        super.initializeMetadata();

        // Since 1.20.60, the nametag does not show properly if this is not set :/
        // The nametag does disappear properly when the player is invisible though.
        setNametagAlwaysShow(true);
    }

    @Override
    public void despawnEntity() {
        super.despawnEntity();

        // Remove the entries if limited entries are desired
        // While we do not explicitly list players, the skin loading code would
        // send the player list entry after fetching the skin sent by the Java server.
        if (PlayerListUtils.shouldLimitPlayerListEntries(session)) {
            PlayerListPacket packet = new PlayerListPacket();
            PlayerListPacket.Entry entry = new PlayerListPacket.Entry(getTabListUuid());
            entry.setAction(PlayerListPacket.Action.REMOVE);
            packet.getEntries().add(entry);
            packet.setAction(PlayerListPacket.Action.REMOVE);
            session.sendUpstreamPacket(packet);
        }

        // Since we re-use player entities: Clear flags, held item, etc
        this.resetMetadata();
        this.nametag = username;

        this.equipment.clear();
    }

    @Override
    protected ItemData translateEquipment(GeyserItemStack stack, EquipmentSlot slot) {
        ItemData item = super.translateEquipment(stack, slot);
        return slot == EquipmentSlot.CHESTPLATE ? GliderUtils.toBedrockChest(session, stack, item) : item;
    }

    public void resetMetadata() {
        // Reset all metadata to their default values
        // This is used when a player respawns
        this.flags.clear();
        this.initializeMetadata();

        // Explicitly reset all metadata not handled by initializeMetadata
        setParrot(OptionalInt.empty(), true);
        setParrot(OptionalInt.empty(), false);
    }

    public void sendPlayer() {
        if (session.getEntityCache().getPlayerEntity(uuid) == null) {
            GeyserImpl.getInstance().getLogger().warning("Attempted to spawn player, but player could not be found in entity cache!");
            return;
        }

        session.getEntityCache().spawnEntity(this);
    }

    @Override
    public void moveAbsoluteRaw(Vector3f position, float yaw, float pitch, float headYaw, boolean isOnGround, boolean teleported) {
        super.moveAbsoluteRaw(position, yaw, pitch, headYaw, isOnGround, teleported);
        if (leftParrot != null) {
            leftParrot.moveAbsoluteRaw(position, yaw, pitch, headYaw, true, teleported);
        }
        if (rightParrot != null) {
            rightParrot.moveAbsoluteRaw(position, yaw, pitch, headYaw, true, teleported);
        }
    }

    @Override
    public void moveRelativeRaw(double relX, double relY, double relZ, float yaw, float pitch, float headYaw, boolean isOnGround) {
        super.moveRelativeRaw(relX, relY, relZ, yaw, pitch, headYaw, isOnGround);
        if (leftParrot != null) {
            leftParrot.moveRelativeRaw(relX, relY, relZ, yaw, pitch, headYaw, true);
        }
        if (rightParrot != null) {
            rightParrot.moveRelativeRaw(relX, relY, relZ, yaw, pitch, headYaw, true);
        }
    }

    public void setAbsorptionHearts(FloatEntityMetadata entityMetadata) {
        // Extra hearts - is not metadata but an attribute on Bedrock
        UpdateAttributesPacket attributesPacket = new UpdateAttributesPacket();
        attributesPacket.setRuntimeEntityId(geyserId);
        // Setting to a higher maximum since plugins/datapacks can probably extend the Bedrock soft limit
        attributesPacket.setAttributes(Collections.singletonList(
                GeyserAttributeType.ABSORPTION.getAttribute(entityMetadata.getPrimitiveValue())));
        session.sendUpstreamPacket(attributesPacket);
    }

    public void setLeftParrot(EntityMetadata<OptionalInt, ?> entityMetadata) {
        setParrot(entityMetadata.getValue(), true);
    }

    public void setRightParrot(EntityMetadata<OptionalInt, ?> entityMetadata) {
        setParrot(entityMetadata.getValue(), false);
    }

    /**
     * Sets the parrot occupying the shoulder. Bedrock Edition requires a full entity whereas Java Edition just
     * spawns it from the NBT data provided
     */
    protected void setParrot(OptionalInt variant, boolean isLeft) {
        if (variant.isPresent()) {
            if ((isLeft && leftParrot != null) || (!isLeft && rightParrot != null)) {
                // No need to update a parrot's data when it already exists
                return;
            }
            // The parrot is a separate entity in Bedrock, but part of the player entity in Java
            EntitySpawnContext context = EntitySpawnContext.inherited(session, VanillaEntities.PARROT, this, position());
            if (!context.callParrotEvent(this, variant.getAsInt(), !isLeft)) {
                GeyserImpl.getInstance().getLogger().debug(session, "Cancelled parrot spawn event!");
                return;
            }
            ParrotEntity parrot = new ParrotEntity(context);
            parrot.getMetadata().put(EntityDataTypes.VARIANT, variant.getAsInt());
            if (context.consumers() != null) {
                context.consumers().forEach(consumer -> consumer.accept(parrot));
            }
            parrot.spawnEntity();
            // Different position whether the parrot is left or right
            float offset = isLeft ? 0.4f : -0.4f;
            parrot.getMetadata().put(EntityDataTypes.SEAT_OFFSET, Vector3f.from(offset, -0.22, -0.1));
            parrot.getMetadata().put(EntityDataTypes.SEAT_LOCK_RIDER_ROTATION, true);
            parrot.updateBedrockMetadata();
            SetEntityLinkPacket linkPacket = new SetEntityLinkPacket();
            EntityLinkData.Type type = isLeft ? EntityLinkData.Type.RIDER : EntityLinkData.Type.PASSENGER;
            linkPacket.setEntityLink(new EntityLinkData(geyserId, parrot.geyserId(), type, false, false, 0f));
            // Delay, or else spawned-in players won't get the link
            // TODO: Find a better solution.
            session.scheduleInEventLoop(() -> session.sendUpstreamPacket(linkPacket), 500, TimeUnit.MILLISECONDS);
            if (isLeft) {
                leftParrot = parrot;
            } else {
                rightParrot = parrot;
            }
        } else {
            Entity parrot = isLeft ? leftParrot : rightParrot;
            if (parrot != null) {
                parrot.despawnEntity();
                if (isLeft) {
                    leftParrot = null;
                } else {
                    rightParrot = null;
                }
            }
        }
    }

    /**
     * Java's RemotePlayer pushes the local player after interpolating its position.
     * Bedrock doesn't apply that impulse for us.
     */
    public Vector3f addPushToSessionPlayer(Vector3f push, BoundingBox box) {
        if (this == session.getPlayerEntity() || spectator || !isAlive() || bedPosition != null) {
            return push;
        }

        double dx = box.getMiddleX() - position.getX();
        double dz = box.getMiddleZ() - position.getZ();
        double width = getBoundingBoxWidth() * attributeScale;
        if (Math.abs(dx) * 2 >= box.getSizeX() + width || Math.abs(dz) * 2 >= box.getSizeZ() + width
            || position.getY() >= box.getMax(Axis.Y)
            || position.getY() + getBoundingBoxHeight() * attributeScale <= box.getMin(Axis.Y)) {
            return push;
        }

        // Entity#push uses the largest horizontal component, not the Euclidean distance.
        double distance = Math.max(Math.abs(dx), Math.abs(dz));
        if (distance < 0.01F) {
            return push;
        }

        var scoreboard = session.getWorldCache().getScoreboard();
        Team localTeam = scoreboard.getTeamFor(session.getPlayerEntity().getUsername());
        if (!Team.canCollide(localTeam, scoreboard.getTeamFor(username))) {
            return push;
        }

        double root = Math.sqrt(distance);
        double strength = 0.05F * Math.min(1, 1 / root) / root;
        return push.add(dx * strength, 0, dz * strength);
    }

    @Override
    public String teamIdentifier() {
        return username;
    }

    @Override
    protected void setNametag(@Nullable String nametag, boolean applyTeamStyling) {
        // when applyTeamStyling, LivingEntity will call scoreboard code. After that
        // setNametag is called again with applyTeamStyling on false
        if (nametag == null && !applyTeamStyling) {
            // nametag = null means reset, so reset it back to username
            nametag = username;
        }
        super.setNametag(nametag, applyTeamStyling);
    }

    public void setUsername(String username) {
        this.username = username;
    }

    /**
     * @return the UUID that should be used when dealing with Bedrock's tab list.
     */
    public UUID getTabListUuid() {
        return uuid();
    }

    // From 1.21.8 code, should be correct since some pose should be prioritized.
    public Pose getDesiredPose() {
        if (this.getBedPosition() != null) {
            return Pose.SLEEPING;
        } else if (this.getFlag(EntityFlag.SWIMMING) || this.getFlag(EntityFlag.CRAWLING)) {
            return Pose.SWIMMING;
        } else if (this.getFlag(EntityFlag.GLIDING)) {
            return Pose.FALL_FLYING;
        } else if (this.getFlag(EntityFlag.DAMAGE_NEARBY_MOBS)) {
            return Pose.SPIN_ATTACK;
        } else {
            return this.getFlag(EntityFlag.SNEAKING) && !session.isFlying() ? Pose.SNEAKING : Pose.STANDING;
        }
    }
}
