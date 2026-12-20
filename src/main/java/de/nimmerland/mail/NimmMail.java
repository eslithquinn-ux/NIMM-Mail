package de.nimmerland.mail;

import de.nimmerland.mail.menu.ComposeMenu;
import de.nimmerland.mail.net.Payloads;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(NimmMail.MODID)
public final class NimmMail {
    public static final String MODID = "nimm_mail";

    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MODID);
    public static final DeferredHolder<MenuType<?>, MenuType<ComposeMenu>> COMPOSE_MENU =
            MENUS.register("compose", () -> IMenuTypeExtension.create(ComposeMenu::new));

    public NimmMail(IEventBus modBus, ModContainer container) {
        MENUS.register(modBus);
        container.registerConfig(ModConfig.Type.SERVER, MailConfig.SPEC);
        modBus.addListener(NimmMail::registerPayloads);

        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> MailCommands.register(e.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> MailService.seedKnownPlayers(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 100 == 0) {
                try {
                    MailService.tickScheduled(e.getServer());
                } catch (Exception ex) {
                    com.mojang.logging.LogUtils.getLogger().error("[NIMM Mail] scheduled mail tick failed", ex);
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) MailService.onLogin(p);
        });
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        // optional(): players with an outdated pack can still join; /mail just tells them to update.
        PayloadRegistrar r = event.registrar("1").optional();

        r.playToServer(Payloads.OpenInbox.TYPE, Payloads.OpenInbox.CODEC,
                (p, ctx) -> withPlayer(ctx, sp -> MailService.syncInbox(sp, true)));
        r.playToServer(Payloads.OpenCompose.TYPE, Payloads.OpenCompose.CODEC,
                (p, ctx) -> withPlayer(ctx, sp -> MailService.openCompose(sp, p.recipient(), p.subject())));
        r.playToServer(Payloads.MailAction.TYPE, Payloads.MailAction.CODEC,
                (p, ctx) -> withPlayer(ctx, sp -> MailService.handleAction(sp, p)));
        r.playToServer(Payloads.SendMail.TYPE, Payloads.SendMail.CODEC,
                (p, ctx) -> withPlayer(ctx, sp -> MailService.handleSend(sp, p)));
        r.playToServer(Payloads.ScheduledAction.TYPE, Payloads.ScheduledAction.CODEC,
                (p, ctx) -> withPlayer(ctx, sp -> MailService.handleScheduledAction(sp, p)));

        // Client handlers live in a client-only class; the lambdas only resolve it when a packet arrives on the client.
        r.playToClient(Payloads.InboxSync.TYPE, Payloads.InboxSync.CODEC,
                (p, ctx) -> de.nimmerland.mail.client.ClientHandlers.onInbox(p));
        r.playToClient(Payloads.ComposeStatus.TYPE, Payloads.ComposeStatus.CODEC,
                (p, ctx) -> de.nimmerland.mail.client.ClientHandlers.onStatus(p));
        r.playToClient(Payloads.MailNotify.TYPE, Payloads.MailNotify.CODEC,
                (p, ctx) -> de.nimmerland.mail.client.ClientHandlers.onNotify(p));
        r.playToClient(Payloads.ScheduledList.TYPE, Payloads.ScheduledList.CODEC,
                (p, ctx) -> de.nimmerland.mail.client.ClientHandlers.onScheduled(p));
    }

    private static void withPlayer(IPayloadContext ctx, java.util.function.Consumer<ServerPlayer> action) {
        if (ctx.player() instanceof ServerPlayer sp) {
            try {
                action.accept(sp);
            } catch (Exception e) {
                // Never let a bad packet crash or kick: log and move on.
                com.mojang.logging.LogUtils.getLogger().error("[NIMM Mail] Error handling packet from {}", sp.getGameProfile().getName(), e);
            }
        }
    }
}
