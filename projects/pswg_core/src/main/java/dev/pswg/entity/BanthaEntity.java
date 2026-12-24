package dev.pswg.entity;

import com.google.common.collect.ImmutableList;
import dev.pswg.container.GalaxiesEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.sensing.Sensor;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.ValueInput;import net.minecraft.world.level.storage.ValueOutput;import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector2f;
import org.jspecify.annotations.NonNull;
import org.w3c.dom.Attr;

public class BanthaEntity extends Animal implements PlayerRideable
{
	protected static final ImmutableList<SensorType<? extends Sensor<? super BanthaEntity>>> SENSORS = ImmutableList.of(
			SensorType.NEAREST_LIVING_ENTITIES,
			SensorType.NEAREST_PLAYERS,
			SensorType.HURT_BY,
			SensorType.NEAREST_ADULT,
			GalaxiesSensorTypes.BANTHA_TEMPTATIONS
	);
	protected static final ImmutableList<MemoryModuleType<?>> MEMORY_MODULES = ImmutableList.of(
			MemoryModuleType.PATH,
			MemoryModuleType.LOOK_TARGET,
			MemoryModuleType.WALK_TARGET,
			MemoryModuleType.NEAREST_LIVING_ENTITIES,
			MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE,
			MemoryModuleType.TEMPTATION_COOLDOWN_TICKS,
			MemoryModuleType.IS_SNIFFING,
			MemoryModuleType.TEMPTING_PLAYER,
			MemoryModuleType.HURT_BY,
			MemoryModuleType.LIKED_PLAYER,
			MemoryModuleType.BREED_TARGET,
			MemoryModuleType.IS_PANICKING,
			GalaxiesMemoryModuleTypes.CALL_COOLDOWN,
			GalaxiesMemoryModuleTypes.FORAGE_COOLDOWN,
			GalaxiesMemoryModuleTypes.FORAGE_TIME
	);
	private static final EntityDataAccessor<Boolean> PLAYER_BRED = SynchedEntityData.defineId(BanthaEntity.class, EntityDataSerializers.BOOLEAN);
	public final AnimationState callingAnimationState = new AnimationState();
	public final AnimationState forageAnimationState = new AnimationState();
	public final AnimationState sprintingAnimationState = new AnimationState();

	public BanthaEntity(EntityType<? extends Animal> type, Level world)
	{
		super(type, world);
	}

	protected Brain.Provider<BanthaEntity> createBrainProfile()
	{
		return Brain.provider(MEMORY_MODULES, SENSORS, body -> BanthaBrain.getActivities());
	}

	@Override
	protected @NonNull Brain<? extends LivingEntity> makeBrain(Brain.Packed packedBrain) {

		return BanthaBrain.create(this.createBrainProfile().makeBrain(this, packedBrain));
	}

	@Override
	public Brain<BanthaEntity> getBrain()
	{
		return (Brain<BanthaEntity>)super.getBrain();
	}

	@Override
	protected void customServerAiStep(ServerLevel level)
	{
		ProfilerFiller profiler = Profiler.get();
		profiler.push("banthaBrain");
		this.getBrain().tick((ServerLevel) this.level(), this);
		profiler.pop();
		profiler.push("banthaActivityUpdate");
		BanthaBrain.updateActivities(this);
		profiler.pop();
		super.baseTick();
	}

	public static AttributeSupplier.Builder createAttributes()
	{
		return Mob
				.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 40.0D)
				.add(Attributes.MOVEMENT_SPEED, 0.1F)
				.add(Attributes.TEMPT_RANGE, 8);
	}

	@Override
	public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason spawnReason, @Nullable SpawnGroupData groupData)
	{
		this.getBrain().setMemory(GalaxiesMemoryModuleTypes.FORAGE_COOLDOWN, 10);
		this.getBrain().setMemory(GalaxiesMemoryModuleTypes.CALL_COOLDOWN, 1200);
		return super.finalizeSpawn(level, difficulty, spawnReason, groupData);
	}

	@Override
    public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
		BanthaEntity banthaEntity = GalaxiesEntities.BANTHA.create(level, EntitySpawnReason.BREEDING);
		banthaEntity.setPlayerBred(true);
		return banthaEntity;
    }


	@Override
    public void spawnChildFromBreeding(ServerLevel level, Animal partner) {
		int count = random.nextIntBetweenInclusive(1, 2);
		for (int i = 0; i < count; i++) {
			super.spawnChildFromBreeding(level, partner);
		}
    }

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack itemStack = player.getItemInHand(hand);
		InteractionResult actionResult = itemStack.interactLivingEntity(player, this, hand);
		if (actionResult.consumesAction())
		{
			return actionResult;
		}
		else if (this.isFood(itemStack))
		{
			boolean bl = this.receiveFood(player, itemStack);
			if (!player.getAbilities().instabuild) {
				itemStack.consume(1, player);
			}

			if (this.level().isClientSide()) {
				return InteractionResult.CONSUME;
			} else {
				return bl ? InteractionResult.SUCCESS : InteractionResult.PASS;
			}
		}
		else {
			if (this.getPassengers().size() < 2 && !this.isBaby())
			{
				if (!this.level().isClientSide())
				{
					player.setYRot(this.getYRot());
					player.setXRot(this.getXRot());
					player.startRiding(this);
				}
			}

			return InteractionResult.SUCCESS;
		}
	}

	@Override
	public void tick()
	{
		super.tick();
	}

	@Override
	public void handleEntityEvent(@EntityEvent.Value byte id) {
		if (id == 4)
		{
			this.callingAnimationState.start(this.age);
		}
		else if (id == 6)
		{
			this.forageAnimationState.start(this.age);
		}
		else if (id == 7)
		{
			for (int i = 0; i < 7; ++i)
			{
				double d = this.random.nextGaussian() * 0.02;
				double e = this.random.nextGaussian() * 0.02;
				double f = this.random.nextGaussian() * 0.02;
				this.level().addParticle(ParticleTypes.SMOKE, this.getRandomX(1.0), this.getRandomY() + 0.5, this.getRandomZ(1.0), d, e, f);
			}
		}
		else
		{
			super.handleEntityEvent(id);
		}
	}


	private boolean receiveFood(Player player, ItemStack item) {
		if (!this.isFood(item))
		{
			return false;
		}
		else
		{
			boolean bl = this.getHealth() < this.getMaxHealth();
			if (bl)
			{
				this.heal(2.0F);
			}
			boolean bl2 = this.getBabyStartAge() == 0 && this.canFallInLove();
			if (bl2)
			{
				this.setInLove(player);
			}
			boolean bl3 = this.isBaby();
			if (bl3)
			{
				this.level().addParticle(ParticleTypes.HAPPY_VILLAGER, this.getRandomX(1.0), this.getRandomY() + 0.5, this.getRandomZ(1.0), 0.0, 0.0, 0.0);
				if (!this.level().isClientSide())
				{
					this.ageUp(10);
				}
			}
			if (!bl && !bl2 && !bl3)
			{
				return false;
			} else {
				if (!this.isSilent())
				{
					SoundEvent soundEvent = SoundEvents.CAMEL_SIT;
					if (soundEvent != null)
					{
						this.level().playSound(null, this.getX(), this.getY(), this.getZ(), soundEvent, this.getSoundSource(), 1.0F, 1.0F + (this.random.nextFloat() - this.random.nextFloat()) * 0.2F);
					}
				}
				this.gameEvent(GameEvent.EAT);
				return true;
			}
		}
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder entityData)
	{
		super.defineSynchedData(entityData);
		entityData.define(PLAYER_BRED, false);
	}

	@Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
		this.setPlayerBred(input.getBooleanOr("PlayerBred", false));
    }

	@Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
		output.putBoolean("PlayerBred", this.isPlayerBred());
    }

	public boolean isPlayerBred() {
		return this.getEntityData().get(PLAYER_BRED);
	}

	public void setPlayerBred(boolean playerBred)
	{
		this.getEntityData().set(PLAYER_BRED, playerBred);
	}

	@Override
	public ItemStack getItemBySlot(EquipmentSlot slot) {
		return ItemStack.EMPTY;
	}

	@Override
    public void setItemSlot(EquipmentSlot slot, ItemStack itemStack) {

    }

	@Override
	public HumanoidArm getMainArm()
	{
		return HumanoidArm.LEFT;
	}

	@Override
	protected boolean couldAcceptPassenger() {
		return this.isAlive() && !this.isBaby();
	}

	/*@Override
	public void saddle(@Nullable SoundSource sound)
	{
	}*/


	@Override
	public boolean isFood(ItemStack stack)
	{
		return BanthaBrain.getTemptItems().test(stack);
	}

	@Override
    protected void tickRidden(Player controller, Vec3 riddenInput) {
		super.tickRidden(controller, riddenInput);
		if (!this.isPlayerBred()) {
			this.ejectPassengers();
		}
		Vector2f vec2f = this.getControlledRotation(controller);
		this.setRot(vec2f.y, vec2f.x);
		this.yRotO = this.yBodyRot = this.yHeadRot = this.getYRot();
    }

	protected Vector2f getControlledRotation(LivingEntity controllingPassenger)
	{
		return new Vector2f(controllingPassenger.getXRot() * 0.5F, controllingPassenger.getYRot());
	}

	@Override
	protected Vec3 getRiddenInput(Player controller, Vec3 selfInput) {
		if (!this.isPlayerBred()) return Vec3.ZERO;

		float f = controller.xxa * 0.5F;
		float g = controller.zza;
		if (g <= 0.0F) {
			g *= 0.25F;
		}
		return new Vec3(f, 0.0, g);
	}

	@Nullable
	@Override
	public LivingEntity getControllingPassenger()
	{
		Entity entity = this.getFirstPassenger();
		if (entity instanceof Player Player)
		{
			return Player;
		}
		return super.getControllingPassenger();
	}

	@Override
	protected float getRiddenSpeed(Player controller) {
		float f = controller.isSprinting() ? 0.1F : 0.0F;
		return (float)this.getAttributeValue(Attributes.MOVEMENT_SPEED) + f;
	}

	@Override
	public boolean canSprint() {
		return true;
	}

	@Override
	public Vec3 getLeashOffset(float partialTicks)
	{
		return new Vec3(0.0, 0.675F * this.getEyeHeight(), this.getBbWidth() * 0.4F);
	}

	@Override
	public boolean pswg$isLeftUsingItem()
	{
		return false;
	}

	@Override
	public void pswg$stopLeftUsingItem()
	{

	}

	@Override
	public ItemStack pswg$getLeftActiveItemStack()
	{
		return null;
	}

	@Override
	public int pswg$getItemLeftUseTimeLeft()
	{
		return 0;
	}

	@Override
	public void pswg$tickLeftActiveItemStack()
	{

	}

	@Override
	public void pswg$clearLeftActiveItem()
	{

	}

	@Override
	public void pswg$setLeftUsingItem(boolean isLeftUsing)
	{

	}

	@Override
	public void pswg$setLeftActiveItemStack(ItemStack stack)
	{

	}

	@Override
	public void pswg$setItemLeftUseTimeLeft(int timeLeft)
	{

	}

	@Override
	public void pswg$tickItemStackLeftUsage(ItemStack stack)
	{

	}

	@Override
	public void pswg$consumeLeftItem()
	{

	}

	@Override
	public void pswg$setCurrentHandLeft(InteractionHand hand)
	{

	}
}