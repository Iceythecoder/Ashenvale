package org.alter.runelite.quest;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.InventoryID;
import net.runelite.api.ItemContainer;
import net.runelite.api.Point;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetInfo;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.tooltip.Tooltip;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;

final class AbilityCooldownBar extends Overlay {
    private static final int SLOT = 40;
    private static final int GAP = 4;
    private static final int EDGE = 7;
    private static final int HEIGHT = SLOT + EDGE * 2;
    private static final Font TIMER_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 15);
    private static final Color FRAME_DARK = new Color(51, 26, 13);
    private static final Color FRAME_LIGHT = new Color(220, 166, 72);
    private static final WidgetInfo[] MINIMAPS = {
        WidgetInfo.RESIZABLE_MINIMAP_DRAW_AREA, WidgetInfo.RESIZABLE_MINIMAP_STONES_DRAW_AREA,
        WidgetInfo.FIXED_VIEWPORT_MINIMAP_DRAW_AREA
    };

    private final Client client;
    private final TooltipManager tooltips;
    private final AbilityHotkeys hotkeys;
    private final Map<Ability, Rectangle> hitboxes = new EnumMap<>(Ability.class);

    AbilityCooldownBar(Client client, TooltipManager tooltips, AbilityHotkeys hotkeys) {
        this.client = client;
        this.tooltips = tooltips;
        this.hotkeys = hotkeys;
        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_WIDGETS);
    }

    enum Ability {
        RAPID(31012, "Rapid Strike", 30, new Color(239, 57, 57)),
        BLEED(31040, "Vampyric Bleed", 30, new Color(178, 51, 95)),
        ARCANE(31038, "Arcane Destruction", 30, new Color(155, 99, 255)),
        CHARGE(31050, "Offensive Charge", 15, new Color(255, 171, 49)),
        DIVINE(31039, "Divine Flash Heal", 30, new Color(81, 222, 237)),
        BLIZZARD(31064, "Ice Blizzard", 18, new Color(113, 207, 255)),
        BREATH(31065, "Dragon's Breath", 9, new Color(255, 104, 35)),
        IMPLOSION(31066, "Arcane Implosion", 24, new Color(157, 90, 237)),
        CONSECRATION(31067, "Consecration", 18, new Color(247, 185, 68)),
        RADIANCE(31068, "Divine Radiance", 9, new Color(251, 220, 121)),
        COVENANT(31069, "Divine Covenant", 24, new Color(255, 213, 152));

        final int itemId;
        final String label;
        final int cooldown;
        final Color colour;
        final BufferedImage icon;

        Ability(int itemId, String label, int cooldown, Color colour) {
            this.itemId = itemId;
            this.label = label;
            this.cooldown = cooldown;
            this.colour = colour;
            this.icon = paintIcon(this);
        }
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        hitboxes.clear();
        if (client.getGameState() != GameState.LOGGED_IN) return null;
        ItemContainer inventory = client.getItemContainer(InventoryID.INVENTORY);
        List<Ability> visible = new ArrayList<>(Ability.values().length);
        for (Ability ability : Ability.values()) {
            boolean carried = inventory != null && inventory.contains(ability.itemId);
            boolean caster = ability == Ability.ARCANE || ability == Ability.DIVINE;
            if (carried || (!caster && SigilCooldownOverlay.remainingSeconds(client, ability.itemId) > 0)) {
                visible.add(ability);
            }
        }
        if (visible.isEmpty()) return null;
        Rectangle minimap = minimapBounds();
        if (minimap == null) return null;

        int width = EDGE * 2 + visible.size() * SLOT + (visible.size() - 1) * GAP;
        int right = client.isResized() ? client.getCanvasWidth() : client.getViewportXOffset() + client.getViewportWidth();
        if (right < width + EDGE) return null;
        int x = right - width - 5;
        int y = minimap.y + minimap.height + (client.isResized() ? 22 : 4);
        if (y + HEIGHT > client.getCanvasHeight()) return null;
        Point mouse = client.getMouseCanvasPosition();

        Graphics2D bar = (Graphics2D) graphics.create();
        try {
            bar.translate(x, y);
            bar.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            paintFrame(bar, width);
            for (int i = 0; i < visible.size(); i++) {
                Ability ability = visible.get(i);
                int left = EDGE + i * (SLOT + GAP);
                int seconds = SigilCooldownOverlay.remainingSeconds(client, ability.itemId);
                paintSlot(bar, ability, left, seconds);
                Rectangle bounds = new Rectangle(x + left, y + EDGE, SLOT, SLOT);
                hitboxes.put(ability, bounds);
                if (mouse != null && bounds.contains(mouse.getX(), mouse.getY())) {
                    String binding = hotkeys.get(ability);
                    tooltips.add(new Tooltip(ability.label + "<br>" + (seconds == 0 ? "Ready" : formatTime(seconds) + " remaining")
                        + (binding == null ? "" : "<br>" + binding)));
                }
            }
        } finally {
            bar.dispose();
        }
        return null;
    }

    Ability at(Point point) {
        if (point == null || client.getGameState() != GameState.LOGGED_IN) return null;
        for (Map.Entry<Ability, Rectangle> entry : hitboxes.entrySet()) {
            if (entry.getValue().contains(point.getX(), point.getY())) return entry.getKey();
        }
        return null;
    }

    private Rectangle minimapBounds() {
        for (WidgetInfo info : MINIMAPS) {
            Widget widget = client.getWidget(info);
            if (widget != null && !widget.isHidden() && !widget.getBounds().isEmpty()) return widget.getBounds();
        }
        return null;
    }

    private static void paintFrame(Graphics2D g, int width) {
        g.setColor(new Color(0, 0, 0, 150));
        g.fillRoundRect(1, 3, width - 1, HEIGHT + 1, 11, 11);
        g.setColor(new Color(72, 12, 12));
        g.fillPolygon(new int[]{3, 10, 5}, new int[]{HEIGHT - 8, HEIGHT - 1, HEIGHT + 8}, 3);
        g.fillPolygon(new int[]{width - 4, width - 11, width - 6}, new int[]{HEIGHT - 8, HEIGHT - 1, HEIGHT + 8}, 3);
        g.setPaint(new GradientPaint(0, 0, FRAME_LIGHT, 0, HEIGHT, FRAME_DARK));
        g.fillRoundRect(0, 0, width, HEIGHT, 11, 11);
        g.setColor(new Color(27, 16, 15));
        g.fillRoundRect(4, 4, width - 8, HEIGHT - 8, 8, 8);
        g.setColor(new Color(133, 83, 33));
        g.drawRoundRect(3, 3, width - 7, HEIGHT - 7, 8, 8);
        for (int corner : new int[]{5, width - 6}) {
            g.setColor(FRAME_LIGHT);
            g.fillOval(corner - 2, 3, 4, 4);
            g.fillOval(corner - 2, HEIGHT - 7, 4, 4);
        }
    }

    private static void paintSlot(Graphics2D g, Ability ability, int left, int seconds) {
        g.drawImage(ability.icon, left, EDGE, null);
        if (seconds == 0) return;
        int sweep = (int) Math.round(360.0 * Math.min(seconds, ability.cooldown) / ability.cooldown);
        g.setColor(new Color(0, 0, 0, 104));
        g.fillRoundRect(left + 2, EDGE + 2, SLOT - 4, SLOT - 4, 6, 6);
        g.setColor(new Color(0, 0, 0, 122));
        g.fill(new Arc2D.Double(left + 2, EDGE + 2, SLOT - 4, SLOT - 4, 90, -sweep, Arc2D.PIE));
        String text = formatTime(seconds);
        g.setFont(TIMER_FONT);
        int x = left + (SLOT - g.getFontMetrics().stringWidth(text)) / 2;
        int y = EDGE + (SLOT + g.getFontMetrics().getAscent() - g.getFontMetrics().getDescent()) / 2;
        g.setColor(Color.BLACK);
        g.drawString(text, x + 1, y + 1);
        g.setColor(seconds <= 9 ? new Color(255, 218, 91) : Color.WHITE);
        g.drawString(text, x, y);
    }

    static String formatTime(int seconds) {
        return seconds < 60 ? seconds + "s" : String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    private static BufferedImage paintIcon(Ability ability) {
        BufferedImage icon = new BufferedImage(SLOT, SLOT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = icon.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color colour = ability.colour;
            g.setPaint(new GradientPaint(0, 0, colour.darker(), SLOT, SLOT, new Color(21, 14, 25)));
            g.fillRoundRect(0, 0, SLOT, SLOT, 8, 8);
            g.setColor(new Color(215, 173, 105));
            g.drawRoundRect(0, 0, SLOT - 1, SLOT - 1, 8, 8);
            g.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(colour.getRed(), colour.getGreen(), colour.getBlue(), 145));
            drawSymbol(g, ability.itemId);
            g.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(colour.brighter().brighter());
            drawSymbol(g, ability.itemId);
        } finally {
            g.dispose();
        }
        return icon;
    }

    private static void drawSymbol(Graphics2D g, int itemId) {
        Path2D line = new Path2D.Double();
        switch (itemId) {
            case 31012:
                for (int i = 0; i < 3; i++) {
                    line.moveTo(8 + i * 5, 23 + i * 4);
                    line.quadTo(13 + i * 5, 12 + i * 4, 24 + i * 5, 8 + i * 4);
                }
                break;
            case 31040:
                line.moveTo(20, 7);
                line.curveTo(16, 14, 10, 20, 12, 26);
                line.curveTo(15, 35, 29, 34, 29, 25);
                line.curveTo(29, 20, 23, 12, 20, 7);
                break;
            case 31038:
                g.drawOval(9, 9, 22, 22);
                g.drawOval(16, 16, 8, 8);
                for (int i = 0; i < 4; i++) {
                    double angle = i * Math.PI / 2;
                    line.moveTo(20 + Math.cos(angle) * 9, 20 + Math.sin(angle) * 9);
                    line.lineTo(20 + Math.cos(angle) * 13, 20 + Math.sin(angle) * 13);
                }
                break;
            case 31050:
                line.moveTo(8, 30);
                line.lineTo(30, 9);
                line.lineTo(18, 12);
                line.moveTo(30, 9);
                line.lineTo(27, 21);
                line.moveTo(10, 21);
                line.lineTo(18, 13);
                line.moveTo(17, 29);
                line.lineTo(24, 22);
                break;
            case 31064:
                for (int i = 0; i < 6; i++) {
                    double angle = i * Math.PI / 3;
                    line.moveTo(20, 20);
                    line.lineTo(20 + Math.cos(angle) * 13, 20 + Math.sin(angle) * 13);
                }
                break;
            case 31065:
                line.moveTo(10, 28);
                line.quadTo(26, 34, 31, 20);
                line.quadTo(32, 13, 24, 8);
                line.quadTo(26, 19, 20, 19);
                line.quadTo(21, 14, 17, 12);
                line.quadTo(17, 20, 10, 28);
                break;
            case 31066:
                g.drawOval(8, 8, 24, 24);
                g.drawOval(16, 16, 8, 8);
                line.moveTo(8, 20);
                line.lineTo(15, 20);
                line.moveTo(25, 20);
                line.lineTo(32, 20);
                break;
            case 31067:
                g.drawOval(7, 7, 26, 26);
                line.moveTo(20, 10);
                line.lineTo(30, 20);
                line.lineTo(20, 30);
                line.lineTo(10, 20);
                line.closePath();
                break;
            case 31068:
                for (int i = 0; i < 8; i++) {
                    double angle = i * Math.PI / 4;
                    line.moveTo(20 + Math.cos(angle) * 5, 20 + Math.sin(angle) * 5);
                    line.lineTo(20 + Math.cos(angle) * 14, 20 + Math.sin(angle) * 14);
                }
                break;
            case 31069:
                g.drawOval(8, 12, 14, 15);
                g.drawOval(18, 12, 14, 15);
                break;
            default:
                line.moveTo(20, 8);
                line.lineTo(20, 32);
                line.moveTo(8, 20);
                line.lineTo(32, 20);
                break;
        }
        g.draw(line);
    }
}
