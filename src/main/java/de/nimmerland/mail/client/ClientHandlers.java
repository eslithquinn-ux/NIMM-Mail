package de.nimmerland.mail.client;

import de.nimmerland.mail.net.Payloads;
import net.minecraft.client.Minecraft;

/** Runs on the client main thread (NeoForge default for payload handlers). */
public final class ClientHandlers {
    private ClientHandlers() {}

    public static void onInbox(Payloads.InboxSync data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof InboxScreen inbox) {
            inbox.update(data);
        } else if (data.open()) {
            mc.setScreen(new InboxScreen(data));
        }
    }

    public static void onStatus(Payloads.ComposeStatus status) {
        if (Minecraft.getInstance().screen instanceof ComposeScreen compose) {
            compose.setStatus(status.message(), status.ok());
        }
    }

    public static void onScheduled(Payloads.ScheduledList list) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ScheduledScreen sc) sc.update(list);
        else mc.setScreen(new ScheduledScreen(list));
    }

    public static void onNotify(Payloads.MailNotify n) {
        Minecraft mc = Minecraft.getInstance();
        mc.getToasts().addToast(new MailToast(n.from(), n.subject(), n.unread()));
        if (mc.screen instanceof InboxScreen) {
            // keep an open inbox fresh
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                    new Payloads.MailAction(Payloads.MailAction.REFRESH, 0));
        }
    }
}
