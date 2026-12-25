package de.nimmerland.mail.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;

/**
 * Nimmerland "night sky" look: deep indigo glass panels, a soft starfield, and the Wish colours
 * as accents (Gacha blue, Lunar lavender, Verdant mint). Everything is drawn with fills, no textures.
 */
final class Ui {
    // night sky
    static final int SKY_TOP = 0xF2121430;
    static final int SKY_BOTTOM = 0xF2231A48;
    static final int EDGE = 0xFF3B3473;
    static final int EDGE_GLOW = 0x55B79BFA;

    // Wish palette
    static final int BLUE = 0xFF60A5FA;      // Gacha Wishes
    static final int LAVENDER = 0xFFB79BFA;  // Lunar Wishes
    static final int MINT = 0xFF86D9A0;      // Verdant Wishes
    static final int ROSE = 0xFFF08A9B;

    // text
    static final int TEXT = 0xFFEDE9FE;
    static final int TEXT_SOFT = 0xFFB3ADD6;
    static final int TEXT_DIM = 0xFF7C76A6;

    // surfaces
    static final int CARD = 0x1FFFFFFF;
    static final int CARD_HOVER = 0x33FFFFFF;
    static final int CARD_SELECTED = 0x40B79BFA;
    static final int FIELD = 0x80090A1E;
    static final int FIELD_EDGE = 0x55B79BFA;

    private Ui() {}

    /** Filled rectangle with 2px rounded corners (no overlapping fills, so translucent colours stay even). */
    static void round(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 2, y, x + w - 2, y + 1, color);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, color);
        g.fill(x, y + 2, x + w, y + h - 2, color);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, color);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
    }

    /** 1px rounded outline. */
    static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 2, y, x + w - 2, y + 1, color);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
        g.fill(x, y + 2, x + 1, y + h - 2, color);
        g.fill(x + w - 1, y + 2, x + w, y + h - 2, color);
        g.fill(x + 1, y + 1, x + 2, y + 2, color);
        g.fill(x + w - 2, y + 1, x + w - 1, y + 2, color);
        g.fill(x + 1, y + h - 2, x + 2, y + h - 1, color);
        g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, color);
    }

    static void circle(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy < r; dy++) {
            double fy = dy + 0.5;
            int half = (int) Math.round(Math.sqrt(r * r - fy * fy));
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color);
        }
    }

    /** Horizontal Gacha → Lunar → Verdant gradient line. */
    static void wishLine(GuiGraphics g, int x, int y, int w, int alpha) {
        for (int i = 0; i < w; i += 2) {
            float t = i / (float) Math.max(1, w - 1);
            int c = t < 0.5f ? lerp(BLUE, LAVENDER, t * 2) : lerp(LAVENDER, MINT, (t - 0.5f) * 2);
            g.fill(x + i, y, x + Math.min(i + 2, w), y + 1, (alpha << 24) | (c & 0xFFFFFF));
        }
    }

    static int lerp(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int gg = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | (r << 16) | (gg << 8) | bl;
    }

    static int alpha(int color, float a) {
        return ((int) (((color >>> 24) & 255) * a) << 24) | (color & 0xFFFFFF);
    }

    /** The main window: glassy night gradient, starfield, soft lavender rim and drop shadow. */
    static void panel(GuiGraphics g, int x, int y, int w, int h) {
        round(g, x - 2, y + 2, w + 6, h + 4, 0x40000000); // shadow
        // gradient body with rounded corners
        g.fillGradient(x, y + 2, x + w, y + h - 2, SKY_TOP, SKY_BOTTOM);
        g.fill(x + 2, y, x + w - 2, y + 1, SKY_TOP);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, SKY_TOP);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, SKY_BOTTOM);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, SKY_BOTTOM);
        stars(g, x, y, w, h);
        // soft aurora glow near the top
        g.fillGradient(x + 1, y + 1, x + w - 1, y + 28, 0x22B79BFA, 0x00B79BFA);
        outline(g, x, y, w, h, EDGE);
        g.fill(x + 3, y + 1, x + w - 3, y + 2, EDGE_GLOW);
    }

    private static void stars(GuiGraphics g, int x, int y, int w, int h) {
        long now = System.currentTimeMillis();
        int n = w * h / 900;
        long seed = 0x5EEDL;
        for (int i = 0; i < n; i++) {
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            int sx = (int) ((seed >>> 33) % (w - 6)) + 3;
            int sy = (int) ((seed >>> 13) % (h - 6)) + 3;
            int kind = (int) ((seed >>> 50) & 7);
            float tw = 0.45f + 0.55f * (float) Math.abs(Math.sin(now / 900.0 + i * 1.7));
            int base = kind == 0 ? LAVENDER : kind == 1 ? BLUE : 0xFFFFFFFF;
            int c = alpha(base, (kind < 2 ? 0.55f : 0.35f) * tw);
            g.fill(x + sx, y + sy, x + sx + 1, y + sy + 1, c);
            if (kind == 0 && (i % 3 == 0)) { // a few sparkle crosses
                int cc = alpha(base, 0.25f * tw);
                g.fill(x + sx - 1, y + sy, x + sx, y + sy + 1, cc);
                g.fill(x + sx + 1, y + sy, x + sx + 2, y + sy + 1, cc);
                g.fill(x + sx, y + sy - 1, x + sx + 1, y + sy, cc);
                g.fill(x + sx, y + sy + 1, x + sx + 1, y + sy + 2, cc);
            }
        }
    }

    /** Outer margin used on every side of every NIMM Mail window. */
    static final int MARGIN = 8;

    /**
     * Splits {@code total} pixels into {@code n} widths with {@code gap} between them, so the row fills the
     * space exactly. Leftover pixels go to matching outer/inner pairs, so the row is mirror-symmetric.
     */
    static int[] split(int total, int n, int gap) {
        int[] w = new int[n];
        int free = total - gap * (n - 1);
        java.util.Arrays.fill(w, free / n);
        int rest = free - (free / n) * n;
        for (int i = 0; rest > 0 && i <= (n - 1) / 2; i++) {
            int j = n - 1 - i;
            if (i == j) { w[i]++; rest--; }
            else if (rest >= 2) { w[i]++; w[j]++; rest -= 2; }
        }
        if (rest > 0) { // odd leftover with an even count: widen the gaps' neighbours in the middle
            w[n / 2 - 1] += rest / 2 + rest % 2;
            w[n / 2] += rest / 2;
        }
        return w;
    }

    /** Title row (a 16px icon sprite goes at x+8,y+3), plus the wish gradient underline. */
    static void header(GuiGraphics g, Font font, int x, int y, int w, Component title, String subtitle, String right) {
        int avail = w - 27 - MARGIN;
        int rightW = 0;
        if (right != null) {
            String r = ellipsize(font, right, avail / 2);
            rightW = font.width(r) + 8;
            g.drawString(font, r, x + w - MARGIN - font.width(r), y + 7, TEXT_SOFT, false);
        }
        String t = ellipsize(font, title.getString(), avail - rightW, title.getStyle());
        g.drawString(font, Component.literal(t).withStyle(title.getStyle()), x + 27, y + 7, TEXT, false);
        if (subtitle != null) {
            int left = avail - rightW - font.width(t) - 4;
            if (left > 12) g.drawString(font, ellipsize(font, subtitle, left), x + 31 + font.width(t), y + 7, TEXT_DIM, false);
        }
        wishLine(g, x + MARGIN, y + 20, w - 2 * MARGIN, 0x90);
    }

    /** Input field frame drawn behind an unbordered EditBox (pass the EditBox bounds). */
    static void field(GuiGraphics g, int x, int y, int w, int h, boolean focused) {
        round(g, x - 4, y - 4, w + 8, h + 6, FIELD);
        outline(g, x - 4, y - 4, w + 8, h + 6, focused ? LAVENDER : FIELD_EDGE);
    }

    /** 18x18 item slot: dark glass with a faint lavender rim. */
    static void slot(GuiGraphics g, int x, int y) {
        round(g, x, y, 18, 18, 0x66070816);
        outline(g, x, y, 18, 18, 0x40B79BFA);
    }

    /** Small rounded pill label, e.g. STAFF / SERVER. */
    static int pill(GuiGraphics g, Font font, int rightX, int y, String text, int color) {
        int w = font.width(text) + 8;
        round(g, rightX - w, y - 2, w, 11, alpha(color, 0.25f));
        outline(g, rightX - w, y - 2, w, 11, alpha(color, 0.7f));
        g.drawString(font, text, rightX - w + 4, y, color, false);
        return w;
    }

    static void motto(GuiGraphics g, Font font, int centerX, int y) {
        String m = "One World. One Community. Endless Stories.";
        g.drawString(font, m, centerX - font.width(m) / 2, y, 0x99B3ADD6, false);
    }

    /** Small 5px scroll triangle drawn with fills (no font glyph needed). */
    static void arrow(GuiGraphics g, int cx, int y, boolean down, int color) {
        for (int i = 0; i < 3; i++) {
            int row = down ? i : 2 - i;
            g.fill(cx - 2 + i, y + row, cx + 3 - i, y + row + 1, color);
        }
    }

    /** Item decorations whose count always fits the slot: 100-999 is drawn a bit smaller. */
    static void itemDecorations(GuiGraphics g, Font font, net.minecraft.world.item.ItemStack stack, int x, int y) {
        if (stack.getCount() < 100) {
            g.renderItemDecorations(font, stack, x, y);
            return;
        }
        g.renderItemDecorations(font, stack, x, y, ""); // bars etc., no count
        String c = String.valueOf(stack.getCount());
        g.pose().pushPose();
        g.pose().translate(x + 17, y + 17, 200);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(font, c, -font.width(c), -8, 0xFFFFFFFF, true);
        g.pose().popPose();
    }

    // ---------------- text that always fits ----------------
    // Everything here measures with font.width(String/Component) and does its own breaking, so it does
    // not depend on the vanilla line splitter (which other client mods are known to replace).

    static int width(Font font, String s, Style style) {
        return style == Style.EMPTY ? font.width(s) : font.width(Component.literal(s).withStyle(style));
    }

    /** Shortens {@code s} with a trailing "…" so it is at most {@code maxW} pixels wide. */
    static String ellipsize(Font font, String s, int maxW, Style style) {
        if (s == null) return "";
        if (width(font, s, style) <= maxW) return s;
        int end = s.length();
        while (end > 0) {
            end = s.offsetByCodePoints(end, -1);
            String cand = s.substring(0, end).stripTrailing() + "…";
            if (width(font, cand, style) <= maxW) return cand;
        }
        return "";
    }

    static String ellipsize(Font font, String s, int maxW) {
        return ellipsize(font, s, maxW, Style.EMPTY);
    }

    /** Draws one line, cut with "…" if it would be wider than {@code maxW}. */
    static void text(GuiGraphics g, Font font, String s, int x, int y, int maxW, int color) {
        g.drawString(font, ellipsize(font, s, maxW), x, y, color, false);
    }

    static void text(GuiGraphics g, Font font, Component c, int x, int y, int maxW, int color) {
        g.drawString(font, Component.literal(ellipsize(font, c.getString(), maxW, c.getStyle())).withStyle(c.getStyle()),
                x, y, color, false);
    }

    /** Right-aligned single line ending at {@code rightX}. */
    static void textRight(GuiGraphics g, Font font, String s, int rightX, int y, int maxW, int color) {
        String t = ellipsize(font, s, maxW);
        g.drawString(font, t, rightX - font.width(t), y, color, false);
    }

    /** Word-wraps text (keeping line breaks) so no line is wider than {@code maxW}; over-long words are split. */
    static List<String> wrap(Font font, String text, int maxW) {
        List<String> out = new ArrayList<>();
        maxW = Math.max(maxW, 8);
        for (String para : text.replace("\r", "").replace('\t', ' ').split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : para.split(" ", -1)) {
                String cand = line.isEmpty() ? word : line + " " + word;
                if (font.width(cand) <= maxW) {
                    line.setLength(0);
                    line.append(cand);
                    continue;
                }
                if (!line.isEmpty()) {
                    out.add(line.toString());
                    line.setLength(0);
                }
                String rest = word;
                while (font.width(rest) > maxW) {
                    int cut = rest.offsetByCodePoints(0, 1);
                    while (cut < rest.length()) {
                        int next = rest.offsetByCodePoints(cut, 1);
                        if (font.width(rest.substring(0, next)) > maxW) break;
                        cut = next;
                    }
                    out.add(rest.substring(0, cut));
                    rest = rest.substring(cut);
                }
                line.append(rest);
            }
            out.add(line.toString());
        }
        return out;
    }

    /** Centred, word-wrapped text block; returns the height it used. */
    static int centered(GuiGraphics g, Font font, Component c, int centerX, int y, int maxW, int color) {
        List<String> lines = wrap(font, c.getString(), maxW);
        for (int i = 0; i < lines.size(); i++) {
            String l = lines.get(i);
            g.drawString(font, l, centerX - font.width(l) / 2, y + i * 10, color, false);
        }
        return lines.size() * 10;
    }
}

