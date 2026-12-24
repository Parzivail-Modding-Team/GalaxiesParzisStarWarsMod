package dev.pswg.entity;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;
import com.mojang.datafixers.util.Pair;
import dev.pswg.Galaxies;
import dev.pswg.container.GalaxiesEntities;import dev.pswg.container.GalaxiesItems;
import dev.pswg.mixin.accesors.AnimalMakeLoveAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Unit;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.ActivityData;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.*;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;import java.util.HashSet;
import java.util.List;
import java.util.function.Predicate;

public class BanthaBrain
{
	protected static Brain<?> create(Brain<BanthaEntity> brain)
	{
		initCoreActivity();
		initIdleActivities();
		brain.setCoreActivities(ImmutableSet.of(Activity.CORE));
		brain.setDefaultActivity(Activity.IDLE);
		brain.clearMemories();
		return brain;
	}

	private static ActivityData<BanthaEntity> initCoreActivity() {
		return ActivityData.create(
				Activity.CORE,
				0,
				ImmutableList.of(
						new Swim<>(0.8F),
						new AnimalPanic<>(2.5F),
						new LookAtTargetSink(45, 90),
						new MoveToTargetSink(), // this might be the WanderAroundTask from old mappings	, will have to check
						//new WanderAroundTask(),
						new CountDownCooldownTicks(MemoryModuleType.TEMPTATION_COOLDOWN_TICKS),
						new CountDownCooldownTicks(GalaxiesMemoryModuleTypes.CALL_COOLDOWN),
						new CountDownCooldownTicks(GalaxiesMemoryModuleTypes.FORAGE_COOLDOWN)

				)
		);
	}

	public static ActivityData<BanthaEntity> initIdleActivities()
	{
		return ActivityData.create(
				Activity.IDLE,
				ImmutableList.of(
						Pair.of(0, new BanthaBreed(GalaxiesEntities.BANTHA, 1.0F, 4)),
						Pair.of(1, new FollowTemptation(entity -> 1.25F)),
						Pair.of(2, new Bray()),
						Pair.of(3, new Forage()),
						Pair.of(4, new RunOne<>(ImmutableList.of(
								Pair.of(RandomStroll.stroll(1.0F), 2),
								Pair.of(SetWalkTargetFromLookTarget.create(1.0F, 3), 2),
								Pair.of(new DoNothing(30, 60), 1)
						)))
				),
				new HashSet<>(),
				new HashSet<>()
		);
	}

	public static void updateActivities(BanthaEntity bantha)
	{
		bantha.getBrain().setActiveActivityToFirstValid(ImmutableList.of(Activity.IDLE));
	}
	public static List<ActivityData<BanthaEntity>> getActivities() {
		return List.of(initCoreActivity(), initIdleActivities());
	}


	public static Predicate<ItemStack> getTemptItems() {
		return i -> i.is(GalaxiesItems.Tags.BANTHA_TEMPT_ITEMS);
	}

	public static class Bray extends Behavior<BanthaEntity> {
		private final UniformInt cooldown = UniformInt.of(2400, 6000);

		public Bray()
		{
			super(ImmutableMap.of(GalaxiesMemoryModuleTypes.CALL_COOLDOWN, MemoryStatus.VALUE_ABSENT));
		}

		@Override
		protected boolean checkExtraStartConditions(ServerLevel level, BanthaEntity entity) {
			return entity.onGround();
		}

		@Override
		protected void start(ServerLevel level, BanthaEntity entity, long timestamp) {
			entity.playSound(SoundEvents.CAMEL_SIT, 3.0F, -0.5F);
			entity.level().broadcastEntityEvent(entity, (byte)4);
			entity.getBrain().isMemoryValue(GalaxiesMemoryModuleTypes.CALL_COOLDOWN, cooldown.sample(entity.getRandom()));
		}

	}

	public static class Forage extends Behavior<BanthaEntity> {
		private final UniformInt cooldown = UniformInt.of(2400, 6000);

		public Forage()
		{
			super(ImmutableMap.of(
					MemoryModuleType.IS_PANICKING, MemoryStatus.VALUE_ABSENT,
					GalaxiesMemoryModuleTypes.FORAGE_COOLDOWN, MemoryStatus.VALUE_ABSENT,
					GalaxiesMemoryModuleTypes.FORAGE_TIME, MemoryStatus.REGISTERED
			), 26);
		}

		@Override
		protected boolean checkExtraStartConditions(ServerLevel world, BanthaEntity entity)
		{
			return isGrassBlock(world, entity);
		}

		@Override
		protected boolean canStillUse(ServerLevel level, BanthaEntity body, long timestamp) {
			return true;
		}

		@Override
		protected void start(ServerLevel level, BanthaEntity entity, long timestamp) {
			entity.level().broadcastEntityEvent(entity, (byte)6);
			entity.getBrain().setMemoryWithExpiry(GalaxiesMemoryModuleTypes.FORAGE_TIME, Unit.INSTANCE, 25);
		}

		@Override
		protected void tick(ServerLevel level, BanthaEntity entity, long timestamp) {
			entity.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
			if (!entity.getBrain().hasMemoryValue(GalaxiesMemoryModuleTypes.FORAGE_TIME))
			{
				Vec3 add = entity.position().add(entity.getLookAngle().scale(1.4));
				BlockPos pos = BlockPos.containing(add.x, add.y, add.z).below();
				Vec3 center = Vec3.atCenterOf(pos);
				BlockPos centerPos = BlockPos.containing(center.x, center.y, center.z);
				if (isGrassBlock(level, entity))
				{
					level.setBlockAndUpdate(centerPos, Blocks.DIRT.defaultBlockState());
					level.levelEvent(2001, centerPos, Block.getId(Blocks.GRASS_BLOCK.defaultBlockState()));
				}
			}
		}

		@Override
		protected void stop(ServerLevel level, BanthaEntity entity, long timestamp) {
			entity.getBrain().isMemoryValue(GalaxiesMemoryModuleTypes.FORAGE_COOLDOWN, cooldown.sample(entity.getRandom()));
		}

		private boolean isGrassBlock(ServerLevel world, BanthaEntity entity) {
			Vec3 add = entity.position().add(entity.getLookAngle().scale(1.4));
			BlockPos pos = BlockPos.containing(add.x, add.y, add.z).below();
			Vec3 center = Vec3.atCenterOf(pos);
			BlockPos centerPos = BlockPos.containing(center.x, center.y, center.z);
			return world.getBlockState(centerPos).is(Blocks.GRASS_BLOCK);
		}

	}

	public static class BanthaBreed extends AnimalMakeLove {
		private final float speed;
		private final int breedDistance;

		public BanthaBreed(EntityType<? extends Animal> targetType, float speed, int breedDistance)
		{
			super(targetType, speed, breedDistance);
			this.speed = speed;
			this.breedDistance = breedDistance;
		}

		@Override
		protected void tick(ServerLevel ServerLevel, Animal animalEntity, long l)
		{
			Animal animalEntity2 = this.getBreedTarget(animalEntity);
			BehaviorUtils.lockGazeAndWalkToEachOther(animalEntity, animalEntity2, speed, breedDistance);
			if (animalEntity.closerThan(animalEntity2, breedDistance))
			{
				if (l >= ((AnimalMakeLoveAccessor)this).spawnChildAtTime())
				{
					animalEntity.spawnChildFromBreeding(ServerLevel, animalEntity2);
					animalEntity.getBrain().eraseMemory(MemoryModuleType.BREED_TARGET);
					animalEntity2.getBrain().eraseMemory(MemoryModuleType.BREED_TARGET);
				}
			}
		}

		private Animal getBreedTarget(Animal animal) {
			return (Animal)animal.getBrain().getMemory(MemoryModuleType.BREED_TARGET).get();
		}
	}

}