package org.Lyosha008.radlink;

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
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class CustomMob extends PathfinderMob {
    private static final EntityDataAccessor<Long> ATTACK_ANIMATION_START_TICK =
        SynchedEntityData.defineId(CustomMob.class, EntityDataSerializers.LONG);
    private final CustomDefinitions.CustomMobDefinition definition;
    private Vec3 explosionKnockbackVelocity;
    private boolean suppressExplosionKnockback;
    private int nextTriggerTick;

    public CustomMob(EntityType<? extends PathfinderMob> entityType, Level level) {
        super(entityType, level);
        this.definition = CustomMobPlatform.getDefinition(entityType);
        if (this.definition == null) {
            throw new IllegalStateException("Missing RadLink custom mob definition for " + entityType);
        }
        if (definition.afraidOfWater) {
            setPathfindingMalus(BlockPathTypes.WATER, -1.0F);
        }
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(ATTACK_ANIMATION_START_TICK, 0L);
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
    protected void registerGoals() {
        CustomDefinitions.CustomMobDefinition definition = CustomMobPlatform.getDefinition(getType());
        if (definition == null) {
            throw new IllegalStateException("Missing RadLink custom mob definition for " + getType());
        }
        if (definition.canMove) {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 1.0D));
        }
        if (definition.lookAtPlayer) {
            goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8.0F));
        }
        if (definition.randomLookAround) {
            goalSelector.addGoal(4, new RandomLookAroundGoal(this));
        }

        if (definition.zombifiedPiglinAnger) {
            targetSelector.addGoal(0, createZombifiedPiglinTargetGoal());
        }
        if (definition.canMove && "hostile".equalsIgnoreCase(definition.behavior)) {
            targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
            goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0D, false));
        } else if (definition.canMove && "neutral".equalsIgnoreCase(definition.behavior)) {
            if (!definition.zombifiedPiglinAnger) {
                targetSelector.addGoal(1, new HurtByTargetGoal(this));
            }
            goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0D, false));
        } else if (definition.canMove && definition.zombifiedPiglinAnger) {
            goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0D, false));
        }
    }

    private HurtByTargetGoal createZombifiedPiglinTargetGoal() {
        return new HurtByTargetGoal(this) {
            @Override
            protected void alertOther(Mob other, LivingEntity attacker) {
                if (other instanceof CustomMob customMob && customMob.definition.zombifiedPiglinAnger) {
                    super.alertOther(other, attacker);
                }
            }
        }.setAlertOthers(CustomMob.class);
    }

    @Override
    public MobType getMobType() {
        if (definition.undead) {
            return MobType.UNDEAD;
        }
        return definition.arthropod ? MobType.ARTHROPOD : super.getMobType();
    }

    @Override
    public boolean isSensitiveToWater() {
        return definition.afraidOfWater;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        SoundEvent sound = definition == null ? null : getConfiguredSound(definition.ambientSound);
        return sound == null ? super.getAmbientSound() : sound;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) {
        SoundEvent sound = definition == null ? null : getConfiguredSound(definition.hurtSound);
        return sound == null ? super.getHurtSound(damageSource) : sound;
    }

    @Override
    protected SoundEvent getDeathSound() {
        SoundEvent sound = definition == null ? null : getConfiguredSound(definition.deathSound);
        return sound == null ? super.getDeathSound() : sound;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState blockState) {
        SoundEvent sound = definition == null ? null : getConfiguredSound(definition.stepSound);
        if (sound == null) {
            super.playStepSound(pos, blockState);
        } else {
            playSound(sound, getSoundVolume(), getVoicePitch());
        }
    }

    public CustomDefinitions.CustomMobDefinition getDefinition() {
        return definition;
    }

    public boolean isHostile() {
        return "hostile".equalsIgnoreCase(definition.behavior);
    }

    public boolean isNeutral() {
        return "neutral".equalsIgnoreCase(definition.behavior);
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

    public float getAttackAnimationElapsed() {
        long startTick = entityData.get(ATTACK_ANIMATION_START_TICK);
        return startTick == 0L ? -1.0F : level().getGameTime() - startTick;
    }

    @Override
    public boolean isPushable() {
        return (definition == null || definition.canMove && definition.canBePushed) && super.isPushable();
    }

    @Override
    public void setJumping(boolean jumping) {
        super.setJumping((definition == null || definition.canJump) && jumping);
    }

    @Override
    protected void jumpFromGround() {
        if (definition == null || definition.canJump) {
            super.jumpFromGround();
        }
    }

    @Override
    public void knockback(double strength, double x, double z) {
        if (definition == null || definition.canMove && definition.canBeKnockedBack) {
            super.knockback(strength, x, z);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (definition != null && !definition.canBeHurtByPlayers && source.getEntity() instanceof Player) {
            return false;
        }
        boolean explosionDamage = source.is(DamageTypeTags.IS_EXPLOSION);
        boolean hurt = super.hurt(source, amount);
        if (explosionDamage && definition != null
            && (!definition.canMove || !definition.canBePushedByExplosions)) {
            explosionKnockbackVelocity = getDeltaMovement();
            suppressExplosionKnockback = true;
        }
        return hurt;
    }

    @Override
    public void setDeltaMovement(Vec3 movement) {
        if (suppressExplosionKnockback) {
            suppressExplosionKnockback = false;
            Vec3 velocity = explosionKnockbackVelocity;
            explosionKnockbackVelocity = null;
            super.setDeltaMovement(velocity == null ? movement : velocity);
            return;
        }
        super.setDeltaMovement(movement);
    }

    @Override
    public void tick() {
        suppressExplosionKnockback = false;
        explosionKnockbackVelocity = null;
        super.tick();
        tickConfiguredTrigger();
    }

    @SuppressWarnings("deprecation")
    private void tickConfiguredTrigger() {
        if (level().isClientSide || !(level() instanceof ServerLevel serverLevel)
            || definition.trigger == null || !definition.trigger.has("detected")
            || !definition.trigger.get("detected").isJsonObject()
            || tickCount < nextTriggerTick) {
            return;
        }

        JsonObject detected = definition.trigger.getAsJsonObject("detected");
        if (!detected.has("type") || !detected.get("type").isJsonPrimitive()) {
            return;
        }
        String typeId = detected.get("type").getAsString();
        ResourceLocation location = ResourceLocation.tryParse(typeId.contains(":") ? typeId : "minecraft:" + typeId);
        EntityType<?> targetType = location == null ? null : BuiltInRegistries.ENTITY_TYPE.get(location);
        if (targetType == null) {
            return;
        }

        double range = definition.detectionRange;
        Entity target = serverLevel.getEntities(this, getBoundingBox().inflate(range),
                candidate -> candidate.isAlive() && candidate.getType() == targetType)
            .stream()
            .min(java.util.Comparator.comparingDouble(this::distanceToSqr))
            .orElse(null);
        if (target == null) {
            return;
        }

        if (definition.ifCondition != null && !definition.ifCondition.isJsonNull()) {
            if (!checkIfCondition(definition.ifCondition, target)) {
                return;
            }
        }

        nextTriggerTick = tickCount + definition.triggerCooldownTicks;
        executeConfiguredActions(serverLevel, target);
    }

    private boolean checkIfCondition(JsonObject ifCondition, Entity target) {
        if (ifCondition.has("see")) {
            JsonElement seeElem = ifCondition.get("see");
            boolean throughWalls = false;

            if (seeElem.isJsonObject()) {
                JsonObject seeObj = seeElem.getAsJsonObject();
                if (!"trigger".equalsIgnoreCase(seeObj.get("target").getAsString())) {
                    return false;
                }
                throughWalls = seeObj.has("throughWalls") && seeObj.get("throughWalls").getAsBoolean();
            } else if (seeElem.isJsonPrimitive()) {
                if (!"trigger".equalsIgnoreCase(seeElem.getAsString())) {
                    return false;
                }
            } else {
                return false;
            }

            if (throughWalls) {
                return true;
            }
            return canSeeTarget(target);
        }
        return true;
    }

    private boolean canSeeTarget(Entity target) {
        Vec3 eyePos = this.getEyePosition();
        Vec3 targetEyePos = target.getEyePosition();

        ClipContext context = new ClipContext(eyePos, targetEyePos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this);
        BlockHitResult hit = level().clip(context);

        if (hit == null || hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        return false;
    }

    private void executeConfiguredActions(ServerLevel serverLevel, Entity target) {
        JsonElement actions = definition.thenActions;
        if (actions == null || actions.isJsonNull()) {
            return;
        }
        if (actions.isJsonArray()) {
            for (JsonElement action : actions.getAsJsonArray()) {
                if (action.isJsonObject()) {
                    executeConfiguredAction(serverLevel, target, action.getAsJsonObject());
                }
            }
        } else if (actions.isJsonObject()) {
            executeConfiguredAction(serverLevel, target, actions.getAsJsonObject());
        }
    }

    private void executeConfiguredAction(ServerLevel serverLevel, Entity target, JsonObject action) {
        if (action.has("animation")) {
            String animation = action.get("animation").getAsString();
            if ("attack".equalsIgnoreCase(animation)
                || (definition.attackAnimation != null && definition.attackAnimation.equalsIgnoreCase(animation))
                || (definition.attackAnimation != null
                    && ("animation." + definition.attackAnimation).equalsIgnoreCase(animation))) {
                playAttackAnimation();
            }
            return;
        }
        if (action.has("sound")) {
            playConfiguredSound(serverLevel, action.get("sound"));
            return;
        }
        if (action.has("Shoot") && action.get("Shoot").isJsonObject()) {
            shootAtTrigger(serverLevel, target, action.getAsJsonObject("Shoot"));
            return;
        }
        if (action.has("move") && action.get("move").isJsonObject()) {
            ScriptRuntimeServices.startMobPath(this, action.getAsJsonObject("move"));
            return;
        }
        ScriptEngine.executeActions(action, serverLevel, target.blockPosition(), target);
    }

    private void playAttackAnimation() {
        if (!level().isClientSide) {
            entityData.set(ATTACK_ANIMATION_START_TICK, level().getGameTime() + 1L);
        }
    }

    private void playConfiguredEntitySound(String soundId) {
        SoundEvent sound = getConfiguredSound(soundId);
        if (sound != null) {
            playSound(sound, getSoundVolume(), getVoicePitch());
        }
    }

    private SoundEvent getConfiguredSound(String soundId) {
        if (soundId == null || soundId.isBlank()) {
            return null;
        }
        String normalizedId = soundId.contains(":") ? soundId : "minecraft:" + soundId;
        ResourceLocation location = ResourceLocation.tryParse(normalizedId);
        return location == null ? null : BuiltInRegistries.SOUND_EVENT.get(location);
    }

    private void playConfiguredSound(ServerLevel serverLevel, JsonElement soundElement) {
        String soundId;
        float volume = 1.0F;
        float pitch = 1.0F;
        if (soundElement.isJsonPrimitive()) {
            soundId = soundElement.getAsString();
        } else if (soundElement.isJsonObject()) {
            JsonObject sound = soundElement.getAsJsonObject();
            if (!sound.has("id")) {
                return;
            }
            soundId = sound.get("id").getAsString();
            volume = sound.has("volume") ? sound.get("volume").getAsFloat() : volume;
            pitch = sound.has("pitch") ? sound.get("pitch").getAsFloat() : pitch;
        } else {
            return;
        }

        if ("arrow.shoot".equalsIgnoreCase(soundId)) {
            soundId = "minecraft:entity.arrow.shoot";
        } else if (!soundId.contains(":")) {
            soundId = "minecraft:" + soundId;
        }
        ResourceLocation location = ResourceLocation.tryParse(soundId);
        SoundEvent sound = location == null ? null : BuiltInRegistries.SOUND_EVENT.get(location);
        if (sound != null) {
            serverLevel.playSound(null, getX(), getY(), getZ(), sound, SoundSource.NEUTRAL, volume, pitch);
        }
    }

    private void shootAtTrigger(ServerLevel serverLevel, Entity target, JsonObject settings) {
        if (!settings.has("projectile")
            || (settings.has("in") && !"trigger".equalsIgnoreCase(settings.get("in").getAsString()))) {
            return;
        }
        ResourceLocation location = ResourceLocation.tryParse(settings.get("projectile").getAsString());
        EntityType<?> projectileType = location == null ? null : BuiltInRegistries.ENTITY_TYPE.get(location);
        Entity entity = projectileType == null ? null : projectileType.create(serverLevel);
        if (!(entity instanceof Projectile projectile)) {
            return;
        }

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
        float finalInaccuracy = Mth.clamp(baseInaccuracy * (1.0F - definition.intelligence), 0.1F, baseInaccuracy);
        float speed = settings.has("speed") ? settings.get("speed").getAsFloat() : 1.5F;
        projectile.shoot(direction.x, direction.y, direction.z, speed, finalInaccuracy);
        if (settings.has("damage")) {
            double desiredDamage = settings.get("damage").getAsDouble();
            if (projectile instanceof AbstractArrow arrow) {
                double baseDamage = desiredDamage / (double) speed;
                arrow.setBaseDamage(baseDamage);
            }
        }
        if (serverLevel.addFreshEntity(projectile)) {
            playAttackAnimation();
            playConfiguredEntitySound(definition.attackSound);
        }
    }

    @Override public boolean isNoGravity() {return (definition!=null&&!definition.hasGravity) || super.isNoGravity();}


    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return definition == null || definition.despawn;
    }

    @Override
    public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {
        return (definition != null && !definition.canBeHurt) || super.isInvulnerableTo(source);
    }

    @Override
    public Component getName() {
        return definition.name == null || definition.name.isBlank()
            ? super.getName()
            : Component.literal(CustomMobPlatform.resolveName(definition.name));
    }
}
