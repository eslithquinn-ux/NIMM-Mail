package de.nimmerland.mail.client;

import de.nimmerland.mail.data.ScheduledMail;
import de.nimmerland.mail.net.Payloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Operators: pending scheduled mails, with a Cancel button each. Times shown in your own time zone. */
public class ScheduledScreen extends Screen {
    private static final int W = 340, H = 224, HEADER = 18, ROW_H = 34, LIST_Y = HEADER + 6;
    private static final SimpleDateFormat DATE = new SimpleDateFormat("EEE dd MMM yyyy, HH:mm");

    private List<Payloads.ScheduledInfo> entries;
    private int scroll;
    private int left, top;
    private final List<Button> cancelButtons = new ArrayList<>();

    public ScheduledScreen(Payloads.ScheduledList list) {
        super(Component.translatable("nimm_mail.scheduled.title"));
        this.entries = new ArrayList<>(list.entries());
    }

    public void update(Payloads.ScheduledList list) {
        this.entries = new ArrayList<>(list.entries());
        scroll = Mth.clamp(scroll, 0, maxScroll());
        rebuildWidgets();
    }

    private int rows() { return (H - 30 - LIST_Y) / ROW_H; }
    private int maxScroll() { return Math.max(0, entries.size() - rows()); }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        cancelButtons.clear();
        for (int i = 0; i < rows(); i++) {
            final int row = i;
            Button b = addRenderableWidget(Button.builder(Component.translatable("nimm_mail.scheduled.cancel"), btn -> {
                int idx = scroll + row;
                if (idx < entries.size()) {
                    PacketDistributor.sendToServer(new Payloads.ScheduledAction(Payloads.ScheduledAction.CANCEL, entries.get(idx).id()));
                }
            }).bounds(left + W - 62, top + LIST_Y + i * ROW_H + 8, 54, 18).build());
            cancelButtons.add(b);
        }
        addRenderableWidget(Button.builder(Component.translatable("nimm_mail.compose.back"),
                b -> PacketDistributor.sendToServer(new Payloads.OpenInbox())).bounds(left + 6, top + H - 24, 78, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(left + W - 84, top + H - 24, 78, 18).build());
        updateButtons();
    }

    private void updateButtons() {
        for (int i = 0; i < cancelButtons.size(); i++) cancelButtons.get(i).visible = scroll + i < entries.size();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        Ui.panel(g, left, top, W, H, HEADER);
        g.drawString(font, Component.literal("⌚ ").append(title), left + 7, top + 5, 0xFFFFFFFF, true);
        String info = entries.size() + " pending";
        g.drawString(font, info, left + W - 7 - font.width(info), top + 5, 0xFFFFE7B0, false);
        for (int i = 1; i < rows() && scroll + i < entries.size(); i += 2) {
            int y = top + LIST_Y + i * ROW_H;
            g.fill(left + 4, y, left + W - 4, y + ROW_H, Ui.HOVER);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        updateButtons();
        super.render(g, mx, my, pt);
        int x = left + 8;
        if (entries.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("nimm_mail.scheduled.empty"), left + W / 2, top + H / 2 - 10, Ui.INK_SOFT);
            return;
        }
        long now = System.currentTimeMillis();
        ItemStack hovered = ItemStack.EMPTY;
        for (int i = 0; i < rows() && scroll + i < entries.size(); i++) {
            Payloads.ScheduledInfo e = entries.get(scroll + i);
            int y = top + LIST_Y + i * ROW_H;
            String rep = switch (e.repeat()) {
                case ScheduledMail.DAILY -> " · daily";
                case ScheduledMail.WEEKLY -> " · weekly";
                default -> "";
            };
            g.drawString(font, DATE.format(new Date(e.nextAt())) + rep, x, y + 3, Ui.HEADER, false);
            g.drawString(font, "(" + ComposeScreen.untilText(e.nextAt() - now) + ")", x + 190, y + 3, Ui.INK_SOFT, false);
            g.drawString(font, font.plainSubstrByWidth(e.subject(), 150), x, y + 13, Ui.INK, false);
            g.drawString(font, font.plainSubstrByWidth("To: " + e.targets() + " · by " + e.creator(), 150), x, y + 23, Ui.INK_SOFT, false);
            for (int k = 0; k < e.items().size(); k++) {
                int ix = x + 156 + k * 12, iy = y + 15;
                g.pose().pushPose();
                g.pose().translate(ix, iy, 0);
                g.pose().scale(0.75f, 0.75f, 1f);
                g.renderItem(e.items().get(k), 0, 0);
                g.renderItemDecorations(font, e.items().get(k), 0, 0);
                g.pose().popPose();
                if (mx >= ix && mx < ix + 12 && my >= iy && my < iy + 12) hovered = e.items().get(k);
            }
        }
        if (!hovered.isEmpty()) g.renderTooltip(font, hovered, mx, my);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll = Mth.clamp(scroll - (int) Math.signum(dy), 0, maxScroll());
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
