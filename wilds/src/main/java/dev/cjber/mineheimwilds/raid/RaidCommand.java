package dev.cjber.mineheimwilds.raid;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import dev.cjber.mineheimwilds.Tier;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/**
 * {@code /mineheim raid start <tier>} raids the place it is run at; {@code stop} ends all raids.
 */
final class RaidCommand {
  private static final SimpleCommandExceptionType CANNOT_START =
      new SimpleCommandExceptionType(
          Component.translatable("commands.mineheim_wilds.raid.start.failed"));
  private static final SimpleCommandExceptionType NONE =
      new SimpleCommandExceptionType(
          Component.translatable("commands.mineheim_wilds.raid.stop.failed"));

  private RaidCommand() {}

  static void register(
      CommandDispatcher<CommandSourceStack> dispatcher,
      CommandBuildContext context,
      Commands.CommandSelection selection) {
    LiteralArgumentBuilder<CommandSourceStack> start = Commands.literal("start");
    for (Tier tier : Tier.values()) {
      start.then(
          Commands.literal(tier.getSerializedName())
              .executes(command -> start(command.getSource(), tier)));
    }
    dispatcher.register(
        Commands.literal("mineheim")
            .then(
                Commands.literal("raid")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .then(start)
                    .then(
                        Commands.literal("stop").executes(command -> stop(command.getSource())))));
  }

  private static int start(CommandSourceStack source, Tier tier) throws CommandSyntaxException {
    ServerLevel level = source.getServer().overworld();
    if (source.getLevel() != level
        || !Raids.get(source.getServer())
            .start(level, tier, BlockPos.containing(source.getPosition()))) {
      throw CANNOT_START.create();
    }
    source.sendSuccess(
        () -> Component.translatable("commands.mineheim_wilds.raid.start.success"), true);
    return 1;
  }

  private static int stop(CommandSourceStack source) throws CommandSyntaxException {
    int stopped = Raids.get(source.getServer()).stop(source.getServer().overworld());
    if (stopped == 0) {
      throw NONE.create();
    }
    source.sendSuccess(
        () -> Component.translatable("commands.mineheim_wilds.raid.stop.success"), true);
    return stopped;
  }
}
