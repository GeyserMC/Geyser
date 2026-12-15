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

package org.geysermc.geyser.entity.type;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.kyori.adventure.text.Component;
import org.checkerframework.checker.nullness.qual.NonNull;
import org.checkerframework.checker.nullness.qual.Nullable;
import org.cloudburstmc.math.vector.Vector2f;
import org.cloudburstmc.math.vector.Vector3f;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityDataTypes;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityEventType;
import org.cloudburstmc.protocol.bedrock.data.entity.EntityFlag;
import org.cloudburstmc.protocol.bedrock.packet.AddEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.EntityEventPacket;
import org.cloudburstmc.protocol.bedrock.packet.MoveEntityAbsolutePacket;
import org.cloudburstmc.protocol.bedrock.packet.MoveEntityDeltaPacket;
import org.cloudburstmc.protocol.bedrock.packet.RemoveEntityPacket;
import org.cloudburstmc.protocol.bedrock.packet.SetEntityDataPacket;
import org.geysermc.geyser.api.entity.data.GeyserEntityDataType;
import org.geysermc.geyser.api.entity.definition.GeyserEntityDefinition;
import org.geysermc.geyser.api.entity.property.BatchPropertyUpdater;
import org.geysermc.geyser.api.entity.property.GeyserEntityProperty;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.geysermc.geyser.entity.BedrockEntityDefinition;
import org.geysermc.geyser.entity.EntityTypeDefinition;
import org.geysermc.geyser.entity.EntitySpectateHelper;
import org.geysermc.geyser.entity.GeyserEntityDataManager;
import org.geysermc.geyser.entity.properties.GeyserEntityProperties;
import org.geysermc.geyser.entity.properties.GeyserEntityPropertyManager;
import org.geysermc.geyser.entity.properties.type.PropertyType;
import org.geysermc.geyser.entity.spawn.EntitySpawnContext;
import org.geysermc.geyser.entity.type.living.MobEntity;
import org.geysermc.geyser.entity.type.player.PlayerEntity;
import org.geysermc.geyser.entity.type.player.SessionPlayerEntity;
import org.geysermc.geyser.entity.vehicle.ClientVehicle;
import org.geysermc.geyser.entity.EntityDataBehaviorRegistry;
import org.geysermc.geyser.inventory.GeyserItemStack;
import org.geysermc.geyser.item.Items;
import org.geysermc.geyser.item.type.Item;
import org.geysermc.geyser.level.physics.BoundingBox;
import org.geysermc.geyser.network.bedrock.GameProtocol;
import org.geysermc.geyser.scoreboard.Team;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.translator.text.MessageTranslator;
import org.geysermc.geyser.util.ChunkUtils;
import org.geysermc.geyser.util.EntityUtils;
import org.geysermc.geyser.util.InteractionResult;
import org.geysermc.geyser.util.InteractiveTag;
import org.geysermc.geyser.util.MathUtils;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.EntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.Pose;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.BooleanEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.ByteEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.metadata.type.IntEntityMetadata;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.GameMode;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.Hand;
import org.geysermc.mcprotocollib.protocol.data.game.entity.type.EntityType;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

@Getter
@Setter
public class Entity implements GeyserEntity {
    /**
     * Data 141 when the player has no entity interaction to predict.
     */
    private static final byte NO_INTERACTION_HAND = 2;

    private static final boolean PRINT_ENTITY_SPAWN_DEBUG = Boolean.parseBoolean(System.getProperty("Geyser.PrintEntitySpawnDebug", "false"));

    protected final GeyserSession session;
    @Accessors(fluent = true)
    protected BedrockEntityDefinition bedrockDefinition;
    protected EntityTypeDefinition<?> javaDefinition;

    protected int entityId;
    @Accessors(fluent = true)
    @Setter(AccessLevel.NONE)
    protected long geyserId;
    @Accessors(fluent = true)
    protected UUID uuid;
    /**
     * Do not call this setter directly!
     * This will bypass the scoreboard and setting the metadata
     */
    @Setter(AccessLevel.NONE)
    protected String nametag = "";
    protected boolean customNameVisible;

    protected Vector3f position;
    protected Vector3f motion;
    private float offset;
    /**
     * The vertical offset set via the entity data API, or {@code null} if no override is active.
     * Written on the event loop, but readable from any thread through the entity data API.
     */
    @Setter(AccessLevel.NONE)
    private volatile @Nullable Float offsetOverride;

    /**
     * x = Yaw, y = Pitch, z = HeadYaw
     * Java: Y = Yaw, X = Pitch
     */
    protected float yaw;
    protected float pitch;
    protected float headYaw;

    /**
     * Saves if the entity should be on the ground. Otherwise entities like parrots are flapping when rotating
     */
    protected boolean onGround;

    /**
     * Indicates if the entity has been initialized and spawned
     */
    protected boolean valid;

    /* Metadata about this specific entity */
    @Setter(AccessLevel.NONE)
    private float boundingBoxHeight;
    @Setter(AccessLevel.NONE)
    private float boundingBoxWidth;
    @Setter(AccessLevel.NONE)
    @Getter(AccessLevel.NONE)
    protected @Nullable String customName = null;
    @Setter(AccessLevel.NONE)
    protected boolean silent = false;
    /* Metadata end */

    protected List<Entity> passengers = Collections.emptyList();
    protected Entity vehicle;

    /**
     * The metadata handler for this entity, including:
     * <ul>
     * <li>A container to store temporary metadata before it's sent to Bedrock</li>
     * <li>Storing API entity data overrides</li>
     * <li>Storing "real" values for tracked metadata</li>
     * </ul>
     */
    protected final GeyserEntityDataManager metadata = new GeyserEntityDataManager();

    /**
     * The entity flags for the Bedrock entity.
     * These must always be saved - if flags are updated and the other values aren't present, the Bedrock client will
     * think they are set to false.
     */
    @Getter(AccessLevel.NONE)
    protected final EnumMap<EntityFlag, Boolean> flags = new EnumMap<>(EntityFlag.class);
    /**
     * Indicates if flags have been updated and need to be sent to the client.
     */
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.PROTECTED) // For players
    private boolean flagsDirty = false;

    protected float scale = 1.0F;
    protected final @Nullable GeyserEntityPropertyManager propertyManager;

    public Entity(EntitySpawnContext context) {
        this.session = context.session();
        this.javaDefinition = context.entityTypeDefinition();
        this.bedrockDefinition = context.bedrockEntityDefinition();

        this.entityId = context.javaId();
        this.geyserId = context.geyserId();
        this.uuid = context.uuid();
        this.motion = context.motion();
        this.yaw = context.yaw();
        this.pitch = context.pitch();
        this.headYaw = context.headYaw();
        this.valid = false;
        this.propertyManager = bedrockDefinition.registeredProperties().isEmpty() ? null : new GeyserEntityPropertyManager(bedrockDefinition.registeredProperties());

        setOffset(javaDefinition.offset());
        setPosition(context.position());
        setAirSupply(getMaxAir());

        initializeMetadata();
    }

    /**
     * Called on entity spawn. Used to populate the entity metadata and flags with default values.
     */
    protected void initializeMetadata() {
        metadata.put(EntityDataTypes.SCALE, scale);
        metadata.put(EntityDataTypes.COLOR, (byte) 0);
        metadata.put(EntityDataTypes.AIR_SUPPLY_MAX, getMaxAir());
        setDimensionsFromPose(Pose.STANDING);
        metadata.put(EntityDataTypes.WIDTH, boundingBoxWidth);
        metadata.put(EntityDataTypes.HEIGHT, boundingBoxHeight);
        setFlag(EntityFlag.HAS_GRAVITY, true);
        setFlag(EntityFlag.HAS_COLLISION, true);
        setFlag(EntityFlag.CAN_SHOW_NAME, true);
        setFlag(EntityFlag.CAN_CLIMB, true);
        setFlag(EntityFlag.HIDDEN_WHEN_INVISIBLE, true);
        // Let the Java server (or us) supply all sounds for an entity
        setClientSideSilent();
    }

    protected void setClientSideSilent() {
        setFlag(EntityFlag.SILENT, true);
    }

    public void spawnEntity() {
        AddEntityPacket addEntityPacket = new AddEntityPacket();
        addEntityPacket.setIdentifier(bedrockDefinition.identifier().toString());
        addEntityPacket.setRuntimeEntityId(geyserId);
        addEntityPacket.setUniqueEntityId(geyserId);
        addEntityPacket.setPosition(spawnPosition(bedrockPosition()));
        addEntityPacket.setMotion(motion);
        addEntityPacket.setRotation(Vector2f.from(pitch, yaw));
        addEntityPacket.setHeadRotation(headYaw);
        addEntityPacket.setBodyRotation(yaw); // TODO: This should be bodyYaw
        addEntityPacket.getMetadata().putFlags(flags);
        metadata.apply(addEntityPacket.getMetadata());
        if (propertyManager != null) {
            propertyManager.applyIntProperties(addEntityPacket.getProperties().getIntProperties());
            propertyManager.applyFloatProperties(addEntityPacket.getProperties().getFloatProperties());
        }
        addAdditionalSpawnData(addEntityPacket);

        valid = true;

        session.sendUpstreamPacket(addEntityPacket);

        flagsDirty = false;

        if (session.getGeyser().config().debugMode() && PRINT_ENTITY_SPAWN_DEBUG) {
            session.getGeyser().getLogger().debug("Spawned entity " + javaDefinition.type() + " at location " + position + " with id " + geyserId + " (java id " + entityId + ")");
        }
    }

    /**
     * To be overridden in other entity classes, if additional things need to be done to the spawn entity packet.
     */
    public void addAdditionalSpawnData(AddEntityPacket addEntityPacket) {
    }

    /**
     * The position to use in the entity spawn packet. Bedrock discards an actor added far outside the area
     * it has loaded and no later movement brings it back, while Java's entity tracker can legitimately
     * pair an entity at an outdated position and correct it right afterwards (e.g. a player
     * teleporting into view). This mainly occurs on Vanilla / Fabric, and can be replicated inconsistently by a 
     * player teleporting to another player over a large distance. 
     * The first correction or movement fixes the position, and prevents despawn. An entity that never moves again is corrected by the
     * position sync Java forces once its tracker reaches 400 ticks, except for the few types that
     * are tracked on a very long interval.
     */
    protected Vector3f spawnPosition(Vector3f packetPosition) {
        int radius = ChunkUtils.squareToCircle(session.getServerRenderDistance());
        if (session.getClientRenderDistance() > 0) {
            radius = Math.min(radius, session.getClientRenderDistance());
        }
        if (!session.isSpawned() || radius < 2) {
            return packetPosition;
        }

        Vector3f playerPosition = session.getPlayerEntity().position();
        float dx = packetPosition.getX() - playerPosition.getX();
        float dz = packetPosition.getZ() - playerPosition.getZ();
        float limit = radius << 4;
        float distanceSquared = dx * dx + dz * dz;
        if (distanceSquared <= limit * limit) {
            return packetPosition;
        }

        // A chunk inside the edge, along the real direction, so it lands in terrain the client has
        float scale = (limit - 16) / (float) Math.sqrt(distanceSquared);
        return Vector3f.from(playerPosition.getX() + dx * scale, packetPosition.getY(), playerPosition.getZ() + dz * scale);
    }

    /**
     * Clears this entity's vehicle.
     */
    public void stopRiding(Entity previousVehicle) {
        setVehicle(null);

        // stopRiding gets called on the entity leaving the vehicle and not the rider
        // current scenario is a happy ghast dismounting a minecart (e.g. on broken cart or dismount or activator rail),
        // while being ridden by a player. When the PLAYER dismounts, stopRiding is called on the player.. which isn't a ClientVehicle
        // java backends only send rotation data for passengers (excluding pos), so Geyser would just store the pos
        // of the entity before it started riding... (for all but client authoritative entities this is ok).
        // For client vehicles (assuming the player is still riding it), geyser simulates the entity but ignores server
        // position updates... consequently initial movement packets would come from that old previous position,
        // ... et voila! "moved too quickly" in the logs.
        // Simple fix here, move the vehicle to the previous vehicle pos and it's fine
        if (this instanceof ClientVehicle clientVehicle && clientVehicle.shouldSimulateMovement()) {
            setPosition(previousVehicle.position());
            clientVehicle.getVehicleComponent().moveAbsolute(previousVehicle.position().toDouble());
        }
    }

    /**
     * Despawns the entity
     */
    public void despawnEntity() {
        if (!valid) return;

        for (Entity passenger : passengers) { // Make sure all passengers on the despawned entity are updated
            if (passenger == null) continue;
            passenger.stopRiding(this);
            passenger.setFlag(EntityFlag.RIDING, false);
            passenger.updateBedrockMetadata();

            if (passenger instanceof SessionPlayerEntity entity) {
                entity.setRemovedPlayerVehicleId(this.entityId);
            }
        }

        RemoveEntityPacket removeEntityPacket = new RemoveEntityPacket();
        removeEntityPacket.setUniqueEntityId(geyserId);
        session.sendUpstreamPacket(removeEntityPacket);

        valid = false;
    }

    public void moveRelative(double relX, double relY, double relZ, float yaw, float pitch, float headYaw, boolean isOnGround) {
        moveRelativeRaw(relX, relY, relZ, yaw, pitch, headYaw, isOnGround);
    }

    public void moveRelativeRaw(double relX, double relY, double relZ, float yaw, float pitch, float headYaw, boolean isOnGround) {
        if (this instanceof ClientVehicle clientVehicle) {
            if (clientVehicle.shouldSimulateMovement()) {
                return;
            }
            clientVehicle.getVehicleComponent().moveRelative(relX, relY, relZ);
        }

        setPosition(position.add(relX, relY, relZ));
        setOnGround(isOnGround);

        boolean dirtyPitch = false, dirtyYaw = false, dirtyHeadYaw = false;
        if (pitch != this.pitch) {
            this.pitch = pitch;
            dirtyPitch = true;
        }

        if (yaw != this.yaw) {
            this.yaw = yaw;
            dirtyYaw = true;
        }

        if (headYaw != this.headYaw) {
            this.headYaw = headYaw;
            dirtyHeadYaw = true;
        }

        if (isValid()) {
            MoveEntityDeltaPacket moveEntityPacket = new MoveEntityDeltaPacket();
            moveEntityPacket.setRuntimeEntityId(geyserId);
            if (relX != 0.0) {
                moveEntityPacket.setX(bedrockPosition().getX());
                moveEntityPacket.getFlags().add(MoveEntityDeltaPacket.Flag.HAS_X);
            }
            if (relY != 0.0) {
                moveEntityPacket.setY(bedrockPosition().getY());
                moveEntityPacket.getFlags().add(MoveEntityDeltaPacket.Flag.HAS_Y);
            }
            if (relZ != 0.0) {
                moveEntityPacket.setZ(bedrockPosition().getZ());
                moveEntityPacket.getFlags().add(MoveEntityDeltaPacket.Flag.HAS_Z);
            }
            if (dirtyPitch) {
                moveEntityPacket.setPitch(pitch);
                moveEntityPacket.getFlags().add(MoveEntityDeltaPacket.Flag.HAS_PITCH);
            }
            if (dirtyYaw) {
                moveEntityPacket.setYaw(yaw);
                moveEntityPacket.getFlags().add(MoveEntityDeltaPacket.Flag.HAS_YAW);
            }
            if (dirtyHeadYaw) {
                moveEntityPacket.setHeadYaw(headYaw);
                moveEntityPacket.getFlags().add(MoveEntityDeltaPacket.Flag.HAS_HEAD_YAW);
            }
            // Since 26.40 the ground state is its own field instead of that flag
            moveEntityPacket.setOnGround(isOnGround);
            if (isOnGround) {
                moveEntityPacket.getFlags().add(MoveEntityDeltaPacket.Flag.ON_GROUND);
            }
            session.sendUpstreamPacket(moveEntityPacket);
        }
    }

    public void moveAbsolute(Vector3f position, float yaw, float pitch, boolean isOnGround, boolean teleported) {
        moveAbsolute(position, yaw, pitch, getHeadYaw(), isOnGround, teleported);
    }

    public void moveAbsolute(Vector3f position, float yaw, float pitch, float headYaw, boolean isOnGround, boolean teleported) {
        moveAbsoluteRaw(position, yaw, pitch, headYaw, isOnGround, teleported);
    }

    public void moveAbsoluteRaw(Vector3f position, float yaw, float pitch, float headYaw, boolean isOnGround, boolean teleported) {
        setPosition(position);
        // Setters are intentional, so it can be overridden in places like AbstractArrowEntity
        setYaw(yaw);
        setPitch(pitch);
        setHeadYaw(headYaw);
        setOnGround(isOnGround);

        if (isValid()) {
            MoveEntityAbsolutePacket moveEntityPacket = new MoveEntityAbsolutePacket();
            moveEntityPacket.setRuntimeEntityId(geyserId);
            moveEntityPacket.setPosition(bedrockPosition());
            moveEntityPacket.setRotation(bedrockRotation());
            moveEntityPacket.setOnGround(isOnGround);
            moveEntityPacket.setTeleported(teleported);

            session.sendUpstreamPacket(moveEntityPacket);
        }
    }

    /**
     * Teleports an entity to a new location. Used in JavaTeleportEntityTranslator.
     * @param position The new position of the entity.
     * @param yaw The new yaw of the entity.
     * @param pitch The new pitch of the entity.
     * @param isOnGround Whether the entity is currently on the ground.
     */
    public void teleport(Vector3f position, float yaw, float pitch, boolean isOnGround) {
        // teleport will always set the headYaw to yaw
        moveAbsolute(position, yaw, pitch, yaw, isOnGround, false);
    }

    /**
     * Updates an entity's head position. Used in JavaRotateHeadTranslator.
     * @param headYaw The new head rotation of the entity.
     */
    public void updateHeadLookRotation(float headYaw) {
        moveRelativeRaw(0, 0, 0, getYaw(), getPitch(), headYaw, isOnGround());
    }

    /**
     * Updates an entity's position and rotation. Used in JavaMoveEntityPosRotTranslator.
     * @param moveX The new X offset of the current position.
     * @param moveY The new Y offset of the current position.
     * @param moveZ The new Z offset of the current position.
     * @param yaw The new yaw of the entity.
     * @param pitch The new pitch of the entity.
     * @param isOnGround Whether the entity is currently on the ground.
     */
    public void updatePositionAndRotation(double moveX, double moveY, double moveZ, float yaw, float pitch, boolean isOnGround) {
        moveRelative(moveX, moveY, moveZ, yaw, pitch, getHeadYaw(), isOnGround);
    }

    /**
     * Updates an entity's rotation. Used in JavaMoveEntityRotTranslator.
     * @param yaw The new yaw of the entity.
     * @param pitch The new pitch of the entity.
     * @param isOnGround Whether the entity is currently on the ground.
     */
    public void updateRotation(float yaw, float pitch, boolean isOnGround) {
        updatePositionAndRotation(0, 0, 0, yaw, pitch, isOnGround);
    }

    public final boolean getFlag(EntityFlag flag) {
        Boolean value = this.flags.get(flag);
        return value != null && value;
    }

    /**
     * Updates a flag value and determines if the flags would need synced with the Bedrock client.
     */
    public final void setFlag(EntityFlag flag, boolean value) {
        Boolean previous = this.flags.get(flag);
        if (previous == null || value != previous) {
            flagsDirty = true;
        }
        this.flags.put(flag, value);
    }

    /**
     * Sends the Bedrock metadata to the client
     */
    public void updateBedrockMetadata() {
        if (!isValid()) {
            return;
        }

        if (metadata.hasEntries() || flagsDirty || (propertyManager != null && propertyManager.hasProperties())) {
            SetEntityDataPacket entityDataPacket = new SetEntityDataPacket();
            entityDataPacket.setRuntimeEntityId(geyserId);
            if (flagsDirty) {
                // Re-assert the first-person hide; a server flags-byte refresh would otherwise un-hide the target
                if (session.getSpectatedEntity() == this && session.getSpectateMode() == EntitySpectateHelper.SpectateMode.FIRST_PERSON) {
                    entityDataPacket.getMetadata().putFlags(spectateHiddenFlags());
                } else {
                    entityDataPacket.getMetadata().putFlags(flags);
                }
                flagsDirty = false;
            }
            metadata.apply(entityDataPacket.getMetadata());
            if (propertyManager != null && propertyManager.hasProperties()) {
                propertyManager.applyIntProperties(entityDataPacket.getProperties().getIntProperties());
                propertyManager.applyFloatProperties(entityDataPacket.getProperties().getFloatProperties());
            }
            session.sendUpstreamPacket(entityDataPacket);
        }
    }

    /** Per-viewer invisibility toggle that doesn't mutate the cached flags (entity spectating). */
    public void sendSpectateInvisible(boolean hidden) {
        if (!valid) {
            return;
        }
        SetEntityDataPacket packet = new SetEntityDataPacket();
        packet.setRuntimeEntityId(geyserId);
        packet.getMetadata().putFlags(hidden ? spectateHiddenFlags() : flags);
        session.sendUpstreamPacket(packet);
    }

    protected EnumMap<EntityFlag, Boolean> spectateHiddenFlags() {
        EnumMap<EntityFlag, Boolean> overridden = new EnumMap<>(flags);
        overridden.put(EntityFlag.INVISIBLE, true);
        return overridden;
    }

    /**
     * Sends the Bedrock entity properties to the client
     */
    public void updateBedrockEntityProperties() {
        if (!valid) {
            return;
        }

        if (propertyManager != null && propertyManager.hasProperties()) {
            SetEntityDataPacket entityDataPacket = new SetEntityDataPacket();
            entityDataPacket.setRuntimeEntityId(geyserId);
            propertyManager.applyIntProperties(entityDataPacket.getProperties().getIntProperties());
            propertyManager.applyFloatProperties(entityDataPacket.getProperties().getFloatProperties());
            session.sendUpstreamPacket(entityDataPacket);
        }
    }

    public void setFlags(ByteEntityMetadata entityMetadata) {
        byte xd = entityMetadata.getPrimitiveValue();
        setFlag(EntityFlag.ON_FIRE, ((xd & 0x01) == 0x01) && !getFlag(EntityFlag.FIRE_IMMUNE)); // Otherwise immune entities sometimes flicker onfire
        setSneaking((xd & 0x02) == 0x02);
        setSprinting((xd & 0x08) == 0x08);
        // Swimming is ignored here and instead we rely on the pose
        setGliding((xd & 0x80) == 0x80);
        setInvisible((xd & 0x20) == 0x20);
    }

    /**
     * Set a boolean - whether the entity is invisible or visible
     *
     * @param value true if the entity is invisible
     */
    protected void setInvisible(boolean value) {
        setFlag(EntityFlag.INVISIBLE, value);
    }

    /**
     * Set a boolean - whether the entity is gliding
     */
    protected void setGliding(boolean value) {
        setFlag(EntityFlag.GLIDING, value);
    }

    protected void setSprinting(boolean value) {
        setFlag(EntityFlag.SPRINTING, value);
    }

    protected void setSneaking(boolean value) {
        setFlag(EntityFlag.SNEAKING, value);
    }

    /**
     * Set an int from 0 - this entity's maximum air - (air / maxAir) represents the percentage of bubbles left
     */
    public final void setAir(IntEntityMetadata entityMetadata) {
        setAirSupply(entityMetadata.getPrimitiveValue());
    }

    protected void setAirSupply(int amount) {
        metadata.put(EntityDataTypes.AIR_SUPPLY, (short) MathUtils.constrain(amount, 0, getMaxAir()));
    }

    protected short getMaxAir() {
        return 300;
    }

    public String teamIdentifier() {
        // experience orbs were the only known entities that do not send an uuid pre 1.21.5 (even though they do have one),
        // but to be safe in the future it's done in the entity class itself instead of the entity specific one.
        // All entities without an uuid cannot show up in the scoreboard!
        return uuid != null ? uuid.toString() : null;
    }

    public void setCustomName(EntityMetadata<Optional<Component>, ?> entityMetadata) {
        // customName is shown when always custom name is enabled. Either with or without team.
        // That's why there are both a customName and a nametag variable.
        // CustomName is ignored for players, and is always their username.
        Optional<Component> name = entityMetadata.getValue();
        if (name.isPresent()) {
            this.customName = MessageTranslator.convertMessageRaw(name.get(), session.locale());
            setNametag(customName, true);
            return;
        }
        this.customName = null;
        setNametag(getDisplayName(customNameVisible), true);
    }

    protected String standardDisplayName() {
        return EntityUtils.translatedEntityName(javaDefinition.type(), session);
    }

    protected void setNametag(@Nullable String nametag, boolean applyTeamStyling) {
        // ensure that the team format is used when nametag changes
        if (nametag != null && applyTeamStyling) {
            var team = session.getWorldCache().getScoreboard().getTeamFor(teamIdentifier());
            if (team != null) {
                updateNametag(team);
                return;
            }
        }

        if (nametag == null) {
            nametag = "";
        }
        boolean changed = !Objects.equals(this.nametag, nametag);
        this.nametag = nametag;
        // we only update metadata if the value has changed
        if (!changed) {
            return;
        }

        setNameEntityData(nametag);
        // if nametag (player with team) is hidden for player, so should the score (belowname)
        scoreVisibility(!nametag.isEmpty());
    }

    // See TextDisplayEntity for context
    protected void setNameEntityData(String nametag) {
        metadata.put(EntityDataTypes.NAME, nametag);
    }

    public void updateNametag(@Nullable Team team) {
        // allow LivingEntity+ to have a different visibility check
        updateNametag(team, true);
    }

    protected void updateNametag(@Nullable Team team, boolean visible) {
        if (!visible) {
            // The name is not visible to the session player; clear name
            setNametag("", false);
            return;
        } else if (team != null) {
            // (team) visibility is LivingEntity+, team displayName is Entity+
            setNametag(team.displayName(getDisplayName(true)), false);
            return;
        }

        // The name might need to be reset: no more team!
        setNametag(getDisplayName(customNameVisible), false);
    }

    protected void scoreVisibility(boolean show) {}

    /*
     * Returns the appropriate name to use for nametags:
     * Either the custom name, or default type name fallback
     * Mirrors Mojmap Entity#getName
     */
    public @Nullable String getDisplayName(boolean includeStandardName) {
        if (this.customName != null) {
            return this.customName;
        }
        if (includeStandardName) {
            return standardDisplayName();
        }
        return null;
    }

    public void setCustomNameVisible(BooleanEntityMetadata entityMetadata) {
        this.customNameVisible = entityMetadata.getPrimitiveValue();
        // We must show a nametag (either custom name, or entity type fallback).
        // But we also have to apply team styling if present.
        setNametag(getDisplayName(customNameVisible), true);
        setNametagAlwaysShow(customNameVisible);
    }

    public void setNametagAlwaysShow(boolean value) {
        metadata.put(EntityDataTypes.NAMETAG_ALWAYS_SHOW, (byte) (value ? 1 : 0));
    }

    public final void setSilent(BooleanEntityMetadata entityMetadata) {
        silent = entityMetadata.getPrimitiveValue();
    }

    public void setGravity(BooleanEntityMetadata entityMetadata) {
        setFlag(EntityFlag.HAS_GRAVITY, !entityMetadata.getPrimitiveValue());
    }

    /**
     * Usually used for bounding box and not animation.
     */
    public void setPose(Pose pose) {
        setFlag(EntityFlag.SLEEPING, pose.equals(Pose.SLEEPING));
        // FALL_FLYING is instead set via setFlags
        // Triggered when crawling
        setFlag(EntityFlag.SWIMMING, pose.equals(Pose.SWIMMING));
        setDimensionsFromPose(pose);
    }

    /**
     * Set the height and width of the entity's bounding box
     */
    protected void setDimensionsFromPose(Pose pose) {
        // No flexibility options for basic entities
        setBoundingBoxHeight(javaDefinition.height());
        setBoundingBoxWidth(javaDefinition.width());
    }

    public boolean setBoundingBoxHeight(float height) {
        if (height != boundingBoxHeight) {
            boundingBoxHeight = height;
            metadata.put(EntityDataTypes.HEIGHT, boundingBoxHeight);

            updatePassengerOffsets();
            return true;
        }
        return false;
    }

    public void setBoundingBoxWidth(float width) {
        if (width != boundingBoxWidth) {
            boundingBoxWidth = width;
            metadata.put(EntityDataTypes.WIDTH, boundingBoxWidth);
        }
    }

    public void setScale(float scale) {
        this.scale = scale;
        applyScale();
    }

    protected void applyScale() {
        metadata.put(EntityDataTypes.SCALE, scale);
    }

    /**
     * Set a float from 0-1 - how strong the "frozen" overlay should be on screen.
     */
    public float setFreezing(IntEntityMetadata entityMetadata) {
        // The value that Java edition gives us is in ticks, but Bedrock uses a float percentage of the strength 0.0 -> 1.0
        // The Java client caps its freezing tick percentage at 140
        int freezingTicks = Math.min(entityMetadata.getPrimitiveValue(), 140);
        float freezingPercentage = freezingTicks / 140f;
        metadata.put(EntityDataTypes.FREEZING_EFFECT_STRENGTH, freezingPercentage);
        return freezingPercentage;
    }

    public void setRiderSeatPosition(Vector3f position) {
        metadata.put(EntityDataTypes.SEAT_OFFSET, position);
    }

    /**
     * If true, the entity should be shaking on the client's end.
     *
     * @return whether {@link EntityFlag#SHAKING} should be set to true.
     */
    protected boolean isShaking() {
        return false;
    }
    /**
     * If true, the entity can be dismounted by pressing jump.
     *
     * @return whether the entity can be dismounted when pressing jump.
     */
    public boolean doesJumpDismount() {
        return true;
    }

    /**
     * x = Pitch, y = Yaw, z = HeadYaw
     *
     * @return the bedrock rotation
     */
    public Vector3f bedrockRotation() {
        return Vector3f.from(getPitch(), getYaw(), getHeadYaw());
    }

    /**
     * Gets the Bedrock edition position with the offset applied
     */
    public Vector3f bedrockPosition() {
        float offset = getOffset();
        if (offset == 0f) {
            return position;
        }
        return position.up(offset);
    }

    /**
     * Update the mount offsets of each passenger on this vehicle
     */
    protected void updatePassengerOffsets() {
        for (int i = 0; i < passengers.size(); i++) {
            Entity passenger = passengers.get(i);
            if (passenger != null) {
                boolean rider = i == 0;
                EntityUtils.updateMountOffset(passenger, this, rider, true, i, passengers.size());
                passenger.updateBedrockMetadata();
            }
        }
    }

    /**
     * Update this entity's mount offset
     */
    protected void updateMountOffset() {
        if (vehicle != null) {
            boolean rider = vehicle.getPassengers().getFirst() == this;
            EntityUtils.updateMountOffset(this, vehicle, rider, true, vehicle.getPassengers().indexOf(this), vehicle.getPassengers().size());
            updateBedrockMetadata();
        }
    }

    @Override
    public int javaId() {
        return entityId;
    }

    public boolean isAlive() {
        return this.valid;
    }

    /**
     * Update the suggestion that the client currently has on their screen for this entity (for example, "Feed" or "Ride")
     */
    public final void updateInteractiveTag() {
        InteractiveTag tag = InteractiveTag.NONE;
        for (Hand hand: EntityUtils.HANDS) {
            tag = testInteraction(hand);
            if (tag != InteractiveTag.NONE) {
                break;
            }
        }
        session.getPlayerEntity().getMetadata().put(EntityDataTypes.INTERACT_TEXT, tag.getValue());
        if (GameProtocol.is26_70orHigher(session.protocolVersion())) {
            // 26.70+ clients predict an entity click to succeed only for this hand, and try the offhand only if the main
            // hand did not succeed
            Hand hand = predictInteractionHand();
            session.getPlayerEntity().getMetadata().put(EntityDataTypes.UNKNOWN_141,
                hand == null ? NO_INTERACTION_HAND : hand == Hand.MAIN_HAND ? (byte) 0 : (byte) 1);
        }
        session.getPlayerEntity().updateBedrockMetadata();
    }

    /**
     * @return the hand whose interaction a Java client would predict to succeed, trying the main hand first, or null if
     * neither would
     */
    private @Nullable Hand predictInteractionHand() {
        if (session.getGameMode() == GameMode.SPECTATOR) {
            return null;
        }

        session.setPredictingInteraction(true);
        try {
            for (Hand hand : EntityUtils.HANDS) {
                InteractionResult result = interactAt(hand);
                if (!result.consumesAction()) {
                    result = interact(hand);
                }
                if (result.consumesAction()) {
                    return hand;
                }
            }
            return null;
        } finally {
            session.setPredictingInteraction(false);
        }
    }

    /**
     * Test interacting with the given hand to see if we should send a tag to the Bedrock client.
     * Should usually mirror {@link #interact(Hand)} without any side effects.
     */
    protected InteractiveTag testInteraction(Hand hand) {
        GeyserItemStack itemInHand = session.getPlayerInventory().getItemInHand(hand);
        if (itemInHand.is(Items.SHEARS)) {
            if (hasLeashesToDrop()) {
                return InteractiveTag.CUT;
            }
            if (this instanceof MobEntity mob && !session.isSneaking() && mob.canShearEquipment()) {
                return InteractiveTag.SHEAR;
            }
        }

        if (isAlive() && this instanceof Leashable leashable) {
            if (leashable.leashHolderBedrockId() == session.getPlayerEntity().geyserId()) {
                return InteractiveTag.UNLEASH;
            }
            if (itemInHand.is(Items.LEAD) && leashable.canBeLeashed() && !isLeashedToPlayer(leashable)) {
                // We shall leash
                return InteractiveTag.LEASH;
            }
        }

        return InteractiveTag.NONE;
    }

    /**
     * Simulates interacting with an entity. The code here should mirror Java Edition code to the best of its ability,
     * to ensure packet parity as well as functionality parity (such as sound effect responses).
     */
    public InteractionResult interact(Hand hand) {
        Item itemInHand = session.getPlayerInventory().getItemInHand(hand).asItem();
        if (itemInHand == Items.SHEARS) {
            if (hasLeashesToDrop()) {
                return InteractionResult.SUCCESS;
            }

            if (this instanceof MobEntity mob && !session.isSneaking() && mob.canShearEquipment()) {
                return InteractionResult.SUCCESS;
            }
        } else if (isAlive() && this instanceof Leashable leashable) {
            if (leashable.leashHolderBedrockId() == session.getPlayerEntity().geyserId()) {
                // Unleashing only happens on the server
                return InteractionResult.SUCCESS;
            }
            if (session.getPlayerInventory().getItemInHand(hand).is(Items.LEAD) && !isLeashedToPlayer(leashable)) {
                // We shall leash
                return InteractionResult.CONSUME;
            }
        }

        return InteractionResult.PASS;
    }

    private boolean isLeashedToPlayer(Leashable leashable) {
        return session.getEntityCache().getEntityByGeyserId(leashable.leashHolderBedrockId()) instanceof PlayerEntity;
    }

    /**
     * MojMap Entity#dropAllLeashConnections without side effects: whether this entity is leashed, or holds the leash of
     * an entity whose bounding box is within the 32 block box around this entity's center (MojMap Leashable#leashableInArea).
     */
    public boolean hasLeashesToDrop() {
        if (this instanceof Leashable leashable && leashable.isLeashed()) {
            return true;
        }

        BoundingBox searchBB = new BoundingBox(position.up(boundingBoxHeight / 2).toDouble(), 32, 32, 32);
        for (Entity entity : session.getEntityCache().getEntitiesUnsafe().values()) {
            if (entity instanceof Leashable leashable && leashable.leashHolderBedrockId() == this.geyserId()) {
                BoundingBox leashedBB = new BoundingBox(entity.position().up(entity.boundingBoxHeight / 2).toDouble(),
                    entity.boundingBoxWidth, entity.boundingBoxHeight, entity.boundingBoxWidth);
                if (searchBB.checkIntersection(leashedBB)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Simulates interacting with this entity at a specific click point. As of Java Edition 1.18.1, this is only used for armor stands.
     */
    public InteractionResult interactAt(Hand hand) {
        return InteractionResult.PASS;
    }

    /**
     * Send an entity event of the specified type to the Bedrock player from this entity.
     */
    public final void playEntityEvent(EntityEventType type) {
        playEntityEvent(type, 0);
    }

    /**
     * Send an entity event of the specified type with the specified data to the Bedrock player from this entity.
     */
    public final void playEntityEvent(EntityEventType type, int data) {
        EntityEventPacket packet = new EntityEventPacket();
        packet.setRuntimeEntityId(geyserId);
        packet.setType(type);
        packet.setData(data);
        session.sendUpstreamPacket(packet);
    }

    @Override
    public @Nullable GeyserEntity vehicle() {
        return this.vehicle;
    }

    @Override
    public @NonNull List<GeyserEntity> passengers() {
        return List.copyOf(this.passengers);
    }

    @Override
    public void updatePropertiesBatched(@NonNull Consumer<BatchPropertyUpdater> consumer, boolean immediate) {
        if (this.propertyManager == null) {
            throw new IllegalArgumentException("Given entity has no registered properties!");
        }
        Objects.requireNonNull(consumer);

        session.ensureInEventLoop(() -> {
            GeyserEntityProperties propertyDefinitions = bedrockDefinition.registeredProperties();
            consumer.accept(new BatchPropertyUpdater() {
                @Override
                public <T> void update(@NonNull GeyserEntityProperty<T> property, @Nullable T value) {
                    Objects.requireNonNull(property, "property must not be null!");
                    if (!(property instanceof PropertyType<T, ?> propertyType)) {
                        throw new IllegalArgumentException("Invalid property implementation! Got: " + property.getClass().getSimpleName());
                    }
                    int index = propertyDefinitions.getPropertyIndex(property.identifier().toString());
                    if (index < 0) {
                        throw new IllegalArgumentException("No property with the name " + property.identifier() + " has been registered.");
                    }

                    var expectedProperty = propertyDefinitions.getProperties().get(index);
                    if (!expectedProperty.equals(propertyType)) {
                        throw new IllegalArgumentException("The supplied property was not registered with this entity type!");
                    }

                    propertyType.apply(propertyManager, value);
                }
            });

            if (propertyManager.hasProperties()) {
                if (immediate) {
                    SetEntityDataPacket packet = new SetEntityDataPacket();
                    packet.setRuntimeEntityId(geyserId());
                    propertyManager.applyFloatProperties(packet.getProperties().getFloatProperties());
                    propertyManager.applyIntProperties(packet.getProperties().getIntProperties());
                    session.sendUpstreamPacketImmediately(packet);
                } else {
                    session.getEntityCache().markDirty(this);
                }
            }
        });
    }

    public float getOffset() {
        return Objects.requireNonNullElse(this.offsetOverride, offset);
    }

    public void setOffsetOverride(@Nullable Float offset) {
        this.offsetOverride = offset;
        if (isValid()) {
            this.moveRelativeRaw(0, 0, 0, 0, 0, 0, isOnGround());
        }
    }

    @Override
    public @NonNull GeyserEntityDefinition definition() {
        return bedrockDefinition;
    }

    @Override
    public @NonNull Vector3f position() {
        return position;
    }

    @Override
    public <T> void override(@NonNull GeyserEntityDataType<T> dataType, @Nullable T value) {
        session.ensureInEventLoop(() -> {
            EntityDataBehaviorRegistry.update(this, dataType, value);
            session.getEntityCache().markDirty(this);
        });
    }

    @Override
    public @Nullable <T> T value(@NonNull GeyserEntityDataType<T> dataType) {
        return EntityDataBehaviorRegistry.value(this, dataType);
    }

    @Override
    public @Nullable <T> T override(@NonNull GeyserEntityDataType<T> dataType) {
        return EntityDataBehaviorRegistry.override(this, dataType);
    }

    public EntityType getEntityType() {
        return javaDefinition.type().mcpl();
    }
}
