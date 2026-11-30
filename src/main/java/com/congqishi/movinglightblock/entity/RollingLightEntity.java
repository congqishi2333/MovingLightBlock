package com.congqishi.movinglightblock.entity;

import com.congqishi.movinglightblock.Config;
import com.congqishi.movinglightblock.menu.RollingLightMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;
import java.util.UUID;

/**
 * Invisible-to-logic, client-rendered cube that visually follows a player.
 *
 * <p>The real block light is still placed by {@code LightFollower}; this entity only
 * draws a rolling cube. It waits until the player has walked a few blocks, then flies
 * toward the player at a bounded speed so it never sits at the player's feet and
 * blocks interactions. When it stops chasing, gravity pulls it back to the ground.
 * Chasing is triggered by the player's own travel, not by the distance to the entity,
 * so falling cannot re-trigger it. Visual rolling is accumulated client-side according to
 * the resource pack's {@code assets/movinglightblock/rolling.json}.</p>
 */
public class RollingLightEntity extends Entity implements MenuProvider {
    private static final Logger LOGGER = LoggerFactory.getLogger(RollingLightEntity.class);
    private static final double GRAVITY = 0.08D;
    private static final double TERMINAL_VELOCITY = 3.9D;
    /** A plain Entity has no LivingEntity step-up, so small ledges need an explicit check. */
    private static final double MAX_STEP_HEIGHT = 1.0D;
    private static final double STEP_PROBE = 0.05D;
    /** A cube must be buried this many ticks before it counts as genuinely stuck. */
    private static final int STUCK_RESCUE_TICKS = 20;

    /** Small hitbox: collides with blocks in world, but fits through one-block gaps. */
    private static final EntityDimensions DIMENSIONS = EntityDimensions.fixed(0.6F, 0.6F);

    /** Server-side "animation" config, synced so the client renderer can honour it. */
    public static final EntityDataAccessor<Boolean> ANIMATION =
            SynchedEntityData.defineId(RollingLightEntity.class, EntityDataSerializers.BOOLEAN);

    /** Synced so the client only plays sounds for the player's own cube. */
    public static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(RollingLightEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private UUID owner;
    private boolean following;
    private boolean hasStarted;
    private Vec3 lastPlayerTarget;
    private double travelSinceIdle;
    private int stuckTicks;
    /** Real block light level, 0..15. Set by the torches in the cube's GUI and saved in NBT. */
    private int lightLevel = Config.LIGHT_LEVEL.get();
    /** GUI contents (module, crafting, smelting and storage), kept across saves and retracts. */
    private CompoundTag storedMenu = new CompoundTag();

    public RollingLightEntity(EntityType<?> entityType, Level level) {
        super(entityType, level);
        this.noPhysics = true;
        this.setInvulnerable(true);
        this.setSilent(true);
        this.setPose(Pose.STANDING);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(ANIMATION, true);
        builder.define(OWNER, Optional.empty());
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
        this.entityData.set(OWNER, Optional.ofNullable(owner));
    }

    public UUID getOwner() {
        return this.entityData.get(OWNER).orElse(this.owner);
    }

    /**
     * Called every server tick by {@code LightFollower}.
     *
     * <p>The entity stays still until the player has travelled {@code startDistance} blocks,
     * then flies toward the player at {@code speed} blocks per second. It stops once it is
     * within {@code stopDistance}, so it does not sit at the player's feet and block
     * interactions. Only the player's movement can start a chase: gravity/falling never
     * re-locks the entity.</p>
     */
    public void follow(ServerPlayer player, int yOffset, boolean animate,
                       double startDistance, double stopDistance, double speed) {
        Vec3 target = new Vec3(player.getX(), player.getY() + yOffset, player.getZ());
        Vec3 current = this.position();
        double distance = current.distanceTo(target);
        boolean wasFollowing = this.following;

        // The target always has the same yOffset, so this is the player's actual movement.
        if (this.lastPlayerTarget != null && !this.following) {
            this.travelSinceIdle += this.lastPlayerTarget.distanceTo(target);
        }
        this.lastPlayerTarget = target;

        // Only the very first chase waits for the player to walk away.
        // After that it resumes as soon as the player leaves the small stop radius,
        // instead of stopping and starting in visible 3-block bursts.
        if (!this.following && distance > stopDistance
                && (this.hasStarted || this.travelSinceIdle >= startDistance)) {
            this.following = true;
            this.hasStarted = true;
        }
        if (this.following && distance <= stopDistance) {
            this.following = false;
        }

        double stepLength = 0.0D;
        Vec3 delta = target.subtract(current);

        if (this.following && distance > 1.0E-4D) {
            stepLength = Math.min(Math.max(speed, 0.0D) / 20.0D, distance);
            this.setDeltaMovement(delta.scale(stepLength / distance));
        } else {
            // Keep vertical velocity so gravity can continue, but stop drifting sideways.
            double vertical = wasFollowing && !this.following ? 0.0D : this.getDeltaMovement().y;
            this.setDeltaMovement(0.0D, vertical, 0.0D);
        }

        // Rolling itself is computed client-side so resource packs can define axis/speed.
        this.entityData.set(ANIMATION, animate);
    }

    public boolean isAnimationEnabled() {
        return this.entityData.get(ANIMATION);
    }

    /** Real block light emitted by this cube's hidden light source. */
    public int getLightLevel() {
        return this.lightLevel;
    }

    public void setLightLevel(int level) {
        this.lightLevel = Mth.clamp(level, 0, 15);
    }

    /** NBT snapshot of everything the player put into the cube's management GUI. */
    public CompoundTag getStoredMenu() {
        return this.storedMenu;
    }

    public void setStoredMenu(CompoundTag tag) {
        this.storedMenu = tag == null ? new CompoundTag() : tag.copy();
    }

    /** Copies the custom name into the item NBT used when the cube is picked up or replaced. */
    public void saveNameTo(CompoundTag tag) {
        Component name = this.getCustomName();
        if (name != null) {
            tag.putString("CustomName", Component.Serializer.toJson(name, this.registryAccess()));
        }
        if (this.isCustomNameVisible()) {
            tag.putBoolean("CustomNameVisible", true);
        }
    }

    /** Restores a name saved by {@link #saveNameTo(CompoundTag)} onto a summoned cube. */
    public void loadNameFrom(CompoundTag tag) {
        if (tag.contains("CustomName", Tag.TAG_STRING)) {
            try {
                this.setCustomName(Component.Serializer.fromJson(
                        tag.getString("CustomName"), this.registryAccess()));
            } catch (Exception exception) {
                LOGGER.warn("Failed to parse saved rolling light custom name", exception);
            }
        }
        if (tag.contains("CustomNameVisible", Tag.TAG_BYTE)) {
            this.setCustomNameVisible(tag.getBoolean("CustomNameVisible"));
        }
    }

    public void stopFollowing() {
        this.following = false;
        this.hasStarted = false;
        this.travelSinceIdle = 0.0D;
        this.stuckTicks = 0;
        this.lastPlayerTarget = null;
        this.setDeltaMovement(Vec3.ZERO);
    }

    /** Called when the entity is too far away or has ended up inside a solid block. */
    public void teleportTo(Vec3 position) {
        this.setPos(position);
        this.setDeltaMovement(Vec3.ZERO);
        this.following = false;
        this.hasStarted = false;
        this.travelSinceIdle = 0.0D;
        this.stuckTicks = 0;
        this.lastPlayerTarget = null;
    }

    /**
     * True only when the cube's centre is buried in a full solid block. Damage/utility
     * blocks such as cactus, magma blocks or modded spikes are not counted here, so standing
     * on them must not trigger a teleport.
     */
    public boolean isInsideSolid() {
        BlockPos pos = BlockPos.containing(this.getX(), this.getY() + 0.5D, this.getZ());
        BlockState state = this.level().getBlockState(pos);
        return state.isSuffocating(this.level(), pos)
                && !state.is(com.congqishi.movinglightblock.MovingLightBlockMod.MOVING_LIGHT.get());
    }

    /**
     * Only rescue after the cube has stayed buried for a while and is no longer chasing.
     * While flying it deliberately passes through blocks, so a one-tick check used to
     * teleport it every time the player stepped up onto any block.
     */
    public boolean shouldRescueFromSolid() {
        if (!this.following && this.isInsideSolid()) {
            this.stuckTicks++;
            return this.stuckTicks >= STUCK_RESCUE_TICKS;
        }
        this.stuckTicks = 0;
        return false;
    }

    // The cube must never be hurt, pushed, ignited or triggered by any block/entity path.
    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean ignoreExplosion(Explosion explosion) {
        return true;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    /** Skips magma/cactus/fire/entityInside effects entirely. */
    @Override
    protected void checkInsideBlocks() {
    }

    /**
     * Finds the smallest lift that clears the obstacle, up to one block. The raised position and
     * the raised forward position must both be free, so tall walls are still never climbed.
     */
    private void tryStepOverLedge(Vec3 motion) {
        double dx = motion.x;
        double dz = motion.z;
        if (dx * dx + dz * dz < 1.0E-8D) {
            return;
        }

        AABB box = this.getBoundingBox();
        boolean blocked = !this.level().noCollision(box.move(dx, 0.0D, dz));
        if (!blocked) {
            return;
        }

        for (int i = 1; i * STEP_PROBE <= MAX_STEP_HEIGHT + 1.0E-6D; i++) {
            double height = Math.min(MAX_STEP_HEIGHT, i * STEP_PROBE);
            boolean headroom = this.level().noCollision(box.move(0.0D, height, 0.0D));
            boolean landing = this.level().noCollision(box.move(dx, height, dz));
            if (headroom && landing) {
                this.setPos(this.getX(), this.getY() + height, this.getZ());
                return;
            }
        }
    }

    @Override
    public void tick() {
        boolean collide = !Config.PASS_THROUGH_WALLS.get();
        this.noPhysics = !collide;

        Vec3 motion = this.getDeltaMovement();
        if (this.following) {
            if (collide) {
                this.tryStepOverLedge(motion);
                // Vanilla swept AABB movement: walls stop it, but canBeCollidedWith() stays
                // false so players can still walk straight through the visible cube.
                this.move(MoverType.SELF, motion);
            } else {
                // Original behaviour: fly freely through blocks.
                this.setPos(this.position().add(motion));
            }
        } else {
            double vertical = Math.max(motion.y - GRAVITY, -TERMINAL_VELOCITY);
            if (collide) {
                this.setDeltaMovement(0.0D, vertical, 0.0D);
                this.move(MoverType.SELF, new Vec3(0.0D, vertical, 0.0D));
                if (this.onGround()) {
                    this.setDeltaMovement(Vec3.ZERO);
                }
            } else {
                double nextY = this.getY() + vertical;
                double ground = groundY();
                if (nextY <= ground) {
                    nextY = ground;
                    vertical = 0.0D;
                }
                this.setPos(this.getX(), nextY, this.getZ());
                this.setDeltaMovement(0.0D, vertical, 0.0D);
            }
        }
        super.tick();
    }

    private double groundY() {
        if (!(this.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return this.getY();
        }
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        int x = Mth.floor(this.getX());
        int z = Mth.floor(this.getZ());

        // Start below the cube. Scanning its own cell would lift it through walls
        // whenever it spawned inside a solid block.
        for (int y = Mth.floor(this.getY()) - 1; y >= level.getMinBuildHeight(); y--) {
            probe.set(x, y, z);
            BlockState state = level.getBlockState(probe);
            if (!state.canBeReplaced()) {
                return y + 1.0D;
            }
        }
        return level.getMinBuildHeight();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return DIMENSIONS;
    }

    /** Must be pickable so right-click (and the retract combination) can target the cube. */
    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        if (this.owner != null && !this.owner.equals(player.getUUID())) {
            player.displayClientMessage(Component.translatable("message.movinglightblock.not_owner"), true);
            return InteractionResult.CONSUME;
        }

        // A plain Entity never receives NameTagItem.interactLivingEntity, so copy the
        // vanilla name-tag handling here. The custom name is synced and saved by Entity.
        ItemStack held = player.getItemInHand(hand);
        Component customName = held.get(DataComponents.CUSTOM_NAME);
        if (held.is(Items.NAME_TAG) && customName != null) {
            this.setCustomName(customName);
            held.shrink(1);
            return InteractionResult.CONSUME;
        }

        serverPlayer.openMenu(this, buffer -> buffer.writeVarInt(this.getId()));
        return InteractionResult.CONSUME;
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new RollingLightMenu(containerId, inventory, this);
    }

    /** Never blocks/pushes players, even when block collision is enabled. */
    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag compound) {
        if (compound.hasUUID("Owner")) {
            this.setOwner(compound.getUUID("Owner"));
        }
        if (compound.contains("LightLevel")) {
            this.lightLevel = Mth.clamp(compound.getInt("LightLevel"), 0, 15);
        }
        if (compound.contains("StoredMenu", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            this.storedMenu = compound.getCompound("StoredMenu").copy();
        }
        // Entities loaded from the world save are not created by FollowLightItem, so they
        // must be re-registered or the follower would never place their hidden light again.
        if (!this.level().isClientSide) {
            com.congqishi.movinglightblock.LightFollower.register(this);
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag compound) {
        if (this.owner != null) {
            compound.putUUID("Owner", this.owner);
        }
        compound.putInt("LightLevel", this.lightLevel);
        compound.put("StoredMenu", this.storedMenu.copy());
    }
}
