package de.nimmerland.mail;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import de.nimmerland.mail.data.MailStorage;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

public final class MailCommands {
    private MailCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("nimmail")
                .executes(ctx -> {
                    MailService.syncInbox(ctx.getSource().getPlayerOrException(), true);
                    return 1;
                })
                .then(Commands.literal("send")
                        .executes(ctx -> {
                            MailService.openCompose(ctx.getSource().getPlayerOrException(), "", "");
                            return 1;
                        })
                        .then(Commands.argument("player", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                        MailStorage.get(ctx.getSource().getServer()).knownPlayers().values(), b))
                                .executes(ctx -> {
                                    MailService.openCompose(ctx.getSource().getPlayerOrException(),
                                            StringArgumentType.getString(ctx, "player"), "");
                                    return 1;
                                })))
                .then(Commands.literal("scheduled")
                        .executes(ctx -> {
                            MailService.sendScheduledList(ctx.getSource().getPlayerOrException());
                            return 1;
                        }))
                .then(admin()));

        // Console-friendly mass mail (text only, or with the item you hold). For items from several
        // slots use the UI: /nimmail send -> "All players".
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> admin() {
        return Commands.literal("admin")
                .requires(s -> s.hasPermission(MailConfig.OP_LEVEL.get()))
                .then(Commands.literal("sendall")
                        .then(Commands.argument("subject", StringArgumentType.string())
                                .then(Commands.argument("message", StringArgumentType.greedyString())
                                        .executes(ctx -> sendAll(ctx, false)))))
                .then(Commands.literal("sendallhand")
                        .then(Commands.argument("subject", StringArgumentType.string())
                                .then(Commands.argument("message", StringArgumentType.greedyString())
                                        .executes(ctx -> sendAll(ctx, true)))))
                .then(Commands.literal("scheduled")
                        .executes(ctx -> {
                            MailService.sendScheduledList(ctx.getSource().getPlayerOrException());
                            return 1;
                        }))
                .then(Commands.literal("players")
                        .executes(ctx -> {
                            var names = MailService.sortedNames(ctx.getSource().getServer());
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "NIMM Mail knows " + names.size() + " players: " + String.join(", ", names)), false);
                            return names.size();
                        }));
    }

    private static int sendAll(CommandContext<CommandSourceStack> ctx, boolean withHand) {
        CommandSourceStack src = ctx.getSource();
        List<ItemStack> items = List.of();
        String from = src.getTextName();
        if (withHand) {
            ServerPlayer p = src.getPlayer();
            if (p == null || p.getMainHandItem().isEmpty()) {
                src.sendFailure(Component.literal("Hold the item you want to send to everyone."));
                return 0;
            }
            items = List.of(p.getMainHandItem().copy()); // copied for everyone; your own stack is untouched
        }
        if (src.getPlayer() == null) from = "Nimmerland";
        List<UUID> all = List.copyOf(MailStorage.get(src.getServer()).knownPlayers().keySet());
        int n = MailService.systemMail(src.getServer(), all, from,
                StringArgumentType.getString(ctx, "subject"), StringArgumentType.getString(ctx, "message"), items);
        src.sendSuccess(() -> Component.literal("✉ Mail sent to " + n + (n == 1 ? " player." : " players.")), true);
        return n;
    }
}
