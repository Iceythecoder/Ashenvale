package org.alter.runelite.quest;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Perspective;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

final class MageGroundTargetOverlay extends Overlay {
    private final Client client;

    MageGroundTargetOverlay(Client client) {
        this.client = client;
        setLayer(OverlayLayer.ABOVE_SCENE);
        setPosition(OverlayPosition.DYNAMIC);
    }

    private int selection() {
        if (client.getGameState() != GameState.LOGGED_IN) return 0;
        int packed = client.getVarpValue(4649);
        return (packed & 0xFF000000) == 0x4D000000 ? packed & 255 : 0;
    }

    void prioritizeGroundClick() {
        if (selection() == 0 || client.isMenuOpen()) return;
        MenuEntry walk = null;
        List<MenuEntry> entries = new ArrayList<>();
        for (MenuEntry entry : client.getMenuEntries()) {
            if (entry.getType() == MenuAction.WALK) walk = entry;
            else entries.add(entry);
        }
        if (walk == null) return;
        entries.add(walk.setForceLeftClick(true));
        client.setMenuEntries(entries.toArray(new MenuEntry[0]));
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        int selected = selection();
        if (selected == 0 || client.isMenuOpen()) return null;
        var tile = client.getSelectedSceneTile();
        if (tile == null) return null;
        var player = client.getLocalPlayer();
        if (player == null) return null;
        var local = tile.getLocalLocation();
        int packed = client.getVarpValue(4649);
        int range = (packed >>> 8) & 255;
        int radius = (packed >>> 16) & 255;
        boolean inRange = Math.abs(player.getLocalLocation().getSceneX() - local.getSceneX()) <= range
            && Math.abs(player.getLocalLocation().getSceneY() - local.getSceneY()) <= range;
        Color colour = !inRange ? new Color(224, 73, 67) :
            selected == 1 ? new Color(114, 211, 255) :
                selected == 4 ? new Color(247, 204, 104) : new Color(180, 118, 255);
        var view = client.getTopLevelWorldView();
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                LocalPoint point = LocalPoint.fromScene(local.getSceneX() + x, local.getSceneY() + y, view);
                Polygon polygon = Perspective.getCanvasTilePoly(client, point);
                if (polygon == null) continue;
                graphics.setColor(new Color(colour.getRed(), colour.getGreen(), colour.getBlue(), 38));
                graphics.fillPolygon(polygon);
                graphics.setColor(colour);
                graphics.drawPolygon(polygon);
            }
        }
        return null;
    }
}
