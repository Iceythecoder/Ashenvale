package org.alter.runelite.quest;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.widgets.WidgetItem;
import net.runelite.client.ui.overlay.WidgetItemOverlay;

final class SigilCooldownOverlay extends WidgetItemOverlay {
    private static final int INVENTORY_VARP = 4646;
    private static final int MARKER = 0x56000000;
    private static final Font FONT = new Font(Font.SANS_SERIF, Font.BOLD, 11);
    private static final Color BACKGROUND = new Color(0, 0, 0, 205);
    private final Client client;

    SigilCooldownOverlay(Client client) {
        this.client = client;
        showOnInventory();
    }

    static int remainingSeconds(int itemId, int packed) {
        if ((packed & 0xFF000000) != MARKER) return 0;
        switch (itemId) {
            case 31012: return packed & 0xFF; // Rapid Strike
            case 31040: return (packed >>> 8) & 0xFF; // Vampyric Bleed
            case 31038: // Arcane destruction
            case 31039: return (packed >>> 16) & 0xFF; // Divine flash heal shares the caster cooldown
            default: return 0;
        }
    }

    @Override
    public void renderItemOverlay(Graphics2D graphics, int itemId, WidgetItem item) {
        if (client.getGameState() != GameState.LOGGED_IN) return;
        int seconds = remainingSeconds(itemId, client.getVarpValue(INVENTORY_VARP));
        if (seconds == 0) return;

        Rectangle bounds = item.getCanvasBounds();
        if (bounds == null || bounds.isEmpty()) return;
        Graphics2D label = (Graphics2D) graphics.create();
        try {
            label.setFont(FONT);
            String text = seconds + "s";
            int width = label.getFontMetrics().stringWidth(text);
            int height = label.getFontMetrics().getHeight();
            int x = bounds.x + (bounds.width - width) / 2;
            int y = bounds.y + bounds.height - height;
            label.setColor(BACKGROUND);
            label.fillRoundRect(x - 2, y, width + 4, height, 4, 4);
            label.setColor(Color.WHITE);
            label.drawString(text, x, y + label.getFontMetrics().getAscent());
        } finally {
            label.dispose();
        }
    }
}
