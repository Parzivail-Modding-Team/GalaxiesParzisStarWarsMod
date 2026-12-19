package dev.pswg;

import dev.pswg.api.GalaxiesClientAddon;
import dev.pswg.container.GalaxiesItems;
import dev.pswg.container.GalaxiesParticleTypes;
import dev.pswg.container.GalaxiesScreenHandlerTypes;
import dev.pswg.input.GalaxiesKeybinds;
import dev.pswg.interaction.GalaxiesEntityLeftClickClientManager;
import dev.pswg.interaction.GalaxiesPlayerClientActionManager;
import dev.pswg.interaction.RecoilClient;
import dev.pswg.item.GalaxiesDrinkTintSource;
import dev.pswg.model.g3d.G3dTextureBindings;
import dev.pswg.networking.GalaxiesEntitySpawnS2CPacket;
import dev.pswg.networking.IPreciseSpawnDataEntity;
import dev.pswg.networking.PreciseVelocityParticleS2CPayload;
import dev.pswg.particle.ShortFlameParticle;
import dev.pswg.particle.SmallFlashParticle;
import dev.pswg.rendering.g3d.G3dArmorRenderer;
import dev.pswg.rendering.g3d.G3dClientModels;
import dev.pswg.rendering.models.PswgBlockModelPlugin;
import dev.pswg.rendering.ptex.PtexSpriteSource;
import dev.pswg.rendering.ptex.PtexTextures;
import dev.pswg.screens.CrateGenericSmallScreen;
import dev.pswg.world.GameTimeClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Optional;

/**
 * The main entrypoint for PSWG client-side registration
 */
public class GalaxiesClient implements ClientModInitializer
{
	private static final Minecraft client = Minecraft.getInstance();

	/**
	 * A translatable text with two parameters: the keybind value, and the hint text
	 */
	public static final String I18N_KEYBIND_HINT_KEY = getI18nKey(Galaxies.id("hint.keybind"));

	/**
	 * Gets the fractional number of ticks accumulated in the frames rendered
	 * since the last game tick
	 *
	 * @return The fractional number of ticks [0,1)
	 */
	public static float getTickDelta()
	{
		return client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
	}

	/**
	 * Gets a translatable text with a keybind value and hint text
	 *
	 * @param keyBinding The keybind to get the value for
	 * @param hint       The hint text to display
	 *
	 * @return A translatable text with the keybind value and hint text
	 */
	public static Component getKeybindHint(KeyMapping keyBinding, Component hint)
	{
		return Component.translatable(I18N_KEYBIND_HINT_KEY, keyBinding.getTranslatedKeyMessage(), hint);
	}

	/**
	 * Gets a text translation key for the given identifier
	 *
	 * @param identifier The identifier to get a translation key for
	 *
	 * @return The translation key for the given identifier
	 */
	public static String getI18nKey(Identifier identifier)
	{
		return String.format("text.%s.%s", identifier.getNamespace(), identifier.getPath());
	}

	@Override
	public void onInitializeClient()
	{
		GalaxiesKeybinds.initialize();

		GalaxiesEntityLeftClickClientManager.initialize();
		GalaxiesPlayerClientActionManager.initialize();

		// Forward spawn packets to the network handler
		ClientPlayNetworking.registerGlobalReceiver(GalaxiesEntitySpawnS2CPacket.ID, (galaxiesEntitySpawnS2CPacket, context) -> {
			Optional.ofNullable(context.client())
			        .map(Minecraft::getConnection)
			        .ifPresent(handler -> {
				        handler.handleAddEntity(galaxiesEntitySpawnS2CPacket.toVanillaPacket());

				        var world = context.client().level;
				        if (world == null)
				        {
					        return;
				        }

				        var entity = world.getEntity(galaxiesEntitySpawnS2CPacket.getEntityId());
				        if (entity instanceof IPreciseSpawnDataEntity preciseSpawnDataEntity)
				        {
					        preciseSpawnDataEntity.applySpawnData(galaxiesEntitySpawnS2CPacket);
				        }
			        });
		});

		ClientPlayNetworking.registerGlobalReceiver(PreciseVelocityParticleS2CPayload.TYPE, (preciseVelocityParticleS2CPayload, context) -> {
			double x = preciseVelocityParticleS2CPayload.posVector().x;
			double y = preciseVelocityParticleS2CPayload.posVector().y;
			double z = preciseVelocityParticleS2CPayload.posVector().z;
			double vX = preciseVelocityParticleS2CPayload.velocityVector().x;
			double vY = preciseVelocityParticleS2CPayload.velocityVector().y;
			double vZ = preciseVelocityParticleS2CPayload.velocityVector().z;
			ParticleOptions particleEffect = preciseVelocityParticleS2CPayload.particleEffect();
			context.client().particleEngine.createParticle(particleEffect, x, y, z, vX, vY, vZ);
		});

		// Atlas sources prepare images before the model plugin bakes geometry.
		Registry.register(BuiltInClientRegistries.SPRITE_SOURCE_TYPE, Galaxies.id("ptex"), PtexSpriteSource.CODEC);
		G3dClientModels.register();

		// Register runtime texture services
		PtexTextures.LOADER.register();

		//Register tints
		Registry.register(BuiltInClientRegistries.ITEM_TINT_SOURCE_TYPE, Galaxies.id("drink"), GalaxiesDrinkTintSource.CODEC);

		// Register particles
		ParticleProviderRegistry.getInstance().register(GalaxiesParticleTypes.SMALL_FLASH_PARTICLE, SmallFlashParticle.Factory::new);

		ParticleProviderRegistry.getInstance().register(GalaxiesParticleTypes.SHORT_FLAME_PARTICLE, ShortFlameParticle.Factory::new);
		ParticleProviderRegistry.getInstance().register(GalaxiesParticleTypes.SMALL_SHORT_FLAME_PARTICLE, ShortFlameParticle.SmallFactory::new);

		MenuScreens.register(
				(WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>)BuiltInClientRegistries.MENU_SCREEN,
				GalaxiesScreenHandlerTypes.CORRUGATED,
				CrateGenericSmallScreen::new
		);

		RecoilClient.register();
		GameTimeClient.register();

		GalaxiesRenderLayers.init();

		ModelLoadingPlugin.register(PswgBlockModelPlugin.INSTANCE);

		G3dArmorRenderer.register(
				Galaxies.id("armor/stormtrooper"),
				GalaxiesItems.STORM_TROOPER,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/stormtrooper"),
				GalaxiesItems.SHOCK_TROOPER,
				G3dTextureBindings.of("base", Galaxies.id("textures/armor/shocktrooper.png")),
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/artillerytrooper"),
				GalaxiesItems.ARTILLERY_TROOPER,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/deathtrooper"),
				GalaxiesItems.DEATH_TROOPER,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/purgetrooper"),
				GalaxiesItems.PURGE_TROOPER,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/incineratortrooper"),
				GalaxiesItems.INCINERATOR_TROOPER,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/sandtrooper"),
				GalaxiesItems.SANDTROOPER,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/shoretrooper"),
				GalaxiesItems.SHORE_TROOPER,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/scouttrooper"),
				GalaxiesItems.SCOUT_TROOPER,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/jumptrooper"),
				GalaxiesItems.JUMP_TROOPER,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/elite_squad_trooper"),
				GalaxiesItems.ELITE_SQUAD_TROOPER,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/hovertank_pilot"),
				GalaxiesItems.HOVERTANK_PILOT,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/imperial_pilot"),
				GalaxiesItems.IMPERIAL_PILOT_HELMET,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/imperial_pilot"),
				GalaxiesItems.IMPERIAL_PILOT_KIT,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/technical_helmet"),
				GalaxiesItems.IMPERIAL_PILOT_TECHNICAL_HELMET,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/beach_insurgence_hat"),
				GalaxiesItems.BEACH_INSURGENCE_HAT,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/desert_insurgence_hat"),
				GalaxiesItems.DESERT_INSURGENCE_HAT,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/imperial_officer_cap"),
				GalaxiesItems.BLACK_IMPERIAL_OFFICER,
				G3dTextureBindings.of("base", Galaxies.id("textures/armor/imperial_officer_hat_black.png")),
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/imperial_officer_cap"),
				GalaxiesItems.GRAY_IMPERIAL_OFFICER,
				G3dTextureBindings.of("base", Galaxies.id("textures/armor/imperial_officer_hat_gray.png"))
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/imperial_officer_cap"),
				GalaxiesItems.LIGHT_GRAY_IMPERIAL_OFFICER,
				G3dTextureBindings.of("base", Galaxies.id("textures/armor/imperial_officer_hat_light_gray.png"))
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/imperial_officer_cap"),
				GalaxiesItems.KHAKI_IMPERIAL_OFFICER,
				G3dTextureBindings.of("base", Galaxies.id("textures/armor/imperial_officer_hat_khaki.png"))
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/goggles_cap"),
				GalaxiesItems.GRAY_GOGGLES_CAP,
				G3dTextureBindings.of("base", Galaxies.id("textures/armor/gray_goggles_cap.png")),
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/goggles_cap"),
				GalaxiesItems.BROWN_GOGGLES_CAP,
				G3dTextureBindings.of("base", Galaxies.id("textures/armor/brown_goggles_cap.png")),
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/goggles_cap"),
				GalaxiesItems.TAN_GOGGLES_CAP,
				G3dTextureBindings.of("base", Galaxies.id("textures/armor/tan_goggles_cap.png")),
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/rebel_helmet"),
				GalaxiesItems.REBEL_TROPICAL,
				G3dTextureBindings.of("base", Galaxies.id("textures/armor/rebel_tropical_helmet.png")),
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/rebel_helmet"),
				GalaxiesItems.REBEL_FOREST,
				G3dTextureBindings.of("base", Galaxies.id("textures/armor/rebel_forest_helmet.png")),
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/tie_cadet"),
				GalaxiesItems.IMPERIAL_PILOT_CADET_HELMET,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/tie_cold_mask"),
				GalaxiesItems.IMPERIAL_PILOT_COLD_HELMET,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/rebel_pilot"),
				GalaxiesItems.REBEL_PILOT_HELMET,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/rebel_pilot"),
				GalaxiesItems.REBEL_PILOT_KIT,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);

		G3dArmorRenderer.register(
				Galaxies.id("armor/awing_pilot"),
				GalaxiesItems.AWING_PILOT_HELMET,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/awing_pilot"),
				GalaxiesItems.AWING_PILOT_KIT,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);

		G3dArmorRenderer.register(
				Galaxies.id("armor/bwing_pilot"),
				GalaxiesItems.BWING_PILOT_HELMET,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/bwing_pilot"),
				GalaxiesItems.BWING_PILOT_KIT,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/uwing_pilot"),
				GalaxiesItems.UWING_PILOT_HELMET,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/uwing_pilot"),
				GalaxiesItems.UWING_PILOT_KIT,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/ywing_pilot"),
				GalaxiesItems.YWING_PILOT_HELMET,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/ywing_pilot"),
				GalaxiesItems.YWING_PILOT_KIT,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/xwing_pilot"),
				GalaxiesItems.XWING_PILOT_HELMET,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/xwing_pilot"),
				GalaxiesItems.XWING_PILOT_KIT,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/rebel_fleet_trooper"),
				GalaxiesItems.REBEL_FLEET_TROOPER,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/rebel_fleet_trooper"),
				GalaxiesItems.REBEL_FLEET_TROOPER_JACKET,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);
		G3dArmorRenderer.register(
				Galaxies.id("armor/rebel_honor_guard"),
				GalaxiesItems.REBEL_HONOR_GUARD,
				G3dArmorRenderer.Flag.HIDE_SKIN_OVERLAY
		);


		Galaxies.LOGGER.info("Loading PSWG modules and addons via pswg-client-addon");
		FabricLoader.getInstance().invokeEntrypoints("pswg-client-addon", GalaxiesClientAddon.class, GalaxiesClientAddon::onGalaxiesClientReady);
		FabricLoader.getInstance().invokeEntrypoints("pswg-client-addon", GalaxiesClientAddon.class, GalaxiesClientAddon::onGalaxiesFinalizing);

		Galaxies.LOGGER.info("Galaxies client initialized");
	}
}
