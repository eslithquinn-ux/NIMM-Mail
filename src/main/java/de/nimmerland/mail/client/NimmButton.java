package de.nimmerland.mail.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Flat rounded button in the Nimmerland palette. */
public class NimmButton extends Button {
    public enum Style { PRIMARY, BLUE, MINT, GHOST, DANGER }

    private Style style;

    public NimmButton(int x, int y, int w, int h, Component label, Style style, OnPress onPress) {
        super(x, y, w, h, label, onPress, DEFAULT_NARRATION);
        this.style = style;
    }

    public void setStyle(Style style) {
        this.style = style;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
        Font font = Minecraft.getInstance().font;
        boolean hot = active && isHoveredOrFocused();
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        int accent = switch (style) {
            case PRIMARY -> Ui.LAVENDER;
            case BLUE -> Ui.BLUE;
            case MINT -> Ui.MINT;
            case GHOST -> Ui.TEXT_SOFT;
            case DANGER -> Ui.ROSE;
        };
        int textColor;
        if (!active) {
            Ui.round(g, x, y, w, h, 0x14FFFFFF);
            Ui.outline(g, x, y, w, h, 0x22FFFFFF);
            textColor = Ui.TEXT_DIM;
        } else if (style == Style.GHOST || style == Style.DANGER) {
            Ui.round(g, x, y, w, h, hot ? Ui.alpha(accent, 0.22f) : 0x18FFFFFF);
            Ui.outline(g, x, y, w, h, Ui.alpha(accent, hot ? 0.9f : 0.45f));
            textColor = style == Style.DANGER ? Ui.ROSE : Ui.TEXT;
        } else {
            int fill = hot ? Ui.lerp(accent, 0xFFFFFFFF, 0.25f) : accent;
            Ui.round(g, x, y, w, h, fill);
            g.fill(x + 2, y + 1, x + w - 2, y + 2, 0x55FFFFFF); // top sheen
            textColor = 0xFF161233;
        }
        Component msg = getMessage();
        String s = font.plainSubstrByWidth(msg.getString(), w - 6);
        g.drawString(font, s, x + (w - font.width(s)) / 2, y + (h - 8) / 2 + 1, textColor, false);
    }
}
