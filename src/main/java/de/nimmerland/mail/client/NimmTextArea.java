package de.nimmerland.mail.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.Component;

/** Multi-line letter text box with the Nimmerland field style. */
public class NimmTextArea extends MultiLineEditBox {
    public NimmTextArea(Font font, int x, int y, int w, int h, Component placeholder, Component message) {
        super(font, x, y, w, h, placeholder, message);
    }

    @Override
    protected void renderBackground(GuiGraphics g) {
        Ui.round(g, getX(), getY(), getWidth(), getHeight(), Ui.FIELD);
        renderBorder(g, getX(), getY(), getWidth(), getHeight());
    }

    @Override
    protected void renderBorder(GuiGraphics g, int x, int y, int w, int h) {
        Ui.outline(g, x, y, w, h, isFocused() ? Ui.LAVENDER : Ui.FIELD_EDGE);
    }
}
