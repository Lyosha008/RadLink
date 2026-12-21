package org.Lyosha008.radlink.fabric.content.mob;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.ScriptEngine;

public final class FabricCustomMob extends PathfinderMob {
    private static final EntityDataAccessor<Long> ATTACK_ANIMATION_START_TICK =
        SynchedEntityData.defineId(FabricCustomMob.class, EntityDataSerializers.LONG);
    private final CustomDefinitions.CustomMobDefinition definition;
    private int nextTriggerTick;

    public FabricCustomMob(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        definition = FabricCustomMobRegistry.definition(entityType);
        if (definition == null) {
            throw new IllegalStateException("Missing RadLink Fabric mob definition for " + entityType);
        }
        if (definition.afraidOfWater) {
            setPathfindingMalus(BlockPathTypes.WATER, -1.0F);
        }
    }

    public static AttributeSupplier.Builder createAttributes(CustomDefinitions.CustomMobDefinition definition) {
        return Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH, definition.maxHealth)
            .add(Attributes.MOVEMENT_SPEED, definition.movementSpeed)
            .add(Attributes.ATTACK_DAMAGE, definition.attackDamage)
            .add(Attributes.ARMOR, definition.armor)
            .add(Attributes.FOLLOW_RANGE, definition.followRange)
            .add(Attributes.KNOCKBACK_RESISTANCE, definition.canBeKnockedBack ? 0.0D : 1.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(ATTACK_ANIMATION_START_TICK, 0L);
    }

    @Override
    protected void registerGoals() {
        CustomDefinitions.CustomMobDefinition mobDefinition = FabricCustomMobRegistry.definition(getType());
        if (mobDefinition == null) {
            throw new IllegalStateException("Missing RadLink Fabric mob definition for " + getType());
        }
        if (mobDefinition.canMove) {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 1.0D));
        }
        if (mobDefinition.lookAtPlayer) {
            goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8.0F));
        }
        if (mobDefinition.randomLookAround) {
            goalSelector.addGoal(4, new RandomLookAroundGoal(this));
        }
        if (mobDefinition.zombifiedPiglinAnger) {
            targetSelector.addGoal(0, createZombifiedPiglinTargetGoal());
        }
        if (mobDefinition.canMove && "hostile".equalsIgnoreCase(mobDefinition.behavior)) {
            targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
            goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0D, false));
        } else if (mobDefinition.canMove && "neutral".equalsIgnoreCase(mobDefinition.behavior)) {
            if (!mobDefinition.zombifiedPiglinAnger) targetSelector.addGoal(1, new HurtByTargetGoal(this));
            goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0D, false));
        } else if (mobDefinition.canMove && mobDefinition.zombifiedPiglinAnger) {
            goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0D, false));
        }
    }

    private HurtByTargetGoal createZombifiedPiglinTargetGoal() {
        return new HurtByTargetGoal(this) {
            @Override
            protected void alertOther(Mob other, LivingEntity attacker) {
                if (other instanceof FabricCustomMob customMob && customMob.definition.zombifiedPiglinAnger) {
                    super.alertOther(other, attacker);
                }
            }
        }.setAlertOthers(FabricCustomMob.class);
    }

    @Override
    public MobType getMobType() {
        if (definition.undead) return MobType.UNDEAD;
        return definition.arthropod ? MobType.ARTHROPOD : super.getMobType();
    }

    @Override
    public boolean isSensitiveToWater() {
        return definition.afraidOfWater;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        SoundEvent sound = getConfiguredSound(definition.ambientSound);
        return sound == null ? super.getAmbientSound() : sound;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        SoundEvent sound = getConfiguredSound(definition.hurtSound);
        return sound == null ? super.getHurtSound(source) : sound;
    }

    @Override
    protected SoundEvent getDeathSound() {
        SoundEvent sound = getConfiguredSound(definition.deathSound);
        return sound == null ? super.getDeathSound() : sound;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        SoundEvent sound = getConfiguredSound(definition.stepSound);
        if (sound == null) {
            super.playStepSound(pos, state);
        } else {
            playSound(sound, getSoundVolume(), getVoicePitch());
        }
    }

    public CustomDefinitions.CustomMobDefinition getDefinition() {
        return definition;
    }

    public float getAttackAnimationElapsed() {
        long startTick = entityData.get(ATTACK_ANIMATION_START_TICK);
        return startTick == 0L ? -1.0F : level().getGameTime() - startTick;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean attacked = super.doHurtTarget(target);
        if (attacked && !level().isClientSide) {
            playAttackAnimation();
            playConfiguredEntitySound(definition.attackSound);
        }
        return attacked;
    }

    @Override
    public boolean isPushable() {
        return definition.canMove && definition.canBePushed && super.isPushable();
    }

    @Override
    public void setJumping(boolean jumping) {
        super.setJumping(definition.canJump && jumping);
    }

    @Override
    protected void jumpFromGround() {
        if (definition.canJump) super.jumpFromGround();
    }

    @Override
    public void knockback(double strength, double x, double z) {
        if (definition.canMove && definition.canBeKnockedBack) super.knockback(strength, x, z);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!definition.canBeHurt || (!definition.canBeHurtByPlayers && isPlayerDamage(source))) return false;
        Vec3 oldVelocity = getDeltaMovement();
        boolean hurt = super.hurt(source, amount);
        if (hurt && source.is(DamageTypeTags.IS_EXPLOSION)
            && (!definition.canMove || !definition.canBePushedByExplosions)) {
            setDeltaMovement(oldVelocity);
        }
        return hurt;
    }

    @Override
    public boolean isNoGravity() {
        return !definition.hasGravity || super.isNoGravity();
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return definition.despawn;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !definition.canBeHurt || super.isInvulnerableTo(source);
    }

    @Override
    public Component getName() {
        return definition.name == null || definition.name.isBlank()
            ? super.getName() : Component.literal(definition.name);
    }

    @Override
    public void tick() {
        super.tick();
        tickConfiguredTrigger();
    }

    private boolean isPlayerDamage(DamageSource source) {
        Entity direct = source.getDirectEntity();
        return source.getEntity() instanceof Player
            || (direct instanceof Projectile projectile && projectile.getOwner() instanceof Player);
    }

    private void tickConfiguredTrigger() {
        if (level().isClientSide || !(level() instanceof ServerLevel serverLevel)
            || definition.trigger == null || !definition.trigger.has("detected")
            || !definition.trigger.get("detected").isJsonObject() || tickCount < nextTriggerTick) {
            return;
        }
        JsonObject detected = definition.trigger.getAsJsonObject("detected");
        if (!detected.has("type") || !detected.get("type").isJsonPrimitive()) return;

        ResourceLocation targetId = ResourceLocation.tryParse(normalizeEntityId(detected.get("type").getAsString()));
        EntityType<?> targetType = targetId == null
            ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(targetId).orElse(null);
        if (targetType == null) return;

        Entity target = serverLevel.getEntities(this, getBoundingBox().inflate(definition.detectionRange),
                candidate -> candidate.isAlive() && candidate.getType() == targetType)
            .stream().min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (target == null || !passesTriggerCondition(target)) return;

        nextTriggerTick = tickCount + definition.triggerCooldownTicks;
        executeConfiguredActions(serverLevel, target);
    }

    private boolean passesTriggerCondition(Entity target) {
        JsonObject condition = definition.ifCondition;
        if (condition == null || !condition.has("see")) return true;
        JsonElement see = condition.get("see");
        boolean throughWalls = false;
        if (see.isJsonObject()) {
            JsonObject settings = see.getAsJsonObject();
            if (!settings.has("target") || !"trigger".equalsIgnoreCase(settings.get("target").getAsString())) {
                return false;
            }
            throughWalls = settings.has("throughWalls") && settings.get("throughWalls").getAsBoolean();
        } else if (!see.isJsonPrimitive() || !"trigger".equalsIgnoreCase(see.getAsString())) {
            return false;
        }
        if (throughWalls) return true;
        BlockHitResult hit = level().clip(new ClipContext(getEyePosition(), target.getEyePosition(),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.MISS;
    }

    private void executeConfiguredActions(ServerLevel serverLevel, Entity target) {
        JsonElement actions = definition.thenActions;
        if (actions == null || actions.isJsonNull()) return;
        if (actions.isJsonArray()) {
            for (JsonElement action : actions.getAsJsonArray()) {
                if (action.isJsonObject()) executeConfiguredAction(serverLevel, target, action.getAsJsonObject());
            }
        } else if (actions.isJsonObject()) {
            executeConfiguredAction(serverLevel, target, actions.getAsJsonObject());
        }
    }

    private void executeConfiguredAction(ServerLevel serverLevel, Entity target, JsonObject action) {
        if (action.has("animation")) {
            String animation = action.get("animation").getAsString();
            if ("attack".equalsIgnoreCase(animation) || (definition.attackAnimation != null
                && (definition.attackAnimation.equalsIgnoreCase(animation)
                || ("animation." + definition.attackAnimation).equalsIgnoreCase(animation)))) {
                playAttackAnimation();
            }
            return;
        }
        if (action.has("Shoot") && action.get("Shoot").isJsonObject()) {
            shootAtTarget(serverLevel, target, action.getAsJsonObject("Shoot"));
            return;
        }
        if (action.has("sound")) {
            playConfiguredSound(serverLevel, action.get("sound"));
            return;
        }
        ScriptEngine.executeActions(action, serverLevel, target.blockPosition(), target);
    }

    private void playAttackAnimation() {
        entityData.set(ATTACK_ANIMATION_START_TICK, level().getGameTime() + 1L);
    }

    private void playConfiguredEntitySound(String soundId) {
        SoundEvent sound = getConfiguredSound(soundId);
        if (sound != null) playSound(sound, getSoundVolume(), getVoicePitch());
    }

    private SoundEvent getConfiguredSound(String soundId) {
        if (soundId == null || soundId.isBlank()) return null;
        String id = soundId.contains(":") ? soundId : "minecraft:" + soundId;
        ResourceLocation location = ResourceLocation.tryParse(id);
        return location == null ? null : BuiltInRegistries.SOUND_EVENT.getOptional(location).orElse(null);
    }

    private void playConfiguredSound(ServerLevel serverLevel, JsonElement soundElement) {
        String id;
        float volume = 1.0F;
        float pitch = 1.0F;
        if (soundElement.isJsonPrimitive()) {
            id = soundElement.getAsString();
        } else if (soundElement.isJsonObject() && soundElement.getAsJsonObject().has("id")) {
            JsonObject settings = soundElement.getAsJsonObject();
            id = settings.get("id").getAsString();
            volume = settings.has("volume") ? settings.get("volume").getAsFloat() : volume;
            pitch = settings.has("pitch") ? settings.get("pitch").getAsFloat() : pitch;
        } else {
            return;
        }
        if ("arrow.shoot".equalsIgnoreCase(id)) id = "minecraft:entity.arrow.shoot";
        SoundEvent sound = getConfiguredSound(id);
        if (sound != null) {
            serverLevel.playSound(null, getX(), getY(), getZ(), sound, SoundSource.NEUTRAL, volume, pitch);
        }
    }

    private void shootAtTarget(ServerLevel serverLevel, Entity target, JsonObject settings) {
        if (!settings.has("projectile")
            || (settings.has("in") && !"trigger".equalsIgnoreCase(settings.get("in").getAsString()))) return;
        ResourceLocation projectileId = ResourceLocation.tryParse(settings.get("projectile").getAsString());
        EntityType<?> projectileType = projectileId == null
            ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(projectileId).orElse(null);
        Entity created = projectileType == null ? null : projectileType.create(serverLevel);
        if (!(created instanceof Projectile projectile)) return;

        Vec3 start = position().add(0.0D, getBbHeight() * 0.5D, 0.0D);
        Vec3 destination = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
        Vec3 direction = destination.subtract(start);
        float yaw = (float) (Mth.atan2(direction.z, direction.x) * (180.0D / Math.PI)) - 90.0F;
        float pitch = (float) (-Mth.atan2(direction.y, direction.horizontalDistance()) * (180.0D / Math.PI));
        setYRot(yaw);
        yRotO = yaw;
        setXRot(pitch);
        xRotO = pitch;
        setYBodyRot(yaw);
        yBodyRotO = yaw;
        setYHeadRot(yaw);
        yHeadRotO = yaw;
        projectile.setOwner(this);
        projectile.moveTo(start.x, start.y, start.z, yaw, pitch);
        float baseInaccuracy = settings.has("inaccuracy") ? settings.get("inaccuracy").getAsFloat() : 1.0F;
        float inaccuracy = Mth.clamp(baseInaccuracy * (1.0F - definition.intelligence), 0.1F, baseInaccuracy);
        float speed = settings.has("speed") ? settings.get("speed").getAsFloat() : 1.5F;
        projectile.shoot(direction.x, direction.y, direction.z, speed, inaccuracy);
        if (settings.has("damage") && projectile instanceof AbstractArrow arrow) {
            arrow.setBaseDamage(settings.get("damage").getAsDouble() / speed);
        }
        if (serverLevel.addFreshEntity(projectile)) {
            playAttackAnimation();
            playConfiguredEntitySound(definition.attackSound);
        }
    }

    private static String normalizeEntityId(String id) {
        return id.contains(":") ? id : "minecraft:" + id;
    }
}