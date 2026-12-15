package org.alter.runelite.quest;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Point;
import net.runelite.api.Player;
import net.runelite.api.SpritePixels;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

final class RapidStrikeOverlay extends Overlay {
    // Revision 228 sprites referenced by the native block and damage hitsplat definitions.
    private static final int BLOCK_SPRITE = 1358;
    private static final int DAMAGE_SPRITE = 1359;
    private final Client client;
    private final int[] rolls = new int[5];
    private BufferedImage blockSprite;
    private BufferedImage damageSprite;
    private int marker;
    private int startCycle;
    private Actor target;

    RapidStrikeOverlay(Client client) {
        this.client = client;
        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_SCENE);
    }

    void tick() {
        Player player = client.getLocalPlayer();
        if (client.getGameState() != GameState.LOGGED_IN || player == null) {
            marker = 0;
            target = null;
            return;
        }
        int nextMarker = client.getVarpValue(4636);
        int cycle = client.getGameCycle();
        if ((nextMarker >>> 24) == 0x54 && nextMarker != marker) {
            marker = nextMarker;
            int index = marker & 0x7fff;
            target = (marker & 0x8000) != 0
                ? client.getNpcs().stream().filter(npc -> npc.getIndex() == index).findFirst().orElse(null)
                : player.getInteracting();
            for (int i = 0; i < rolls.length; i++) {
                int packed = client.getVarpValue(4630 + i / 2);
                rolls[i] = (packed >>> ((i % 2) * 16)) & 0xffff;
            }
            startCycle = cycle;
        }
        if (cycle - startCycle >= 55) target = null;
    }

    private BufferedImage loadSprite(int id) {
        SpritePixels[] sprites = client.getSprites(client.getIndexSprites(), id, 0);
        return sprites == null || sprites.length == 0 ? null : sprites[0].toBufferedImage();
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        if (target == null) return null;
        Point anchor = target.getCanvasTextLocation(graphics, "", target.getLogicalHeight() / 2);
        if (anchor == null) return null;
        if (blockSprite == null) blockSprite = loadSprite(BLOCK_SPRITE);
        if (damageSprite == null) damageSprite = loadSprite(DAMAGE_SPRITE);
        if (blockSprite == null || damageSprite == null) return null;
        Graphics2D splats = (Graphics2D) graphics.create();
        try {
            splats.setFont(FontManager.getRunescapeSmallFont());
            int columnWidth = Math.max(blockSprite.getWidth(), damageSprite.getWidth()) + 3;
            int rowHeight = Math.max(blockSprite.getHeight(), damageSprite.getHeight()) + 3;
            for (int i = 0; i < rolls.length; i++) {
                int x = anchor.getX() + (i % 3 - 1) * columnWidth + (i / 3) * columnWidth / 2;
                int y = anchor.getY() + (i / 3) * rowHeight;
                BufferedImage sprite = rolls[i] == 0 ? blockSprite : damageSprite;
                splats.drawImage(sprite, x - sprite.getWidth() / 2, y - sprite.getHeight() / 2, null);
                String damage = Integer.toString(rolls[i]);
                int textX = x - splats.getFontMetrics().stringWidth(damage) / 2;
                int baseline = y + (splats.getFontMetrics().getAscent() - splats.getFontMetrics().getDescent()) / 2;
                splats.setColor(Color.BLACK);
                splats.drawString(damage, textX + 1, baseline + 1);
                splats.setColor(Color.WHITE);
                splats.drawString(damage, textX, baseline);
            }
        } finally {
            splats.dispose();
        }
        return null;
    }
}
