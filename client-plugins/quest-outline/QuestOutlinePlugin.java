package org.alter.runelite.quest;

import com.google.inject.Inject;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;
import net.runelite.client.util.Text;

@PluginDescriptor(name = "Alter Quest Outlines", description = "Shows quest availability and objective progress on Alter")
public final class QuestOutlinePlugin extends Plugin {
    private static final String FANG_NAME = "Fang of the Dawn";
    @Inject private Client client;
    @Inject private OverlayManager overlayManager;
    @Inject private ModelOutlineRenderer outlines;
    private ObjectiveTrackerOverlay tracker;
    private RapidStrikeOverlay rapidStrike;
    private LumbridgeHighlightOverlay lumbridgeHighlight;
    private SigilCooldownOverlay sigilCooldown;
    private WarriorImpactOverlay warriorImpact;

    @Subscribe
    public void onClientTick(ClientTick event) {
        if (warriorImpact != null) warriorImpact.tick();
        if (rapidStrike != null) rapidStrike.tick();
    }


    @Subscribe
    public void onMenuEntryAdded(MenuEntryAdded event) {
        String target = event.getTarget();
        if (target != null && FANG_NAME.equals(Text.removeTags(target))) {
            event.getMenuEntry().setTarget("<col=66cc66>" + FANG_NAME + "</col>");
        }
    }

    private final Overlay overlay = new Overlay() {
        {
            setPosition(OverlayPosition.DYNAMIC);
            setLayer(OverlayLayer.ABOVE_SCENE);
        }

        @Override
        public Dimension render(Graphics2D graphics) {
            if (client.getGameState() != GameState.LOGGED_IN) return null;
            int marker = client.getVarpValue(4658);
            if ((marker & 0xFF000000) != 0x51000000) return null;

            int state = marker & 3;
            Color colour;
            if (state == 1) {
                colour = new Color(227, 186, 70, 185);
            } else if (state == 2) {
                colour = new Color(91, 190, 100, 185);
            } else {
                return null;
            }
            int index = (marker & 0x00FFFFFF) >>> 2;
            for (NPC npc : client.getNpcs()) {
                if (npc.getIndex() == index) {
                    outlines.drawOutline(npc, 2, colour, 1);
                    break;
                }
            }
            return null;
        }
    };

    @Override
    protected void startUp() {
        overlayManager.add(overlay);
        tracker = new ObjectiveTrackerOverlay(client, overlayManager);
        overlayManager.add(tracker);
        warriorImpact = new WarriorImpactOverlay(client);
        overlayManager.add(warriorImpact);
        rapidStrike = new RapidStrikeOverlay(client);
        overlayManager.add(rapidStrike);
        lumbridgeHighlight = new LumbridgeHighlightOverlay(client, outlines);
        overlayManager.add(lumbridgeHighlight);
        sigilCooldown = new SigilCooldownOverlay(client);
        overlayManager.add(sigilCooldown);
    }

    @Override
    protected void shutDown() {
        overlayManager.remove(overlay);
        overlayManager.remove(tracker);
        overlayManager.remove(rapidStrike);
        overlayManager.remove(lumbridgeHighlight);
        overlayManager.remove(sigilCooldown);
        overlayManager.remove(warriorImpact);
        warriorImpact = null;
        rapidStrike = null;
    }
}
