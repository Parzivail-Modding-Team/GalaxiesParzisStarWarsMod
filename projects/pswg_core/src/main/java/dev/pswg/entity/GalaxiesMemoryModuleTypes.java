package dev.pswg.entity;

import com.google.common.collect.Maps;
import com.mojang.serialization.Codec;
import dev.pswg.Galaxies;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

import java.util.Map;
import java.util.Optional;

public class GalaxiesMemoryModuleTypes {
    public static final Map<Identifier, MemoryModuleType<?>> MEMORY_MODULE_TYPES = Maps.newLinkedHashMap();

    public static final MemoryModuleType<Integer> CALL_COOLDOWN = register("call_cooldown", Codec.INT);
    public static final MemoryModuleType<Unit> FORAGE_TIME = register("forage_time", Unit.CODEC);
    public static final MemoryModuleType<Integer> FORAGE_COOLDOWN = register("forage_cooldown", Codec.INT);

    private static <U> MemoryModuleType<U> register(String string, Codec<U> codec)
    {
        MemoryModuleType<U> memoryModuleType = new MemoryModuleType<>(Optional.of(codec));
        MEMORY_MODULE_TYPES.put(Galaxies.id(string), memoryModuleType);
        return memoryModuleType;
    }

    private static <U> MemoryModuleType<U> register(String string)
    {
        MemoryModuleType<U> memoryModuleType = new MemoryModuleType<>(Optional.empty());
        MEMORY_MODULE_TYPES.put(Galaxies.id(string), memoryModuleType);
        return memoryModuleType;
    }

    public static void register()
    {
        MEMORY_MODULE_TYPES.forEach((resourceLocation, memoryModuleType) -> Registry.register(BuiltInRegistries.MEMORY_MODULE_TYPE, resourceLocation, memoryModuleType));
    }

}