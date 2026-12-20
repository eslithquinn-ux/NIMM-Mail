package de.nimmerland.mail.client;

import de.nimmerland.mail.data.Mail;
import de.nimmerland.mail.net.Payloads;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** The mailbox: letter list on the left, the opened letter on the right. */
public class InboxScreen extends Screen {
    private static final int W = 340, H = 224, HEADER = 18;
    private static final int LIST_X = 6, LIST_Y = HEADER + 6, LIST_W = 128, ROW_H = 24;
    private static final int DETAIL_X = LIST_X + LIST_W + 8;
    private static final SimpleDateFormat DATE = new SimpleDateFormat("dd MMM yyyy, HH:mm");

    private List<Mail> mails;
    private int total;
    private boolean operator;
    private long selectedId = -1;
    private int listScroll;
    private int bodyScroll;

    private int left, top;
    private Button claimBtn, replyBtn, deleteBtn, claimAllBtn, deleteReadBtn;

    public InboxScreen(Payloads.InboxSync data) {
        super(Component.translatable("nimm_mail.inbox.title"));
        apply(data);
        if (!mails.isEmpty()) select(mails.get(0));
    }

    public void update(Payloads.InboxSync data) {
        boolean wasOp = operator;
        apply(data);
        if (wasOp != operator) rebuildWidgets();
        if (selected() == null) selectedId = mails.isEmpty() ? -1 : mails.get(0).id;
        listScroll = Mth.clamp(listScroll, 0, maxListScroll());
        refreshButtons();
    }

    private void apply(Payloads.InboxSync data) {
        this.mails = new ArrayList<>(data.mails());
        this.total = data.total();
        this.operator = data.operator();
    }

    private Mail selected() {
        for (Mail m : mails) if (m.id == selectedId) return m;
        return null;
    }

    private void select(Mail m) {
        selectedId = m.id;
        bodyScroll = 0;
        if (!m.read) {
            m.read = true;
            PacketDistributor.sendToServer(new Payloads.MailAction(Payloads.MailAction.READ, m.id));
        }
        refreshButtons();
    }

    private int listRows() {
        return (H - 30 - LIST_Y) / ROW_H;
    }

    private int maxListScroll() {
        return Math.max(0, mails.size() - listRows());
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        int by = top + H - 24;
        int n = operator ? 5 : 4;
        int bw = (W - 12 - (n - 1) * 4) / n;
        int bx = left + 6;
        addRenderableWidget(Button.builder(Component.translatable("nimm_mail.inbox.new"),
                b -> PacketDistributor.sendToServer(new Payloads.OpenCompose("", ""))).bounds(bx, by, bw, 18).build());
        bx += bw + 4;
        claimAllBtn = addRenderableWidget(Button.builder(Component.translatable("nimm_mail.inbox.claim_all"),
                b -> action(Payloads.MailAction.CLAIM_ALL, 0)).bounds(bx, by, bw, 18).build());
        bx += bw + 4;
        deleteReadBtn = addRenderableWidget(Button.builder(Component.translatable("nimm_mail.inbox.delete_read"),
                b -> action(Payloads.MailAction.DELETE_READ, 0)).bounds(bx, by, bw, 18).build());
        bx += bw + 4;
        if (operator) {
            addRenderableWidget(Button.builder(Component.translatable("nimm_mail.inbox.scheduled"),
                    b -> PacketDistributor.sendToServer(new Payloads.ScheduledAction(Payloads.ScheduledAction.LIST, 0)))
                    .bounds(bx, by, bw, 18).build());
            bx += bw + 4;
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(bx, by, bw, 18).build());

        int dy = top + H - 48;
        claimBtn = addRenderableWidget(Button.builder(Component.translatable("nimm_mail.inbox.claim"),
                b -> { Mail m = selected(); if (m != null) action(Payloads.MailAction.CLAIM, m.id); })
                .bounds(left + DETAIL_X, dy, 60, 18).build());
        replyBtn = addRenderableWidget(Button.builder(Component.translatable("nimm_mail.inbox.reply"),
                b -> { Mail m = selected(); if (m != null) reply(m); })
                .bounds(left + DETAIL_X + 64, dy, 60, 18).build());
        deleteBtn = addRenderableWidget(Button.builder(Component.translatable("nimm_mail.inbox.delete"),
                b -> { Mail m = selected(); if (m != null) action(Payloads.MailAction.DELETE, m.id); })
                .bounds(left + DETAIL_X + 128, dy, 60, 18).build());
        refreshButtons();
    }

    private void refreshButtons() {
        if (claimBtn == null) return;
        Mail m = selected();
        boolean has = m != null;
        claimBtn.visible = replyBtn.visible = deleteBtn.visible = has;
        if (has) {
            claimBtn.active = m.hasUnclaimedItems();
            replyBtn.active = m.sender != null;
            deleteBtn.active = !m.hasUnclaimedItems();
            deleteBtn.setTooltip(m.hasUnclaimedItems()
                    ? net.minecraft.client.gui.components.Tooltip.create(Component.translatable("nimm_mail.inbox.claim_first"))
                    : null);
        }
        claimAllBtn.active = mails.stream().anyMatch(Mail::hasUnclaimedItems);
        deleteReadBtn.active = mails.stream().anyMatch(x -> x.read && !x.hasUnclaimedItems());
    }

    private void action(int a, long id) {
        PacketDistributor.sendToServer(new Payloads.MailAction(a, id));
    }

    private void reply(Mail m) {
        String subj = m.subject.startsWith("Re: ") ? m.subject : "Re: " + m.subject;
        if (subj.length() > Mail.MAX_SUBJECT) subj = subj.substring(0, Mail.MAX_SUBJECT);
        PacketDistributor.sendToServer(new Payloads.OpenCompose(m.senderName, subj));
    }

    // ---------------- rendering ----------------

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt); // background + widgets
        renderList(g, mx, my);
        renderDetail(g, mx, my);
        renderItemTooltip(g, mx, my);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        Ui.panel(g, left, top, W, H, HEADER);
        g.drawString(font, Component.literal("✉ ").append(title), left + 7, top + 5, 0xFFFFFFFF, true);
        long unread = mails.stream().filter(m -> !m.read).count();
        String info = unread > 0 ? unread + " unread · " + total + " total" : total + " letters";
        g.drawString(font, info, left + W - 7 - font.width(info), top + 5, 0xFFFFE7B0, false);
        Ui.inset(g, left + LIST_X - 1, top + LIST_Y - 1, LIST_W + 2, listRows() * ROW_H + 2);
        // divider between list and letter
        g.fill(left + DETAIL_X - 4, top + HEADER + 4, left + DETAIL_X - 3, top + H - 28, 0xFFB89F78);
    }

    private void renderList(GuiGraphics g, int mx, int my) {
        int x = left + LIST_X, y0 = top + LIST_Y;
        if (mails.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("nimm_mail.inbox.empty"), x + LIST_W / 2, y0 + 30, Ui.INK_SOFT);
            return;
        }
        int rows = listRows();
        for (int i = 0; i < rows; i++) {
            int idx = listScroll + i;
            if (idx >= mails.size()) break;
            Mail m = mails.get(idx);
            int y = y0 + i * ROW_H;
            boolean hover = mx >= x && mx < x + LIST_W && my >= y && my < y + ROW_H;
            if (m.id == selectedId) g.fill(x, y, x + LIST_W, y + ROW_H, Ui.SELECT);
            else if (hover) g.fill(x, y, x + LIST_W, y + ROW_H, Ui.HOVER);
            ItemStack icon = m.hasUnclaimedItems() ? new ItemStack(Items.CHEST)
                    : m.broadcast ? new ItemStack(Items.NETHER_STAR)
                    : new ItemStack(m.read ? Items.PAPER : Items.WRITABLE_BOOK);
            g.renderFakeItem(icon, x + 3, y + 4);
            int nameColor = m.broadcast ? Ui.GOLD : Ui.INK;
            g.drawString(font, trim(m.senderName, LIST_W - 34), x + 22, y + 3, nameColor, false);
            g.drawString(font, trim(m.subject, LIST_W - 26), x + 22, y + 13, Ui.INK_SOFT, false);
            if (!m.read) g.fill(x + LIST_W - 7, y + 5, x + LIST_W - 3, y + 9, Ui.ACCENT);
            g.fill(x, y + ROW_H - 1, x + LIST_W, y + ROW_H, 0x22000000);
        }
        if (maxListScroll() > 0) {
            int trackH = rows * ROW_H;
            int barH = Math.max(12, trackH * rows / mails.size());
            int barY = y0 + (trackH - barH) * listScroll / maxListScroll();
            g.fill(x + LIST_W - 2, barY, x + LIST_W, barY + barH, Ui.HEADER);
        }
        if (total > mails.size()) {
            g.drawString(font, "+" + (total - mails.size()) + " older", x, top + H - 36, Ui.INK_SOFT, false);
        }
    }

    private void renderDetail(GuiGraphics g, int mx, int my) {
        Mail m = selected();
        int x = left + DETAIL_X, w = W - DETAIL_X - 8;
        if (m == null) {
            g.drawCenteredString(font, Component.translatable("nimm_mail.inbox.pick"), x + w / 2, top + H / 2 - 10, Ui.INK_SOFT);
            return;
        }
        int y = top + HEADER + 6;
        Component from = Component.literal("From: ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(m.senderName).withStyle(m.broadcast ? ChatFormatting.GOLD : ChatFormatting.DARK_GRAY));
        g.drawString(font, from, x, y, Ui.INK, false);
        if (m.broadcast) {
            String badge = m.sender == null ? "SERVER" : "STAFF";
            int bw = font.width(badge) + 6;
            g.fill(x + w - bw, y - 1, x + w, y + 9, Ui.GOLD);
            g.drawString(font, badge, x + w - bw + 3, y, 0xFFFFFFFF, false);
        }
        g.drawString(font, DATE.format(new Date(m.sentAt)), x, y + 10, Ui.INK_SOFT, false);
        g.drawString(font, Component.literal(trim(m.subject, w)).withStyle(ChatFormatting.BOLD), x, y + 24, Ui.INK, false);
        g.fill(x, y + 35, x + w, y + 36, 0xFFB89F78);

        // body (scrollable)
        int bodyTop = y + 40;
        int bodyBottom = top + H - 82;
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (String para : m.body.isEmpty() ? new String[]{"…"} : m.body.split("\n", -1)) {
            lines.addAll(para.isEmpty() ? List.of(FormattedCharSequence.EMPTY) : font.split(Component.literal(para), w - 4));
        }
        int visible = (bodyBottom - bodyTop) / 10;
        bodyScroll = Mth.clamp(bodyScroll, 0, Math.max(0, lines.size() - visible));
        for (int i = 0; i < visible && bodyScroll + i < lines.size(); i++) {
            g.drawString(font, lines.get(bodyScroll + i), x, bodyTop + i * 10, Ui.INK, false);
        }
        if (lines.size() > visible) {
            g.drawString(font, bodyScroll + visible < lines.size() ? "▼" : "▲", x + w - 6, bodyBottom - 9, Ui.INK_SOFT, false);
        }

        // attachments
        int iy = top + H - 70;
        if (!m.items.isEmpty()) {
            g.drawString(font, Component.translatable("nimm_mail.inbox.items"), x, iy - 10, Ui.INK_SOFT, false);
            for (int i = 0; i < m.items.size(); i++) {
                int sx = x + i * 18;
                Ui.slot(g, sx, iy);
                g.renderItem(m.items.get(i), sx + 1, iy + 1);
                g.renderItemDecorations(font, m.items.get(i), sx + 1, iy + 1);
            }
        }
    }

    private void renderItemTooltip(GuiGraphics g, int mx, int my) {
        Mail m = selected();
        if (m == null) return;
        int x = left + DETAIL_X, iy = top + H - 70;
        for (int i = 0; i < m.items.size(); i++) {
            int sx = x + i * 18;
            if (mx >= sx && mx < sx + 18 && my >= iy && my < iy + 18) {
                g.renderTooltip(font, m.items.get(i), mx, my);
            }
        }
    }

    private String trim(String s, int px) {
        if (font.width(s) <= px) return s;
        return font.plainSubstrByWidth(s, px - font.width("…")) + "…";
    }

    // ---------------- input ----------------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        int x = left + LIST_X, y0 = top + LIST_Y;
        if (mx >= x && mx < x + LIST_W && my >= y0 && my < y0 + listRows() * ROW_H) {
            int idx = listScroll + (int) ((my - y0) / ROW_H);
            if (idx >= 0 && idx < mails.size()) {
                select(mails.get(idx));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (mx < left + DETAIL_X - 4) {
            listScroll = Mth.clamp(listScroll - (int) Math.signum(dy), 0, maxListScroll());
        } else {
            bodyScroll = Math.max(0, bodyScroll - (int) Math.signum(dy));
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (minecraft != null && ClientSetup.OPEN_MAIL.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
