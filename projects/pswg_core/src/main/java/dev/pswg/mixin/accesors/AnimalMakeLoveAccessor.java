package dev.pswg.mixin.accesors;

import net.minecraft.world.entity.ai.behavior.AnimalMakeLove;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AnimalMakeLove.class)
public interface AnimalMakeLoveAccessor {
    @Accessor("spawnChildAtTime")
    long spawnChildAtTime();
}
