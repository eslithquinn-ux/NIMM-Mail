package de.nimmerland.mail.client;

import net.minecraft.client.gui.GuiGraphics;

/** Shared drawing helpers: a warm "letter paper" look, drawn with plain fills (no texture files needed). */
final class Ui {
    static final int PAPER = 0xFFF4EAD5;
    static final int PAPER_DARK = 0xFFE6D6B5;
    static final int BORDER = 0xFF5B3A1E;
    static final int HEADER = 0xFF8B5A2B;
    static final int INK = 0xFF3B2A1A;
    static final int INK_SOFT = 0xFF7A6248;
    static final int ACCENT = 0xFFC0392B;
    static final int GOLD = 0xFFB8860B;
    static final int SELECT = 0xFFE0C998;
    static final int HOVER = 0xFFEADBB9;

    private Ui() {}

    static void panel(GuiGraphics g, int x, int y, int w, int h, int headerH) {
        // drop shadow
        g.fill(x + 3, y + 3, x + w + 3, y + h + 3, 0x66000000);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, BORDER);
        g.fill(x, y, x + w, y + h, PAPER);
        if (headerH > 0) {
            g.fill(x, y, x + w, y + headerH, HEADER);
            // little stamp-like stripes on the header
            for (int i = 0; i < w; i += 8) {
                g.fill(x + i, y + headerH - 2, x + Math.min(i + 4, w), y + headerH - 1, ACCENT);
                g.fill(x + i + 4, y + headerH - 2, x + Math.min(i + 8, w), y + headerH - 1, 0xFF2E5E8C);
            }
        }
    }

    static void inset(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, PAPER_DARK);
        g.fill(x, y, x + w, y + 1, 0xFFB89F78);
        g.fill(x, y, x + 1, y + h, 0xFFB89F78);
        g.fill(x, y + h - 1, x + w, y + h, 0xFFFFF8EA);
        g.fill(x + w - 1, y, x + w, y + h, 0xFFFFF8EA);
    }

    /** Vanilla-style 18x18 item slot. x/y = top-left of the 16x16 item area minus 1. */
    static void slot(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 18, y + 18, 0xFF8B8B8B);
        g.fill(x, y, x + 17, y + 1, 0xFF373737);
        g.fill(x, y, x + 1, y + 17, 0xFF373737);
        g.fill(x + 1, y + 17, x + 18, y + 18, 0xFFFFFFFF);
        g.fill(x + 17, y + 1, x + 18, y + 18, 0xFFFFFFFF);
    }
}
