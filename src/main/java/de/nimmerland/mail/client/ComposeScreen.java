package de.nimmerland.mail.client;

import de.nimmerland.mail.data.Mail;
import de.nimmerland.mail.data.ScheduledMail;
import de.nimmerland.mail.menu.ComposeMenu;
import de.nimmerland.mail.net.Payloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.*;

/** Write a letter: recipient(s), subject, message and up to 9 attached items. */
public class ComposeScreen extends AbstractContainerScreen<ComposeMenu> {
    private static final int SUGGEST_MAX = 6;

    private EditBox toBox;
    private EditBox subjectBox;
    private NimmTextArea bodyBox;
    private NimmButton allBtn;
    private NimmButton sendBtn;
    private boolean toAll;
    private String status = "";
    private boolean statusOk;
    private List<String> suggestions = List.of();
    private EditBox sendAtBox;
    private NimmButton repeatBtn;
    private int repeat = ScheduledMail.ONCE;

    public ComposeScreen(ComposeMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 300;
        imageHeight = 272;
        titleLabelX = 7;
        titleLabelY = 7;
        inventoryLabelX = ComposeMenu.INV_X;
        inventoryLabelY = ComposeMenu.INV_Y - 9;
    }

    @Override
    protected void init() {
        super.init();
        String oldTo = toBox != null ? toBox.getValue() : menu.prefillRecipient;
        String oldSubj = subjectBox != null ? subjectBox.getValue() : menu.prefillSubject;
        String oldBody = bodyBox != null ? bodyBox.getValue() : "";
        String oldAt = sendAtBox != null ? sendAtBox.getValue() : "";

        int toW = menu.operator ? 158 : 216; // field frame ends 8px from the right (or 4px before the All button)
        toBox = new EditBox(font, leftPos + 72, topPos + 32, toW, 10, Component.translatable("nimm_mail.compose.to"));
        toBox.setMaxLength(menu.operator ? 2000 : 32);
        toBox.setValue(oldTo);
        toBox.setHint(Component.translatable(menu.operator ? "nimm_mail.compose.to_hint_op" : "nimm_mail.compose.to_hint"));
        toBox.setResponder(s -> updateSuggestions());
        style(toBox);
        addRenderableWidget(toBox);

        if (menu.operator) {
            allBtn = addRenderableWidget(new NimmButton(leftPos + imageWidth - 8 - 54, topPos + 28, 54, 16, Component.empty(), NimmButton.Style.GHOST, b -> {
                toAll = !toAll;
                updateAllState();
            }));
            allBtn.setTooltip(Tooltip.create(Component.translatable("nimm_mail.compose.all_tooltip", menu.knownNames.size())));
            updateAllState();
        }

        subjectBox = new EditBox(font, leftPos + 72, topPos + 52, 216, 10, Component.translatable("nimm_mail.compose.subject"));
        subjectBox.setMaxLength(Mail.MAX_SUBJECT);
        subjectBox.setValue(oldSubj);
        style(subjectBox);
        addRenderableWidget(subjectBox);

        bodyBox = new NimmTextArea(font, leftPos + 8, topPos + 68, imageWidth - 16, 34,
                Component.translatable("nimm_mail.compose.body_hint"), Component.translatable("nimm_mail.compose.body"));
        bodyBox.setCharacterLimit(Mail.MAX_BODY);
        bodyBox.setValue(oldBody);
        addRenderableWidget(bodyBox);

        {
            sendAtBox = new EditBox(font, leftPos + 72, topPos + 120, menu.operator ? 124 : 216, 10, Component.translatable("nimm_mail.compose.send_at"));
            sendAtBox.setMaxLength(32);
            sendAtBox.setValue(oldAt);
            sendAtBox.setHint(Component.translatable("nimm_mail.compose.send_at_hint"));
            sendAtBox.setTooltip(Tooltip.create(Component.translatable("nimm_mail.compose.send_at_tooltip")));
            style(sendAtBox);
            addRenderableWidget(sendAtBox);
            if (menu.operator) repeatBtn = addRenderableWidget(new NimmButton(leftPos + imageWidth - 8 - 88, topPos + 116, 88, 16, Component.empty(), NimmButton.Style.GHOST, b -> {
                repeat = (repeat + 1) % 3;
                updateRepeat();
            }));
            updateRepeat();
        }

        sendBtn = addRenderableWidget(new NimmButton(leftPos + imageWidth - 8 - 54 - 4 - 54, topPos + ComposeMenu.ATTACH_Y - 3, 54, 24,
                Component.translatable("nimm_mail.compose.send"), NimmButton.Style.PRIMARY, b -> send()));
        addRenderableWidget(new NimmButton(leftPos + imageWidth - 8 - 54, topPos + ComposeMenu.ATTACH_Y - 3, 54, 24,
                Component.translatable("nimm_mail.compose.back"), NimmButton.Style.GHOST, b -> backToInbox()));

        setInitialFocus(oldTo.isEmpty() ? toBox : subjectBox.getValue().isEmpty() ? subjectBox : bodyBox);
    }

    private static void style(EditBox box) {
        box.setBordered(false);
        box.setTextColor(Ui.TEXT);
        box.setTextColorUneditable(Ui.TEXT_DIM);
    }

    private void updateRepeat() {
        if (repeatBtn == null) return;
        repeatBtn.setMessage(Component.translatable("nimm_mail.compose.repeat." + repeat));
    }

    /** 0 = send now, -1 = can't parse, otherwise epoch millis (your own time zone). */
    private long sendAt() {
        return sendAtBox == null ? 0 : parseTime(sendAtBox.getValue().trim());
    }

    static long parseTime(String v) {
        if (v.isEmpty() || v.equalsIgnoreCase("now")) return 0;
        java.time.ZoneId zone = java.time.ZoneId.systemDefault();
        java.time.LocalDateTime now = java.time.LocalDateTime.now(zone);
        try {
            if (v.startsWith("+")) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)\\s*([dhm])").matcher(v.substring(1).toLowerCase(Locale.ROOT));
                long ms = 0;
                int found = 0;
                while (m.find()) {
                    long n = Long.parseLong(m.group(1));
                    ms += n * switch (m.group(2)) { case "d" -> 86_400_000L; case "h" -> 3_600_000L; default -> 60_000L; };
                    found++;
                }
                return found == 0 || ms <= 0 ? -1 : System.currentTimeMillis() + ms;
            }
            java.time.LocalDateTime t = null;
            String[] patterns = {"yyyy-MM-dd HH:mm", "d.M.yyyy HH:mm", "d.M.yy HH:mm", "d/M/yyyy HH:mm"};
            for (String p : patterns) {
                try {
                    t = java.time.LocalDateTime.parse(v, java.time.format.DateTimeFormatter.ofPattern(p));
                    break;
                } catch (java.time.format.DateTimeParseException ignored) {}
            }
            if (t == null) {
                // "24.12. 18:00" or "24.12 18:00" (this year, or next year if already past)
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d{1,2})\\.(\\d{1,2})\\.?\\s+(\\d{1,2}):(\\d{2})$").matcher(v);
                if (m.matches()) {
                    t = java.time.LocalDateTime.of(now.getYear(), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)),
                            Integer.parseInt(m.group(3)), Integer.parseInt(m.group(4)));
                    if (t.isBefore(now)) t = t.plusYears(1);
                }
            }
            if (t == null) {
                // "18:00" = today, or tomorrow if that time already passed
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d{1,2}):(\\d{2})$").matcher(v);
                if (m.matches()) {
                    t = now.toLocalDate().atTime(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
                    if (t.isBefore(now)) t = t.plusDays(1);
                }
            }
            return t == null ? -1 : t.atZone(zone).toInstant().toEpochMilli();
        } catch (RuntimeException e) {
            return -1;
        }
    }

    static String untilText(long ms) {
        if (ms <= 0) return "due now";
        long min = ms / 60_000, d = min / 1440, h = (min % 1440) / 60, m = min % 60;
        if (d > 0) return "in " + d + "d " + h + "h";
        if (h > 0) return "in " + h + "h " + m + "m";
        return "in " + Math.max(1, m) + "m";
    }

    private void updateAllState() {
        if (allBtn == null) return;
        allBtn.setMessage(Component.translatable(toAll ? "nimm_mail.compose.all_on" : "nimm_mail.compose.all_off"));
        allBtn.setStyle(toAll ? NimmButton.Style.PRIMARY : NimmButton.Style.GHOST);
        toBox.setEditable(!toAll);
        toBox.active = !toAll;
        if (toAll) suggestions = List.of();
    }

    private List<String> recipients() {
        List<String> out = new ArrayList<>();
        for (String s : toBox.getValue().split("[,;\\s]+")) if (!s.isBlank()) out.add(s.trim());
        return out;
    }

    private void updateSuggestions() {
        String v = toBox.getValue();
        int cut = Math.max(v.lastIndexOf(','), Math.max(v.lastIndexOf(' '), v.lastIndexOf(';')));
        String token = v.substring(cut + 1).trim().toLowerCase(Locale.ROOT);
        if (toAll || token.isEmpty()) {
            suggestions = List.of();
            return;
        }
        Set<String> already = new HashSet<>();
        for (String r : recipients()) already.add(r.toLowerCase(Locale.ROOT));
        List<String> out = new ArrayList<>();
        for (String n : menu.knownNames) {
            String l = n.toLowerCase(Locale.ROOT);
            if (l.startsWith(token) && !(already.contains(l) && l.equals(token))) out.add(n);
            if (out.size() >= SUGGEST_MAX) break;
        }
        if (out.size() < SUGGEST_MAX) {
            for (String n : menu.knownNames) {
                String l = n.toLowerCase(Locale.ROOT);
                if (!l.startsWith(token) && l.contains(token)) out.add(n);
                if (out.size() >= SUGGEST_MAX) break;
            }
        }
        suggestions = out;
    }

    private void acceptSuggestion(String name) {
        String v = toBox.getValue();
        int cut = Math.max(v.lastIndexOf(','), Math.max(v.lastIndexOf(' '), v.lastIndexOf(';')));
        String head = cut >= 0 ? v.substring(0, cut + 1).replaceAll("[\\s,;]+$", "") : "";
        String next = head.isEmpty() ? name : head + ", " + name;
        if (menu.operator) next += ", ";
        toBox.setValue(next);
        toBox.moveCursorToEnd(false);
        suggestions = List.of();
        setFocused(menu.operator ? toBox : subjectBox);
    }

    private void send() {
        List<String> r = recipients();
        if (!toAll && r.isEmpty()) {
            setStatus(Component.translatable("nimm_mail.compose.need_recipient").getString(), false);
            return;
        }
        if (!menu.operator && r.size() > 1) {
            setStatus(Component.translatable("nimm_mail.compose.one_recipient").getString(), false);
            return;
        }
        long at = sendAt();
        if (at < 0) {
            setStatus(Component.translatable("nimm_mail.compose.bad_time").getString(), false);
            return;
        }
        if (at == 0 && repeat != ScheduledMail.ONCE) {
            setStatus(Component.translatable("nimm_mail.compose.repeat_needs_time").getString(), false);
            return;
        }
        setStatus(Component.translatable("nimm_mail.compose.sending").getString(), true);
        PacketDistributor.sendToServer(new Payloads.SendMail(toAll, r, subjectBox.getValue(), bodyBox.getValue(), at, repeat));
    }

    private void backToInbox() {
        if (minecraft != null && minecraft.player != null) minecraft.player.closeContainer(); // items go back to you
        PacketDistributor.sendToServer(new Payloads.OpenInbox());
    }

    public void setStatus(String msg, boolean ok) {
        this.status = msg;
        this.statusOk = ok;
    }

    // ---------------- rendering ----------------

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        Ui.panel(g, leftPos, topPos, imageWidth, imageHeight);
        Ui.header(g, font, leftPos, topPos, imageWidth, title, null, menu.operator ? "Staff" : null);
        g.blitSprite(InboxScreen.CREST, leftPos + Ui.MARGIN, topPos + 3, 16, 16);
        Ui.field(g, toBox.getX(), toBox.getY(), toBox.getWidth(), toBox.getHeight(), toBox.isFocused());
        Ui.field(g, subjectBox.getX(), subjectBox.getY(), subjectBox.getWidth(), subjectBox.getHeight(), subjectBox.isFocused());
        if (sendAtBox != null) Ui.field(g, sendAtBox.getX(), sendAtBox.getY(), sendAtBox.getWidth(), sendAtBox.getHeight(), sendAtBox.isFocused());
        // attachment tray
        Ui.round(g, leftPos + ComposeMenu.ATTACH_X - 3, topPos + ComposeMenu.ATTACH_Y - 3, 9 * 18 + 6, 24, 0x2286D9A0);
        Ui.outline(g, leftPos + ComposeMenu.ATTACH_X - 3, topPos + ComposeMenu.ATTACH_Y - 3, 9 * 18 + 6, 24, 0x4486D9A0);
        for (int i = 0; i < Mail.MAX_ITEMS; i++) {
            Ui.slot(g, leftPos + ComposeMenu.ATTACH_X + i * 18 - 1, topPos + ComposeMenu.ATTACH_Y - 1);
        }
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++)
                Ui.slot(g, leftPos + ComposeMenu.INV_X + col * 18 - 1, topPos + ComposeMenu.INV_Y + row * 18 - 1);
        for (int col = 0; col < 9; col++)
            Ui.slot(g, leftPos + ComposeMenu.INV_X + col * 18 - 1, topPos + ComposeMenu.INV_Y + 57);
        Ui.motto(g, font, leftPos + imageWidth / 2, topPos + imageHeight + 6);
    }

    @Override
    protected void renderSlot(GuiGraphics g, net.minecraft.world.inventory.Slot slot) {
        ItemStack s = slot.getItem();
        if (s.getCount() < 100) {
            super.renderSlot(g, slot);
            return;
        }
        // mail slots hold up to 999: draw the count small enough to stay inside the slot
        g.renderItem(s, slot.x, slot.y, slot.x + slot.y * imageWidth);
        Ui.itemDecorations(g, font, s, slot.x, slot.y);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        Ui.text(g, font, Component.translatable("nimm_mail.compose.to"), 8, 32, 46, Ui.TEXT_SOFT);
        Ui.text(g, font, Component.translatable("nimm_mail.compose.subject"), 8, 52, 46, Ui.TEXT_SOFT);
        {
            g.blitSprite(InboxScreen.CLOCK, 8, 120, 9, 9);
            Ui.text(g, font, Component.translatable("nimm_mail.compose.send_at"), 20, 121, 46, Ui.TEXT_SOFT);
        }
        g.drawString(font, Component.translatable("nimm_mail.compose.attachments"), 8, ComposeMenu.ATTACH_Y - 13, Ui.MINT, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, Ui.TEXT_DIM, false);

        Component hint;
        long at = sendAt();
        if (at > 0) hint = Component.literal("Goes out " + new java.text.SimpleDateFormat("EEE dd MMM, HH:mm").format(new java.util.Date(at))
                + " · " + untilText(at - System.currentTimeMillis()));
        else if (at < 0) hint = Component.translatable("nimm_mail.compose.bad_time");
        else if (toAll) hint = Component.translatable("nimm_mail.compose.hint_all", menu.knownNames.size());
        else if (menu.operator && recipients().size() > 1) hint = Component.translatable("nimm_mail.compose.hint_many", recipients().size());
        else hint = Component.translatable("nimm_mail.compose.hint_player");
        Ui.text(g, font, hint, 8, ComposeMenu.ATTACH_Y + 22, imageWidth - 16, at < 0 ? Ui.ROSE : at > 0 ? Ui.LAVENDER : Ui.TEXT_DIM);

        if (!status.isEmpty()) {
            int labelW = font.width(Component.translatable("nimm_mail.compose.attachments")) + 12;
            Ui.textRight(g, font, status, imageWidth - 8, ComposeMenu.ATTACH_Y - 13, imageWidth - 16 - labelW, statusOk ? Ui.MINT : Ui.ROSE);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        renderSuggestions(g, mx, my);
        renderTooltip(g, mx, my);
    }

    private int suggestX() { return toBox.getX(); }
    private int suggestY() { return toBox.getY() + toBox.getHeight() + 3; }

    private void renderSuggestions(GuiGraphics g, int mx, int my) {
        if (suggestions.isEmpty() || !toBox.isFocused()) return;
        int x = suggestX(), y = suggestY(), w = toBox.getWidth();
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        Ui.round(g, x - 4, y - 1, w + 8, suggestions.size() * 11 + 4, 0xF2161433);
        Ui.outline(g, x - 4, y - 1, w + 8, suggestions.size() * 11 + 4, Ui.alpha(Ui.LAVENDER, 0.7f));
        for (int i = 0; i < suggestions.size(); i++) {
            int ry = y + 1 + i * 11;
            boolean hover = mx >= x && mx < x + w && my >= ry && my < ry + 11;
            if (hover || i == 0) Ui.round(g, x - 2, ry, w + 4, 11, Ui.CARD_SELECTED);
            Ui.text(g, font, suggestions.get(i), x + 2, ry + 2, w - (i == 0 ? font.width("Tab") + 8 : 4), i == 0 ? Ui.TEXT : Ui.TEXT_SOFT);
        }
        g.drawString(font, "Tab", x + w - font.width("Tab"), y + 3, Ui.TEXT_DIM, false);
        g.pose().popPose();
    }

    // ---------------- input ----------------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (!suggestions.isEmpty() && toBox.isFocused()) {
            int x = suggestX(), y = suggestY(), w = toBox.getWidth();
            if (mx >= x && mx < x + w && my >= y && my < y + suggestions.size() * 11) {
                acceptSuggestion(suggestions.get(Math.min(suggestions.size() - 1, Math.max(0, (int) ((my - y - 1) / 11)))));
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) return super.keyPressed(key, scan, mods);
        if (key == GLFW.GLFW_KEY_TAB && toBox.isFocused() && !suggestions.isEmpty()) {
            acceptSuggestion(suggestions.get(0));
            return true;
        }
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && toBox.isFocused() && !suggestions.isEmpty()) {
            acceptSuggestion(suggestions.get(0));
            return true;
        }
        // While typing, don't let "E" close the screen or number keys move items.
        var focused = getFocused();
        if (focused instanceof EditBox || focused instanceof MultiLineEditBox) {
            if (focused.keyPressed(key, scan, mods)) return true;
            if (key != GLFW.GLFW_KEY_TAB) return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        sendBtn.active = toAll || !toBox.getValue().isBlank();
        sendBtn.setMessage(Component.translatable(sendAt() > 0 ? "nimm_mail.compose.schedule" : "nimm_mail.compose.send"));
    }
}
