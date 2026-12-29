package me.peakdominance.navwand;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class NavWandCommand {
    static public int executeToggle(CommandContext<FabricClientCommandSource> context) {
        NavigationWand.navigationEnabled = !NavigationWand.navigationEnabled;
        context.getSource().sendFeedback(
                Component.literal(String.format("> Navigation %s.", NavigationWand.navigationEnabled ? "enabled" : "disabled"))
                        .withStyle(NavigationWand.navigationEnabled ? ChatFormatting.GREEN : ChatFormatting.RED)
        );
        return Command.SINGLE_SUCCESS;
    }

    static public int executeItem(CommandContext<FabricClientCommandSource> context) {
        ItemStack heldItem = context.getSource().getPlayer().getItemInHand(InteractionHand.MAIN_HAND);
        if (heldItem.is(Items.AIR)) {
            context.getSource().sendFeedback(Component.literal("> You're not holding any item.").withStyle(ChatFormatting.RED));
            return Command.SINGLE_SUCCESS;
        }

        NavigationWand.wandItem = heldItem.is(NavigationWand.wandItem) ? null : heldItem.getItem();
        context.getSource().sendFeedback(Component.literal(String.format("> Wand item set to %s.", NavigationWand.wandItem == null ? "None" : heldItem.getItemName().getString())).withStyle(ChatFormatting.GREEN));
        return Command.SINGLE_SUCCESS;
    }

    static public int executeRegex(CommandContext<FabricClientCommandSource> context) {
        String value = StringArgumentType.getString(context, "value");
        if (value.isEmpty()) {
            NavigationWand.teleportedRegex = null;
            context.getSource().sendFeedback(Component.literal("> Regex set to None.").withStyle(ChatFormatting.GREEN));
            return Command.SINGLE_SUCCESS;
        }

        NavigationWand.teleportedRegex = value.equals("default") ? "^Teleported\\s.*\\sto\\s-?\\d+.\\d+,\\s-?\\d+.\\d+,\\s-?\\d+.\\d+$" : value;
        context.getSource().sendFeedback(Component.literal(String.format("> Regex set to %s.", NavigationWand.teleportedRegex)).withStyle(ChatFormatting.GREEN));
        return Command.SINGLE_SUCCESS;
    }

    static public int executePickRange(CommandContext<FabricClientCommandSource> context) {
        int value = IntegerArgumentType.getInteger(context, "value");

        NavigationWand.pickRange = value == 0 ? 50 : value;
        context.getSource().sendFeedback(Component.literal(String.format("> Pick range set to %s.", NavigationWand.pickRange)).withStyle(ChatFormatting.GREEN));
        return Command.SINGLE_SUCCESS;
    }
}