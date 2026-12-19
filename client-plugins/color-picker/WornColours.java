package org.alter.runelite.colorpicker;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import net.runelite.api.Client;
import net.runelite.api.ColorTextureOverride;
import net.runelite.api.ItemComposition;
import net.runelite.api.ModelData;
import net.runelite.api.Player;
import net.runelite.api.PlayerComposition;
import net.runelite.api.kit.KitType;

/** Adapter for the revision 228 RSProx injected client. */
final class WornColours {
    private final Map<ItemComposition, Palette> definitions = new IdentityHashMap<>();
    private final Map<KitType, ColorTextureOverride> originals = new EnumMap<>(KitType.class);
    private PlayerComposition appearance;
    private ColorTextureOverride[] overrides;

    static final class Palette {
        private final short[] originalSources;
        private final short[] originalTargets;
        private final short[] sources;
        private final short[] defaults;
        private final List<Integer> visible;

        Palette(short[] originalSources, short[] originalTargets, Map<Integer, Integer> colours, TreeSet<Integer> visible) {
            this.originalSources = originalSources;
            this.originalTargets = originalTargets;
            this.visible = new ArrayList<>(visible);
            sources = new short[colours.size()];
            defaults = new short[colours.size()];
            int index = 0;
            for (Map.Entry<Integer, Integer> colour : colours.entrySet()) {
                sources[index] = (short) colour.getKey().intValue();
                defaults[index++] = (short) colour.getValue().intValue();
            }
        }

        List<Integer> visibleColours() {
            return visible;
        }
    }

    Palette palette(ItemComposition item, PlayerComposition player) throws ReflectiveOperationException {
        Palette existing = definitions.get(item);
        if (existing != null) return existing;
        short[] originalSources = item.getColorToReplace();
        short[] originalTargets = item.getColorToReplaceWith();
        Map<Integer, Integer> raw = new java.util.LinkedHashMap<>();
        if (originalSources != null && originalTargets != null) {
            for (int i = 0; i < originalSources.length; i++) {
                raw.put(originalSources[i] & 65535, originalTargets[i] & 65535);
            }
        }
        TreeSet<Integer> visible = new TreeSet<>();
        Class<?> overrideType = overrideField(player).getType().getComponentType();
        var wornModel = item.getClass().getMethod("av", int.class, overrideType, int.class);
        try {
            item.setColorToReplace(null);
            item.setColorToReplaceWith(null);
            // Both variants use the same item definition. Include both palettes so switching does not drop saved colours.
            for (int gender = 0; gender <= 1; gender++) {
                ModelData model = (ModelData) wornModel.invoke(item, gender, null, 961251319);
                if (model == null) continue;
                short[] colours = model.getFaceColors();
                short[] textures = model.getFaceTextures();
                for (int face = 0; face < colours.length; face++) {
                    if (textures != null && textures[face] != -1) continue;
                    int source = colours[face] & 65535;
                    int effective = raw.computeIfAbsent(source, ignored -> source);
                    visible.add(effective);
                }
            }
        } finally {
            item.setColorToReplace(originalSources);
            item.setColorToReplaceWith(originalTargets);
        }
        return new Palette(originalSources, originalTargets, raw, visible);
    }

    void apply(PlayerComposition player, KitType slot, Client client, Map<Integer, Integer> colours)
        throws ReflectiveOperationException {
        if (player == null) return;
        int index = slot.getIndex();
        if (colours.isEmpty()) {
            if (appearance == player && overrides == player.getColorTextureOverrides() && originals.containsKey(slot)) {
                overrides[index] = originals.remove(slot);
                player.setHash();
            }
            return;
        }
        ItemComposition item = client.getItemDefinition(player.getEquipmentId(slot));
        Palette palette = palette(item, player);
        if (palette.visible.isEmpty()) return;
        Field overrideField = overrideField(player);
        Class<?> overrideType = overrideField.getType().getComponentType();
        ColorTextureOverride[] current = player.getColorTextureOverrides();
        if (current == null) {
            current = (ColorTextureOverride[]) Array.newInstance(overrideType, player.getEquipmentIds().length);
            overrideField.set(player, current);
        }
        appearance = player;
        overrides = current;
        if (!originals.containsKey(slot)) originals.put(slot, current[index]);
        ColorTextureOverride baseline = originals.get(slot);
        short[] defaults = palette.defaults.clone();
        short[] nativeColours = baseline == null ? null : baseline.getColorToReplaceWith();
        if (nativeColours != null && palette.originalSources != null && nativeColours.length == palette.originalSources.length) {
            System.arraycopy(nativeColours, 0, defaults, 0, nativeColours.length);
        }
        for (int i = 0; i < defaults.length; i++) {
            Integer target = colours.get(palette.defaults[i] & 65535);
            if (target != null) defaults[i] = (short) target.intValue();
        }
        ColorTextureOverride replacement = (ColorTextureOverride) overrideType.getConstructor(int.class).newInstance(item.getId());
        field(overrideType, "ad").set(replacement, defaults);
        if (baseline != null) field(overrideType, "an").set(replacement, baseline.getTextureToReplaceWith());
        if (!definitions.containsKey(item)) {
            definitions.put(item, palette);
            item.setColorToReplace(palette.sources);
            item.setColorToReplaceWith(palette.defaults);
        }
        current[index] = replacement;
        player.setHash();
    }

    boolean replaced(Player player) {
        return appearance != null && (player == null || appearance != player.getPlayerComposition()
            || appearance.getColorTextureOverrides() != overrides);
    }

    void restore() {
        if (appearance != null && appearance.getColorTextureOverrides() == overrides) {
            originals.forEach((slot, original) -> overrides[slot.getIndex()] = original);
            appearance.setHash();
        }
        definitions.forEach((item, palette) -> {
            item.setColorToReplace(palette.originalSources);
            item.setColorToReplaceWith(palette.originalTargets);
        });
        definitions.clear();
        originals.clear();
        appearance = null;
        overrides = null;
    }

    private static Field overrideField(PlayerComposition player) throws ReflectiveOperationException {
        return field(player.getClass(), "at");
    }

    private static Field field(Class<?> owner, String name) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
