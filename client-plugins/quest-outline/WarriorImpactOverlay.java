package org.alter.runelite.quest;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.Perspective;
import net.runelite.api.Point;
import net.runelite.api.coords.LocalPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

final class WarriorImpactOverlay extends Overlay {
    private static final int IMPACT_VARP = 4643;
    private static final int DURATION = 30; // 30 client cycles, approximately 600 ms
    private static final int RING_SEGMENTS = 12;
    private final Client client;
    private final List<Impact> impacts = new ArrayList<>();
    private int marker;

    WarriorImpactOverlay(Client client) {
        this.client = client;
        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_SCENE);
    }

    void tick() {
        if (client.getGameState() != GameState.LOGGED_IN) {
            impacts.clear();
            if (client.getGameState() != GameState.LOADING) marker = 0;
            return;
        }
        int cycle = client.getGameCycle();
        int plane = client.getPlane();
        impacts.removeIf(impact -> cycle - impact.start >= DURATION || impact.plane != plane);
        int next = client.getVarpValue(IMPACT_VARP);
        if (next == marker) return;
        Palette palette = Palette.fromMarker(next >>> 24);
        if (palette == null) return;
        marker = next;
        int index = next & 0xFFFF;
        for (NPC npc : client.getNpcs()) {
            if (npc.getIndex() == index && npc.getLocalLocation() != null) {
                impacts.add(new Impact(npc.getLocalLocation(), plane, Math.max(50, npc.getLogicalHeight()), cycle, palette));
                break;
            }
        }
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        if (impacts.isEmpty()) return null;
        Graphics2D effect = (Graphics2D) graphics.create();
        try {
            effect.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            for (Impact impact : impacts) draw(effect, impact);
        } finally {
            effect.dispose();
        }
        return null;
    }

    private void draw(Graphics2D effect, Impact impact) {
        double progress = (client.getGameCycle() - impact.start) / (double) DURATION;
        if (progress < 0 || progress >= 1) return;
        double size = impact.height;
        Palette palette = impact.palette;
        double expansion = 1 - Math.pow(1 - progress, 2);
        double fade = Math.min(1, (1 - progress) / 0.55);
        double radius = size * (0.24 + 0.90 * expansion);
        double width = size * (0.095 - 0.055 * progress);
        ring(effect, impact, radius, width, fade * 0.85);

        // Rigid, two-tone shards: no additive blending or soft glow.
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6 + 0.23 + (i % 3 - 1) * 0.12;
            double life = 0.65 + 0.10 * (i % 4);
            if (progress >= life) continue;
            double t = progress / life;
            double shardFade = Math.min(1, (1 - t) / 0.30);
            double distance = size * (0.12 + t * (0.75 + 0.16 * (i % 3)));
            double x = Math.cos(angle) * distance;
            double y = Math.sin(angle) * distance;
            double z = size * Math.max(0.03, 0.48 + (0.95 + 0.14 * (i % 3)) * t - 1.45 * t * t);
            double w = size * (0.045 + 0.012 * (i % 3)) * (1 - 0.65 * t);
            double length = size * (0.22 + 0.04 * (i % 3)) * (1 - 0.65 * t);
            Point left = project(impact, x - Math.sin(angle) * w, y + Math.cos(angle) * w, z);
            Point right = project(impact, x + Math.sin(angle) * w, y - Math.cos(angle) * w, z);
            Point base = project(impact, x - Math.cos(angle) * length * 0.35,
                y - Math.sin(angle) * length * 0.35, z - w);
            Point tip = project(impact, x + Math.cos(angle) * length,
                y + Math.sin(angle) * length, z + length * (0.4 + 0.2 * (i % 3)));
            fill(effect, i % 3 == 0 ? palette.accent : palette.primary, shardFade, left, right, tip);
            fill(effect, i % 3 == 0 ? palette.flash : palette.shadow, shardFade, left, base, tip);
        }

        // Camera-facing, eight-point impact star; stays readable at any yaw.
        if (progress < 0.34) {
            double flash = 1 - progress / 0.34;
            double peak = 0.72 + 0.28 * Math.min(1, progress / 0.07);
            Point center = project(impact, 0, 0, size * 0.60);
            Point top = project(impact, 0, 0, size * 1.60);
            if (center != null && top != null) {
                double pixels = Math.hypot(top.getX() - center.getX(), top.getY() - center.getY());
                double r = Math.max(5, pixels * 0.64 * peak * (0.65 + 0.35 * flash));
                boolean cross = palette == Palette.PRIEST;
                screenStar(effect, center, r, palette.flash, flash, cross);
                screenStar(effect, center, r * 0.67, palette.core, flash, cross);
            }
        }
    }

    private void ring(Graphics2D effect, Impact impact, double radius, double width, double opacity) {
        for (int i = 0; i < RING_SEGMENTS; i++) {
            double step = 2 * Math.PI / RING_SEGMENTS;
            double from = (i + 0.09) * step;
            double to = (i + 0.91) * step;
            fill(effect, i % 3 == 0 ? impact.palette.accent : impact.palette.primary, opacity,
                onGround(impact, from, radius - width), onGround(impact, from, radius + width),
                onGround(impact, to, radius + width), onGround(impact, to, radius - width));
            fill(effect, impact.palette.shadow, opacity * 0.85,
                onGround(impact, from, radius + width * 0.45), onGround(impact, from, radius + width),
                onGround(impact, to, radius + width), onGround(impact, to, radius + width * 0.45));
        }
    }

    private Point onGround(Impact impact, double angle, double radius) {
        return project(impact, Math.cos(angle) * radius, Math.sin(angle) * radius, 2);
    }

    private static void screenStar(Graphics2D effect, Point center, double radius, Color color, double opacity, boolean cross) {
        Path2D shape = new Path2D.Double();
        for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI / 8 - Math.PI / 2;
            double length = radius * (i % 4 == 0 ? 1 : i % 2 == 0 && !cross ? 0.72 : 0.22);
            double x = center.getX() + Math.cos(angle) * length;
            double y = center.getY() + Math.sin(angle) * length;
            if (i == 0) shape.moveTo(x, y); else shape.lineTo(x, y);
        }
        shape.closePath();
        effect.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), (int) (255 * opacity)));
        effect.fill(shape);
    }

    private Point project(Impact impact, double x, double y, double height) {
        LocalPoint point = new LocalPoint(impact.origin.getX() + (int) Math.round(x),
            impact.origin.getY() + (int) Math.round(y), impact.origin.getWorldView());
        return Perspective.localToCanvas(client, point, impact.plane, (int) Math.round(height));
    }

    private static void fill(Graphics2D effect, Color color, double opacity, Point... points) {
        Path2D shape = new Path2D.Double();
        for (int i = 0; i < points.length; i++) {
            Point point = points[i];
            if (point == null) return;
            if (i == 0) shape.moveTo(point.getX(), point.getY());
            else shape.lineTo(point.getX(), point.getY());
        }
        shape.closePath();
        effect.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), (int) (255 * opacity)));
        effect.fill(shape);
    }

    private static final class Impact {
        private final LocalPoint origin;
        private final int plane;
        private final int height;
        private final int start;
        private final Palette palette;

        private Impact(LocalPoint origin, int plane, int height, int start, Palette palette) {
            this.origin = origin;
            this.plane = plane;
            this.height = height;
            this.start = start;
            this.palette = palette;
        }
    }

    private enum Palette {
        WARRIOR(0xBE2714, 0xEF6A19, 0x7C1D11, 0xF4BA49, 0xFFEFB5),
        MAGE(0x3263CC, 0x69A8F5, 0x243883, 0x93CAFF, 0xE2F3FF),
        PRIEST(0xEAE7DB, 0xFFFFFF, 0xA8A49A, 0xF5E9CF, 0xFFFFFF);

        private final Color primary;
        private final Color accent;
        private final Color shadow;
        private final Color flash;
        private final Color core;

        Palette(int primary, int accent, int shadow, int flash, int core) {
            this.primary = new Color(primary);
            this.accent = new Color(accent);
            this.shadow = new Color(shadow);
            this.flash = new Color(flash);
            this.core = new Color(core);
        }

        private static Palette fromMarker(int marker) {
            switch (marker) {
                case 0x57: return WARRIOR;
                case 0x58: return MAGE;
                case 0x59: return PRIEST;
                default: return null;
            }
        }
    }
}
