package me.peakdominance.navwand;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ModInitializer;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class NavigationWand implements ModInitializer {
	public static final String MOD_ID = "navigation-wand";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	public static int pickRange = 50;
	public static String teleportedRegex = "^Teleported\\s.*\\sto\\s-?\\d+.\\d+,\\s-?\\d+.\\d+,\\s-?\\d+.\\d+$";
	public static Item wandItem = Items.COMPASS;
	public static boolean navigationEnabled = true;

	@Override
	public void onInitialize() {
		ClientTickEvents.START_CLIENT_TICK.register((minecraft) -> {
			if (minecraft.player == null || minecraft.level == null || minecraft.getCameraEntity() == null || !navigationEnabled || !minecraft.player.getItemInHand(InteractionHand.MAIN_HAND).is(wandItem)) return;
			if (minecraft.mouseHandler.isLeftPressed()) {
				HitResult hitResult = pickCrosshairTarget(minecraft.getCameraEntity(), minecraft.getDeltaTracker().getGameTimeDeltaTicks());
				BlockState block = minecraft.level.getBlockState(((BlockHitResult) hitResult).getBlockPos());
				if (hitResult.getType() != HitResult.Type.BLOCK || block.isAir()) return;
				BlockPos destination = ((BlockHitResult) hitResult).getBlockPos().above(1);
				while (!minecraft.level.getBlockState(destination).isAir()) { // increases destination.y by 1 when player can't stand on the block
					destination = destination.above(1);
				}
				minecraft.player.connection.sendCommand(String.format("tp %s %s %s", destination.getX(), destination.getY(), destination.getZ()));
				// minecraft.player.moveOrInterpolateTo(destination, minecraft.player.getYRot(), minecraft.player.getXRot());
				// can't use moveOrInterpolateTo in multiplayer
			} else if (minecraft.mouseHandler.isRightPressed()) {
				HitResult hitResult = pickCrosshairTarget(minecraft.getCameraEntity(), minecraft.getDeltaTracker().getGameTimeDeltaTicks());
				BlockState block = minecraft.level.getBlockState(((BlockHitResult) hitResult).getBlockPos());
				if (hitResult.getType() != HitResult.Type.BLOCK || block.isAir()) return;
				BlockPos destination = ((BlockHitResult) hitResult).getBlockPos();
				if (!((BlockHitResult) hitResult).getDirection().getName().equals("up") &&
						!((BlockHitResult) hitResult).getDirection().getName().equals("down")) {
					loop: while (!minecraft.level.getBlockState(destination).isAir()) {
						switch (minecraft.player.getDirection().getName()) {
							case "north": destination = destination.north(1); break;
							case "south": destination = destination.south(1); break;
							case "west": destination = destination.west(1); break;
							case "east": destination = destination.east(1); break;
							default: break loop;
						}
					}
				}

				if (((BlockHitResult) hitResult).getDirection().getName().equals("down")) {
					while (!minecraft.level.getBlockState(destination).isAir()) {
						destination = destination.above(2);
					}
				} else if (((BlockHitResult) hitResult).getDirection().getName().equals("up")) {
					while (!minecraft.level.getBlockState(destination).isAir()) {
						destination = destination.below(2);
						if (destination.getY() <= -64) { // prevent teleporting under bedrock
							minecraft.player.sendSystemMessage(Component.literal("> Couldn't find free space to pass through this wall.").withStyle(ChatFormatting.RED));
							return;
						}
					}
				}

				minecraft.player.connection.sendCommand(String.format("tp %s %s %s", destination.getX(), destination.getY(), destination.getZ()));
			}
		});

		// Disables chat information about being teleported when holding the navigation wand
		ClientReceiveMessageEvents.ALLOW_GAME.register((component, overlay) -> {
			if (overlay || Minecraft.getInstance().player == null) return true;
            return !navigationEnabled || !Minecraft.getInstance().player.getItemInHand(InteractionHand.MAIN_HAND).is(wandItem) || !component.getString().matches(teleportedRegex);
        });

		// Cancel block breaking/placing when holding the navigation wand
		AttackBlockCallback.EVENT.register((player, level, hand, block, direction) -> {
			if (player.isSpectator() || !level.isClientSide() || hand.name().equals(InteractionHand.OFF_HAND.name())) return InteractionResult.PASS;
			if (navigationEnabled && player.getItemInHand(hand).is(wandItem)) return InteractionResult.FAIL;
			return InteractionResult.PASS;
		});

		UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
			if (player.isSpectator() || !level.isClientSide() || hand.name().equals(InteractionHand.OFF_HAND.name())) return InteractionResult.PASS;
			if (navigationEnabled && player.getItemInHand(hand).is(wandItem)) return InteractionResult.FAIL;
			return InteractionResult.PASS;
		});

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, commandBuildContext) -> {
			LiteralArgumentBuilder<FabricClientCommandSource> flySpeedCommand = ClientCommands.literal("navwand")
					.then(ClientCommands.literal("toggle")
							.executes(NavWandCommand::executeToggle))
					.then(ClientCommands.literal("item")
							.executes(NavWandCommand::executeItem))
					.then(ClientCommands.literal("regex")
							.then(ClientCommands.argument("value", StringArgumentType.string())
									.executes(NavWandCommand::executeRegex)))
					.then(ClientCommands.literal("pickRange")
							.then(ClientCommands.argument("value", IntegerArgumentType.integer(0))
									.executes(NavWandCommand::executePickRange)));

			dispatcher.register(flySpeedCommand);
		});


		LOGGER.info("NavigationWand loaded!");
	}

	private static HitResult pickCrosshairTarget(final Entity cameraEntity, final float partialTicks) {
        Vec3 from = cameraEntity.getEyePosition(partialTicks);
		HitResult blockHitResult = cameraEntity.pick(pickRange, partialTicks, false);
		return filterHitResult(blockHitResult, from);
	}

	private static HitResult filterHitResult(final HitResult hitResult, final Vec3 from) {
		Vec3 hitLocation = hitResult.getLocation();
		if (!hitLocation.closerThan(from, pickRange)) {
			Vec3 location = hitResult.getLocation();
			Direction direction = Direction.getApproximateNearest(location.x - from.x, location.y - from.y, location.z - from.z);
			return BlockHitResult.miss(location, direction, BlockPos.containing(location));
		} else {
			return hitResult;
		}
	}
}
