package de.nimmerland.mail.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** "You've got mail" pop-up in the top right. */
public class MailToast implements Toast {
    private static final ResourceLocation BG = ResourceLocation.withDefaultNamespace("toast/advancement");
    private static final long SHOW_MS = 6000;
    private final Component title;
    private final Component line;
    private boolean playedSound;

    public MailToast(String from, String subject, int unread) {
        this.title = Component.translatable("nimm_mail.toast.title", from);
        String s = subject.length() > 26 ? subject.substring(0, 25) + "…" : subject;
        this.line = Component.literal(s);
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long time) {
        if (!playedSound) {
            playedSound = true;
            toasts.getMinecraft().getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.2F, 1.0F));
        }
        g.blitSprite(BG, 0, 0, width(), height());
        g.renderFakeItem(new ItemStack(Items.WRITABLE_BOOK), 8, 8);
        g.drawString(toasts.getMinecraft().font, title, 30, 7, 0xFFFFD27F, false);
        g.drawString(toasts.getMinecraft().font, line, 30, 18, 0xFFFFFFFF, false);
        return time >= SHOW_MS * toasts.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
    }
}
