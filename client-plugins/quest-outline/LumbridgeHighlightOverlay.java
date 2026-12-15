package org.alter.runelite.quest;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.GroundObject;
import net.runelite.api.Perspective;
import net.runelite.api.Tile;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;

final class LumbridgeHighlightOverlay extends Overlay {
    private static final Color QUEST_GOLD = new Color(227, 186, 70, 185);
    private static final Color TILE_FILL = new Color(227, 186, 70, 40);
    private final Client client;
    private final ModelOutlineRenderer outlines;

    LumbridgeHighlightOverlay(Client client, ModelOutlineRenderer outlines) {
        this.client = client;
        this.outlines = outlines;
        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_SCENE);
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        if (client.getGameState() != GameState.LOGGED_IN || !client.isInInstancedRegion() || client.getPlane() != 0) return null;
        int marker = client.getVarpValue(4640);
        int kind = marker >>> 28;
        if (kind != 6 && kind != 7) return null;
        int x = (marker >>> 14) & 0x3fff;
        int z = marker & 0x3fff;
        LocalPoint point = LocalPoint.fromWorld(client, x, z);
        if (kind == 7 && point != null) {
            Tile tile = client.getScene().getTiles()[0][point.getSceneX()][point.getSceneY()];
            GroundObject trapdoor = tile == null ? null : tile.getGroundObject();
            if (trapdoor != null && trapdoor.getId() == 14880) {
                outlines.drawOutline(trapdoor, 2, QUEST_GOLD, 1);
                return null;
            }
        }

        Graphics2D markerGraphics = (Graphics2D) graphics.create();
        try {
            markerGraphics.setStroke(new BasicStroke(2));
            drawTile(markerGraphics, point);
            if (kind == 6) drawTile(markerGraphics, LocalPoint.fromWorld(client, x, z - 1));
        } finally {
            markerGraphics.dispose();
        }
        return null;
    }

    private void drawTile(Graphics2D graphics, LocalPoint point) {
        if (point == null) return;
        Polygon tile = Perspective.getCanvasTilePoly(client, point);
        if (tile == null) return;
        graphics.setColor(TILE_FILL);
        graphics.fill(tile);
        graphics.setColor(QUEST_GOLD);
        graphics.draw(tile);
    }
}
