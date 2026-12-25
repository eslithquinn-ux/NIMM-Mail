package de.nimmerland.mail.client;

import de.nimmerland.mail.data.Mail;
import de.nimmerland.mail.net.Payloads;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** The mailbox: letter list on the left, the opened letter on the right. */
public class InboxScreen extends Screen {
    private static final int W = 340, H = 236, HEADER = 24;
    private static final int LIST_X = 11, LIST_Y = HEADER + 6, LIST_W = 125, ROW_H = 26;
    private static final int DETAIL_X = LIST_X + LIST_W + 10;
    private static final SimpleDateFormat DATE = new SimpleDateFormat("dd MMM yyyy, HH:mm");

    static final ResourceLocation LETTER = sprite("letter"), LETTER_OPEN = sprite("letter_open"), PARCEL = sprite("parcel"),
            LETTER_STAFF = sprite("letter_staff"), LETTER_SERVER = sprite("letter_server"), CREST = sprite("crest"),
            SPARKLE = sprite("sparkle"), CLOCK = sprite("clock");

    static ResourceLocation sprite(String n) {
        return ResourceLocation.fromNamespaceAndPath("nimm_mail", n);
    }

    private List<Mail> mails;
    private int total;
    private boolean operator;
    private long selectedId = -1;
    private int listScroll;
    private int bodyScroll;

    private int left, top;
    private NimmButton claimBtn, replyBtn, deleteBtn, claimAllBtn, deleteReadBtn;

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
        return (H - 32 - LIST_Y) / ROW_H;
    }

    private int maxListScroll() {
        return Math.max(0, mails.size() - listRows());
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        int by = top + H - 24;
        int[] bw = Ui.split(W - 2 * Ui.MARGIN, 5, 4);
        int bx = left + Ui.MARGIN;
        addRenderableWidget(new NimmButton(bx, by, bw[0], 16, Component.translatable("nimm_mail.inbox.new"), NimmButton.Style.PRIMARY,
                b -> PacketDistributor.sendToServer(new Payloads.OpenCompose("", ""))));
        bx += bw[0] + 4;
        claimAllBtn = addRenderableWidget(new NimmButton(bx, by, bw[1], 16, Component.translatable("nimm_mail.inbox.claim_all"), NimmButton.Style.MINT,
                b -> action(Payloads.MailAction.CLAIM_ALL, 0)));
        bx += bw[1] + 4;
        deleteReadBtn = addRenderableWidget(new NimmButton(bx, by, bw[2], 16, Component.translatable("nimm_mail.inbox.delete_read"), NimmButton.Style.GHOST,
                b -> action(Payloads.MailAction.DELETE_READ, 0)));
        bx += bw[2] + 4;
        addRenderableWidget(new NimmButton(bx, by, bw[3], 16, Component.translatable("nimm_mail.inbox.scheduled"), NimmButton.Style.GHOST,
                b -> PacketDistributor.sendToServer(new Payloads.ScheduledAction(Payloads.ScheduledAction.LIST, 0))));
        bx += bw[3] + 4;
        addRenderableWidget(new NimmButton(bx, by, bw[4], 16, Component.translatable("gui.done"), NimmButton.Style.GHOST, b -> onClose()));

        int dy = top + H - 48;
        int[] dw = Ui.split(W - DETAIL_X - Ui.MARGIN, 3, 4);
        int dx = left + DETAIL_X;
        claimBtn = addRenderableWidget(new NimmButton(dx, dy, dw[0], 16, Component.translatable("nimm_mail.inbox.claim"),
                NimmButton.Style.MINT, b -> { Mail m = selected(); if (m != null) action(Payloads.MailAction.CLAIM, m.id); }));
        dx += dw[0] + 4;
        replyBtn = addRenderableWidget(new NimmButton(dx, dy, dw[1], 16, Component.translatable("nimm_mail.inbox.reply"),
                NimmButton.Style.BLUE, b -> { Mail m = selected(); if (m != null) reply(m); }));
        dx += dw[1] + 4;
        deleteBtn = addRenderableWidget(new NimmButton(dx, dy, dw[2], 16, Component.translatable("nimm_mail.inbox.delete"),
                NimmButton.Style.DANGER, b -> { Mail m = selected(); if (m != null) action(Payloads.MailAction.DELETE, m.id); }));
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
        Ui.panel(g, left, top, W, H);
        long unread = mails.stream().filter(m -> !m.read).count();
        String info = unread > 0 ? unread + " new · " + total : total + (total == 1 ? " letter" : " letters");
        Ui.header(g, font, left, top, W, title, "· Nimmerland", info);
        g.blitSprite(CREST, left + Ui.MARGIN, top + 3, 16, 16);
        // list well + divider
        // list well: 8px from the left edge, its bottom level with the Claim/Reply/Delete row
        Ui.round(g, left + Ui.MARGIN, top + LIST_Y - 3, LIST_X + LIST_W + 3 - Ui.MARGIN, H - 32 - (LIST_Y - 3), 0x33000000);
        int divX = left + (LIST_X + LIST_W + 3 + DETAIL_X) / 2;
        g.fillGradient(divX, top + LIST_Y - 3, divX + 1, top + H - 32, 0x00B79BFA, 0x66B79BFA);
        Ui.motto(g, font, left + W / 2, top + H + 6);
    }

    private void renderList(GuiGraphics g, int mx, int my) {
        int x = left + LIST_X, y0 = top + LIST_Y;
        if (mails.isEmpty()) {
            g.blitSprite(LETTER_OPEN, x + LIST_W / 2 - 8, y0 + 24, 16, 16);
            Ui.centered(g, font, Component.translatable("nimm_mail.inbox.empty"), x + LIST_W / 2, y0 + 46, LIST_W - 12, Ui.TEXT_SOFT);
            return;
        }
        int rows = listRows();
        for (int i = 0; i < rows; i++) {
            int idx = listScroll + i;
            if (idx >= mails.size()) break;
            Mail m = mails.get(idx);
            int y = y0 + i * ROW_H;
            int h = ROW_H - 2;
            boolean hover = mx >= x && mx < x + LIST_W && my >= y && my < y + h;
            boolean sel = m.id == selectedId;
            Ui.round(g, x, y, LIST_W, h, sel ? Ui.CARD_SELECTED : hover ? Ui.CARD_HOVER : Ui.CARD);
            if (sel) {
                Ui.outline(g, x, y, LIST_W, h, Ui.alpha(Ui.LAVENDER, 0.8f));
                g.fill(x + 1, y + 4, x + 2, y + h - 4, Ui.LAVENDER);
            }
            g.blitSprite(icon(m), x + 4, y + 3, 16, 16);
            int nameColor = m.broadcast ? (m.sender == null ? Ui.BLUE : Ui.LAVENDER) : Ui.TEXT;
            g.drawString(font, trim(m.senderName, LIST_W - 40), x + 24, y + 3, nameColor, false);
            g.drawString(font, trim(m.subject, LIST_W - 30), x + 24, y + 13, m.read ? Ui.TEXT_DIM : Ui.TEXT_SOFT, false);
            if (!m.read) g.blitSprite(SPARKLE, x + LIST_W - 10, y + 3, 7, 7);
        }
        if (maxListScroll() > 0) {
            int trackH = rows * ROW_H - 2;
            int barH = Math.max(12, trackH * rows / mails.size());
            int barY = y0 + (trackH - barH) * listScroll / maxListScroll();
            Ui.round(g, x + LIST_W + 1, barY, 2, barH, Ui.alpha(Ui.LAVENDER, 0.7f));
        }
        if (total > mails.size()) {
            g.drawString(font, "+" + (total - mails.size()) + " older", x, top + H - 36, Ui.TEXT_DIM, false);
        }
    }

    static ResourceLocation icon(Mail m) {
        if (m.hasUnclaimedItems()) return PARCEL;
        if (m.broadcast) return m.sender == null ? LETTER_SERVER : LETTER_STAFF;
        return m.read ? LETTER_OPEN : LETTER;
    }

    private void renderDetail(GuiGraphics g, int mx, int my) {
        Mail m = selected();
        int x = left + DETAIL_X, w = W - DETAIL_X - 8;
        if (m == null) {
            Ui.centered(g, font, Component.translatable("nimm_mail.inbox.pick"), x + w / 2, top + H / 2 - 10, w - 8, Ui.TEXT_DIM);
            return;
        }
        int y = top + HEADER + 6;
        g.blitSprite(icon(m), x, y, 16, 16);
        int nameColor = m.broadcast ? (m.sender == null ? Ui.BLUE : Ui.LAVENDER) : Ui.TEXT;
        int pillW = 0;
        if (m.broadcast) {
            pillW = Ui.pill(g, font, x + w, y + 1, m.sender == null ? "SERVER" : "STAFF", m.sender == null ? Ui.BLUE : Ui.LAVENDER) + 4;
        }
        Ui.text(g, font, m.senderName, x + 20, y, w - 20 - pillW, nameColor);
        Ui.text(g, font, DATE.format(new Date(m.sentAt)), x + 20, y + 9, w - 20, Ui.TEXT_DIM);
        Ui.text(g, font, Component.literal(m.subject).withStyle(ChatFormatting.BOLD), x, y + 24, w, Ui.TEXT);
        Ui.wishLine(g, x, y + 35, w, 0x60);

        int bodyTop = y + 40;
        int bodyBottom = top + H - 84;
        List<String> lines = bodyLines(m, w - 10);
        int visible = (bodyBottom - bodyTop) / 10;
        bodyScroll = Mth.clamp(bodyScroll, 0, Math.max(0, lines.size() - visible));
        // clip to the letter area so nothing can ever spill outside the window
        g.enableScissor(x, bodyTop, x + w, bodyBottom);
        for (int i = 0; i < visible && bodyScroll + i < lines.size(); i++) {
            g.drawString(font, lines.get(bodyScroll + i), x, bodyTop + i * 10, Ui.TEXT_SOFT, false);
        }
        g.disableScissor();
        if (lines.size() > visible) {
            Ui.arrow(g, x + w - 6, bodyBottom - 6, bodyScroll + visible < lines.size(), Ui.LAVENDER);
        }

        int iy = top + H - 70;
        if (!m.items.isEmpty()) {
            g.drawString(font, Component.translatable("nimm_mail.inbox.items"), x, iy - 11, Ui.MINT, false);
            for (int i = 0; i < m.items.size(); i++) {
                int sx = x + i * 19;
                Ui.slot(g, sx, iy);
                g.renderItem(m.items.get(i), sx + 1, iy + 1);
                Ui.itemDecorations(g, font, m.items.get(i), sx + 1, iy + 1);
            }
        }
    }

    private void renderItemTooltip(GuiGraphics g, int mx, int my) {
        Mail m = selected();
        if (m == null) return;
        int x = left + DETAIL_X, iy = top + H - 70;
        for (int i = 0; i < m.items.size(); i++) {
            int sx = x + i * 19;
            if (mx >= sx && mx < sx + 18 && my >= iy && my < iy + 18) {
                g.renderTooltip(font, m.items.get(i), mx, my);
            }
        }
    }

    private String trim(String s, int px) {
        return Ui.ellipsize(font, s, px);
    }

    private Mail wrappedFor;
    private int wrappedWidth;
    private List<String> wrapped = List.of();

    /** Wrapped letter body, cached per letter so it is not re-measured every frame. */
    private List<String> bodyLines(Mail m, int width) {
        if (m != wrappedFor || width != wrappedWidth) {
            wrappedFor = m;
            wrappedWidth = width;
            wrapped = Ui.wrap(font, m.body.isEmpty() ? "…" : m.body, width);
        }
        return wrapped;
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
