package de.nimmerland.mail.client;

import de.nimmerland.mail.data.Mail;
import de.nimmerland.mail.data.ScheduledMail;
import de.nimmerland.mail.menu.ComposeMenu;
import de.nimmerland.mail.net.Payloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.*;

/** Write a letter: recipient(s), subject, message and up to 9 attached items. */
public class ComposeScreen extends AbstractContainerScreen<ComposeMenu> {
    private static final int SUGGEST_MAX = 6;

    private EditBox toBox;
    private EditBox subjectBox;
    private MultiLineEditBox bodyBox;
    private Button allBtn;
    private Button sendBtn;
    private boolean toAll;
    private String status = "";
    private boolean statusOk;
    private List<String> suggestions = List.of();
    private EditBox sendAtBox;
    private Button repeatBtn;
    private int repeat = ScheduledMail.ONCE;

    public ComposeScreen(ComposeMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 300;
        imageHeight = 262;
        titleLabelX = 7;
        titleLabelY = 5;
        inventoryLabelX = ComposeMenu.INV_X;
        inventoryLabelY = ComposeMenu.INV_Y - 11;
    }

    @Override
    protected void init() {
        super.init();
        String oldTo = toBox != null ? toBox.getValue() : menu.prefillRecipient;
        String oldSubj = subjectBox != null ? subjectBox.getValue() : menu.prefillSubject;
        String oldBody = bodyBox != null ? bodyBox.getValue() : "";
        String oldAt = sendAtBox != null ? sendAtBox.getValue() : "";

        int toW = menu.operator ? 184 : 242;
        toBox = new EditBox(font, leftPos + 52, topPos + 22, toW, 14, Component.translatable("nimm_mail.compose.to"));
        toBox.setMaxLength(menu.operator ? 2000 : 32);
        toBox.setValue(oldTo);
        toBox.setHint(Component.translatable(menu.operator ? "nimm_mail.compose.to_hint_op" : "nimm_mail.compose.to_hint"));
        toBox.setResponder(s -> updateSuggestions());
        addRenderableWidget(toBox);

        if (menu.operator) {
            allBtn = addRenderableWidget(Button.builder(Component.empty(), b -> {
                toAll = !toAll;
                updateAllState();
            }).bounds(leftPos + 240, topPos + 20, 54, 18).build());
            allBtn.setTooltip(Tooltip.create(Component.translatable("nimm_mail.compose.all_tooltip", menu.knownNames.size())));
            updateAllState();
        }

        subjectBox = new EditBox(font, leftPos + 52, topPos + 41, 242, 14, Component.translatable("nimm_mail.compose.subject"));
        subjectBox.setMaxLength(Mail.MAX_SUBJECT);
        subjectBox.setValue(oldSubj);
        addRenderableWidget(subjectBox);

        bodyBox = new MultiLineEditBox(font, leftPos + 8, topPos + 60, 286, menu.operator ? 34 : 52,
                Component.translatable("nimm_mail.compose.body_hint"), Component.translatable("nimm_mail.compose.body"));
        bodyBox.setCharacterLimit(Mail.MAX_BODY);
        bodyBox.setValue(oldBody);
        addRenderableWidget(bodyBox);

        if (menu.operator) {
            sendAtBox = new EditBox(font, leftPos + 52, topPos + 108, 150, 14, Component.translatable("nimm_mail.compose.send_at"));
            sendAtBox.setMaxLength(32);
            sendAtBox.setValue(oldAt);
            sendAtBox.setHint(Component.translatable("nimm_mail.compose.send_at_hint"));
            sendAtBox.setTooltip(Tooltip.create(Component.translatable("nimm_mail.compose.send_at_tooltip")));
            addRenderableWidget(sendAtBox);
            repeatBtn = addRenderableWidget(Button.builder(Component.empty(), b -> {
                repeat = (repeat + 1) % 3;
                updateRepeat();
            }).bounds(leftPos + 206, topPos + 106, 88, 18).build());
            updateRepeat();
        }

        sendBtn = addRenderableWidget(Button.builder(Component.translatable("nimm_mail.compose.send"), b -> send())
                .bounds(leftPos + 178, topPos + 136, 56, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("nimm_mail.compose.back"), b -> backToInbox())
                .bounds(leftPos + 238, topPos + 136, 56, 20).build());

        setInitialFocus(oldTo.isEmpty() ? toBox : subjectBox.getValue().isEmpty() ? subjectBox : bodyBox);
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
        Ui.panel(g, leftPos, topPos, imageWidth, imageHeight, 16);
        for (int i = 0; i < Mail.MAX_ITEMS; i++) {
            Ui.slot(g, leftPos + ComposeMenu.ATTACH_X + i * 18 - 1, topPos + ComposeMenu.ATTACH_Y - 1);
        }
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++)
                Ui.slot(g, leftPos + ComposeMenu.INV_X + col * 18 - 1, topPos + ComposeMenu.INV_Y + row * 18 - 1);
        for (int col = 0; col < 9; col++)
            Ui.slot(g, leftPos + ComposeMenu.INV_X + col * 18 - 1, topPos + ComposeMenu.INV_Y + 57);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, Component.literal("✉ ").append(title), titleLabelX, titleLabelY, 0xFFFFFFFF, true);
        if (menu.operator) {
            String op = "★ Operator";
            g.drawString(font, op, imageWidth - 7 - font.width(op), titleLabelY, 0xFFFFE7B0, false);
        }
        g.drawString(font, Component.translatable("nimm_mail.compose.to"), 8, 25, Ui.INK, false);
        g.drawString(font, Component.translatable("nimm_mail.compose.subject"), 8, 44, Ui.INK, false);
        g.drawString(font, Component.translatable("nimm_mail.compose.attachments"), 8, ComposeMenu.ATTACH_Y - 11, Ui.INK, false);
        if (menu.operator) g.drawString(font, Component.translatable("nimm_mail.compose.send_at"), 8, 111, Ui.INK, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, Ui.INK, false);

        // hint under the attachments
        Component hint;
        long at = sendAt();
        if (at > 0) hint = Component.literal("⌚ " + new java.text.SimpleDateFormat("EEE dd MMM yyyy, HH:mm").format(new java.util.Date(at))
                + " (" + untilText(at - System.currentTimeMillis()) + ")");
        else if (at < 0) hint = Component.translatable("nimm_mail.compose.bad_time");
        else if (toAll) hint = Component.translatable("nimm_mail.compose.hint_all", menu.knownNames.size());
        else if (menu.operator && recipients().size() > 1) hint = Component.translatable("nimm_mail.compose.hint_many", recipients().size());
        else hint = Component.translatable("nimm_mail.compose.hint_player");
        g.drawString(font, hint, 8, ComposeMenu.ATTACH_Y + 21, Ui.INK_SOFT, false);

        if (!status.isEmpty()) {
            String s = font.plainSubstrByWidth(status, 200);
            g.drawString(font, s, imageWidth - 8 - font.width(s), ComposeMenu.ATTACH_Y - 11, statusOk ? 0xFF2E7D32 : Ui.ACCENT, false);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        renderSuggestions(g, mx, my);
        renderTooltip(g, mx, my);
    }

    private int suggestX() { return toBox.getX(); }
    private int suggestY() { return toBox.getY() + toBox.getHeight() + 1; }

    private void renderSuggestions(GuiGraphics g, int mx, int my) {
        if (suggestions.isEmpty() || !toBox.isFocused()) return;
        int x = suggestX(), y = suggestY(), w = toBox.getWidth();
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(x - 1, y - 1, x + w + 1, y + suggestions.size() * 11 + 1, Ui.BORDER);
        for (int i = 0; i < suggestions.size(); i++) {
            int ry = y + i * 11;
            boolean hover = mx >= x && mx < x + w && my >= ry && my < ry + 11;
            g.fill(x, ry, x + w, ry + 11, hover || i == 0 ? Ui.SELECT : Ui.PAPER);
            g.drawString(font, suggestions.get(i), x + 3, ry + 2, Ui.INK, false);
        }
        g.drawString(font, "Tab ↹", x + w - 30, y + 2, Ui.INK_SOFT, false);
        g.pose().popPose();
    }

    // ---------------- input ----------------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (!suggestions.isEmpty() && toBox.isFocused()) {
            int x = suggestX(), y = suggestY(), w = toBox.getWidth();
            if (mx >= x && mx < x + w && my >= y && my < y + suggestions.size() * 11) {
                acceptSuggestion(suggestions.get((int) ((my - y) / 11)));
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
