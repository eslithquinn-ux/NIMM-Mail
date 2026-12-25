package de.nimmerland.mail.client;

import de.nimmerland.mail.data.ScheduledMail;
import de.nimmerland.mail.net.Payloads;
import net.minecraft.client.gui.GuiGraphics;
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
    private static final int W = 340, H = 236, HEADER = 24, ROW_H = 36, LIST_Y = HEADER + 6;
    private static final SimpleDateFormat DATE = new SimpleDateFormat("EEE dd MMM yyyy, HH:mm");

    private List<Payloads.ScheduledInfo> entries;
    private int scroll;
    private int left, top;
    private final List<NimmButton> cancelButtons = new ArrayList<>();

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
            NimmButton b = addRenderableWidget(new NimmButton(left + W - 16 - 54, top + LIST_Y + i * ROW_H + 8, 54, 16,
                    Component.translatable("nimm_mail.scheduled.cancel"), NimmButton.Style.DANGER, btn -> {
                int idx = scroll + row;
                if (idx < entries.size()) {
                    PacketDistributor.sendToServer(new Payloads.ScheduledAction(Payloads.ScheduledAction.CANCEL, entries.get(idx).id()));
                }
            }));
            cancelButtons.add(b);
        }
        addRenderableWidget(new NimmButton(left + 8, top + H - 24, 78, 16, Component.translatable("nimm_mail.compose.back"),
                NimmButton.Style.GHOST, b -> PacketDistributor.sendToServer(new Payloads.OpenInbox())));
        addRenderableWidget(new NimmButton(left + W - 86, top + H - 24, 78, 16, Component.translatable("gui.done"),
                NimmButton.Style.GHOST, b -> onClose()));
        updateButtons();
    }

    private void updateButtons() {
        for (int i = 0; i < cancelButtons.size(); i++) cancelButtons.get(i).visible = scroll + i < entries.size();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        Ui.panel(g, left, top, W, H);
        Ui.header(g, font, left, top, W, title, null, entries.size() + " pending");
        g.blitSprite(InboxScreen.CLOCK, left + Ui.MARGIN + 3, top + 6, 9, 9);
        for (int i = 0; i < rows() && scroll + i < entries.size(); i++) {
            int y = top + LIST_Y + i * ROW_H;
            Ui.round(g, left + 8, y, W - 16, ROW_H - 4, Ui.CARD);
            g.fill(left + 9, y + 5, left + 10, y + ROW_H - 9, entries.get(scroll + i).repeat() == ScheduledMail.ONCE ? Ui.BLUE : Ui.LAVENDER);
        }
        Ui.motto(g, font, left + W / 2, top + H + 6);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        updateButtons();
        super.render(g, mx, my, pt);
        int x = left + 16;
        if (entries.isEmpty()) {
            g.blitSprite(InboxScreen.LETTER_OPEN, left + W / 2 - 8, top + H / 2 - 30, 16, 16);
            Ui.centered(g, font, Component.translatable("nimm_mail.scheduled.empty"), left + W / 2, top + H / 2 - 8, W - 40, Ui.TEXT_SOFT);
            return;
        }
        long now = System.currentTimeMillis();
        ItemStack hovered = ItemStack.EMPTY;
        for (int i = 0; i < rows() && scroll + i < entries.size(); i++) {
            Payloads.ScheduledInfo e = entries.get(scroll + i);
            int y = top + LIST_Y + i * ROW_H;
            String rep = switch (e.repeat()) {
                case ScheduledMail.DAILY -> "  · daily";
                case ScheduledMail.WEEKLY -> "  · weekly";
                default -> "";
            };
            int rowRight = left + W - 16 - 54 - 8;
            String until = ComposeScreen.untilText(e.nextAt() - now);
            int untilW = Math.min(font.width(until), 70);
            Ui.textRight(g, font, until, rowRight, y + 4, 70, Ui.BLUE);
            String date = Ui.ellipsize(font, DATE.format(new Date(e.nextAt())), rowRight - untilW - 6 - x);
            g.drawString(font, date, x, y + 4, Ui.TEXT, false);
            int dw = font.width(date);
            Ui.text(g, font, rep, x + dw, y + 4, rowRight - untilW - 6 - x - dw, Ui.LAVENDER);
            Ui.text(g, font, e.subject(), x, y + 14, 146, Ui.TEXT_SOFT);
            Ui.text(g, font, "To " + e.targets() + " · by " + e.creator(), x, y + 23, 146, Ui.TEXT_DIM);
            for (int k = 0; k < e.items().size(); k++) {
                int ix = rowRight - e.items().size() * 11 - 1 + k * 11, iy = y + 16;
                g.pose().pushPose();
                g.pose().translate(ix, iy, 0);
                g.pose().scale(0.75f, 0.75f, 1f);
                g.renderItem(e.items().get(k), 0, 0);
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
