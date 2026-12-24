package dev.pswg.entity;

import com.google.common.collect.Maps;
import dev.pswg.Galaxies;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.sensing.Sensor;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.entity.ai.sensing.TemptingSensor;

import java.util.Map;
import java.util.function.Supplier;

public class GalaxiesSensorTypes
{
	public static final Map<Identifier, SensorType<?>> SENSOR_TYPES = Maps.newLinkedHashMap();

	public static final SensorType<TemptingSensor> BANTHA_TEMPTATIONS = register("bantha_temptations", () -> new TemptingSensor(BanthaBrain.getTemptItems()));

	private static <U extends Sensor<?>> SensorType<U> register(String string, Supplier<U> supplier) {
		SensorType<U> sensorType = new SensorType<>(supplier);
		SENSOR_TYPES.put(Galaxies.id(string), sensorType);
		return sensorType;
	}

	public static void register()
	{
		SENSOR_TYPES.forEach((resourceLocation, sensorType) -> Registry.register(BuiltInRegistries.SENSOR_TYPE, resourceLocation, sensorType));
	}
}
