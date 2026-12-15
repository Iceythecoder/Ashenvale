package org.alter.runelite.quest;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.ProgressBarComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;
import net.runelite.client.util.Text;

final class ObjectiveTrackerOverlay extends OverlayPanel {
    private static final int OBJECTIVE_VARP = 4647;
    private static final int COUNTS_VARP = 4612;
    private static final int SECOND_OBJECTIVE_VARP = 4610;
    private static final int SECOND_COUNTS_VARP = 4606;
    private static final int MARKER = 0x52000000;
    private static final int DEFAULT_WIDTH = 129;

    private final Client client;
    private final OverlayManager overlayManager;

    ObjectiveTrackerOverlay(Client client, OverlayManager overlayManager) {
        this.client = client;
        this.overlayManager = overlayManager;
        setPosition(OverlayPosition.TOP_LEFT);
        // The RuneLite opponent panel uses priority 0.75 in this stack.
        setPriority(0.74f);
        panelComponent.setBorder(new Rectangle(2, 2, 2, 2));
        panelComponent.setGap(new Point(0, 2));
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        if (client.getGameState() != GameState.LOGGED_IN) return null;
        int width = opponentPanelWidth();
        ProgressBarComponent first = objectiveBar(OBJECTIVE_VARP, COUNTS_VARP, graphics, width);
        if (first == null) return null;

        panelComponent.setPreferredSize(new Dimension(width, 0));
        panelComponent.getChildren().add(TitleComponent.builder().text("Objective Tracker").build());
        panelComponent.getChildren().add(first);
        ProgressBarComponent second = objectiveBar(SECOND_OBJECTIVE_VARP, SECOND_COUNTS_VARP, graphics, width);
        if (second != null) panelComponent.getChildren().add(second);
        return super.render(graphics);
    }

    private ProgressBarComponent objectiveBar(int objectiveVarp, int countsVarp, Graphics2D graphics, int width) {
        int objective = client.getVarpValue(objectiveVarp);
        if ((objective & 0xFF000000) != MARKER) return null;

        int counts = client.getVarpValue(countsVarp);
        int required = counts >>> 16;
        int progress = counts & 0xFFFF;
        if (required == 0 || progress > required) return null;

        int kind = (objective >>> 16) & 0xFF;
        int targetId = objective & 0xFFFF;
        String name;
        String fallback;
        if (kind == 1) {
            name = client.getNpcDefinition(targetId).getName();
            fallback = "Kills";
        } else if (kind == 2) {
            name = client.getItemDefinition(targetId).getName();
            fallback = "Looted";
        } else {
            return null;
        }

        String count = ": " + progress + "/" + required;
        String label = (name == null ? fallback : Text.removeTags(name)) + count;
        if (graphics.getFontMetrics().stringWidth(label) > width - 8) label = fallback + count;

        ProgressBarComponent bar = new ProgressBarComponent();
        bar.setMaximum(required);
        bar.setValue(progress);
        bar.setLabelDisplayMode(ProgressBarComponent.LabelDisplayMode.TEXT_ONLY);
        bar.setCenterLabel(label);
        bar.setBackgroundColor(new Color(102, 15, 16, 230));
        bar.setForegroundColor(new Color(0, 146, 54, 230));
        return bar;
    }

    private int opponentPanelWidth() {
        int[] width = {DEFAULT_WIDTH};
        overlayManager.anyMatch(overlay -> {
            if (!overlay.getClass().getSimpleName().equals("OpponentInfoOverlay")) return false;
            if (overlay.getPosition() == OverlayPosition.TOP_LEFT && overlay.getBounds().width > 0) {
                width[0] = overlay.getBounds().width;
            }
            return true;
        });
        return width[0];
    }
}
