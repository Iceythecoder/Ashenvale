package org.alter.runelite.colorpicker;

import com.google.inject.Inject;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.Map;
import java.util.TreeMap;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JColorChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.InventoryID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.kit.KitType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.PluginPanel;

@PluginDescriptor(name = "Color Picker", description = "Choose custom colours for worn armour", enabledByDefault = true)
public final class ColorPickerPlugin extends Plugin {
    private static final String GROUP = "altercolorpicker";
    private static final KitType[] SLOTS = {
        KitType.HEAD, KitType.CAPE, KitType.AMULET, KitType.WEAPON, KitType.TORSO,
        KitType.SHIELD, KitType.LEGS, KitType.HANDS, KitType.BOOTS
    };

    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private ClientToolbar toolbar;
    @Inject private ConfigManager configurations;
    @Inject private ItemManager itemManager;
    private final WornColours wornColours = new WornColours();
    private NavigationButton navigation;
    private PluginPanel panel;
    private JPanel contents;
    private Object lastAppearance;
    private final Map<KitType, Integer> lastItems = new EnumMap<>(KitType.class);
    private final Map<KitType, Integer> lastRenderedItems = new EnumMap<>(KitType.class);
    private KitType selected;
    private final Map<Integer, Integer> draft = new TreeMap<>();

    @Override
    protected void startUp() {
        panel = new PluginPanel() {};
        contents = new JPanel();
        contents.setLayout(new BoxLayout(contents, BoxLayout.Y_AXIS));
        contents.add(new JLabel("Wear a piece of equipment to edit it."));
        panel.add(contents);
        BufferedImage icon = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = icon.createGraphics();
        graphics.setColor(Color.RED);
        graphics.fillOval(1, 1, 8, 8);
        graphics.setColor(Color.CYAN);
        graphics.fillOval(7, 1, 8, 8);
        graphics.setColor(Color.YELLOW);
        graphics.fillOval(4, 7, 8, 8);
        graphics.dispose();
        navigation = NavigationButton.builder().tooltip("Color Picker").icon(icon).panel(panel).build();
        toolbar.addNavigation(navigation);
        clientThread.invoke(() -> scanEquipment(true));
    }

    @Override
    protected void shutDown() {
        toolbar.removeNavigation(navigation);
        clientThread.invoke(() -> {
            wornColours.restore();
            lastAppearance = null;
            lastItems.clear();
            lastRenderedItems.clear();
            selected = null;
            draft.clear();
        });
    }

    @Subscribe
    public void onGameTick(GameTick event) {
        scanEquipment(false);
    }

    @Subscribe
    public void onItemContainerChanged(ItemContainerChanged event) {
        if (event.getContainerId() == InventoryID.EQUIPMENT.getId()) {
            clientThread.invokeLater(() -> scanEquipment(false));
        }
    }

    private void scanEquipment(boolean refreshList) {
        Player player = client.getLocalPlayer();
        Object appearance = player == null ? null : player.getPlayerComposition();
        ItemContainer equipped = player == null ? null : client.getItemContainer(InventoryID.EQUIPMENT);
        Map<KitType, Integer> items = new EnumMap<>(KitType.class);
        Map<KitType, Integer> renderedItems = new EnumMap<>(KitType.class);
        if (player != null) {
            for (KitType slot : SLOTS) {
                Item item = equipped == null ? null : equipped.getItem(slot.getIndex());
                int id = equipped != null ? (item == null ? -1 : item.getId()) :
                    (appearance == null ? -1 : player.getPlayerComposition().getEquipmentId(slot));
                if (id >= 0) items.put(slot, id);
                if (id >= 0 && isWearing(player, slot, id)) renderedItems.put(slot, id);
            }
        }
        if (appearance == lastAppearance && items.equals(lastItems) &&
            renderedItems.equals(lastRenderedItems) && !wornColours.replaced(player)) {
            if (refreshList) showItems(null);
            return;
        }
        wornColours.restore();
        lastAppearance = appearance;
        lastItems.clear();
        lastItems.putAll(items);
        lastRenderedItems.clear();
        lastRenderedItems.putAll(renderedItems);
        selected = null;
        draft.clear();
        if (player != null) {
            renderedItems.forEach((slot, id) -> apply(player, slot, saved(player, id)));
        }
        showItems(null);
    }

    private void showItems(String message) {
        Map<KitType, Integer> items = new EnumMap<>(lastItems);
        Map<KitType, String> labels = new EnumMap<>(KitType.class);
        Map<KitType, net.runelite.client.util.AsyncBufferedImage> icons = new EnumMap<>(KitType.class);
        items.forEach((slot, id) -> {
            labels.put(slot, client.getItemDefinition(id).getName());
            icons.put(slot, itemManager.getImage(id));
        });
        SwingUtilities.invokeLater(() -> {
            contents.removeAll();
            contents.add(new JLabel(message != null ? message :
                items.isEmpty() ? "No worn equipment found" : "Choose worn equipment"));
            labels.forEach((slot, name) -> {
                JButton row = button(name, () -> clientThread.invoke(() -> edit(slot, items.get(slot))));
                row.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
                var icon = icons.get(slot);
                if (icon != null) icon.addTo(row);
            });
            button("Refresh equipment", () -> clientThread.invoke(() -> scanEquipment(true)));
            refresh();
        });
    }

    private void edit(KitType slot, int id) {
        Player player = client.getLocalPlayer();
        if (!isWearing(player, slot, id)) {
            showItems("Equipment appearance is still updating.");
            return;
        }
        if (selected != null && lastItems.containsKey(selected)) {
            apply(player, selected, saved(player, lastItems.get(selected)));
        }
        selected = slot;
        draft.clear();
        draft.putAll(saved(player, id));
        WornColours.Palette palette;
        try {
            palette = wornColours.palette(client.getItemDefinition(id), player.getPlayerComposition());
        } catch (ReflectiveOperationException | RuntimeException failure) {
            showItems("This client could not load that armour model.");
            return;
        }
        Map<Integer, Integer> colours = new TreeMap<>(draft);
        String title = client.getItemDefinition(id).getName();
        SwingUtilities.invokeLater(() -> {
            contents.removeAll();
            contents.add(new JLabel(title));
            for (int source : palette.visibleColours()) {
                JButton swatch = button(String.format("Colour #%04X", source), () -> {});
                swatch.setIcon(swatchIcon(displayColour(colours.getOrDefault(source, source))));
                swatch.addActionListener(event -> {
                    Color choice = JColorChooser.showDialog(panel, "Choose armour colour",
                        displayColour(colours.getOrDefault(source, source)));
                    if (choice == null) return;
                    int target = packedColour(choice);
                    colours.put(source, target);
                    swatch.setIcon(swatchIcon(displayColour(target)));
                    change(slot, id, () -> draft.put(source, target));
                });
            }
            if (palette.visibleColours().isEmpty()) contents.add(new JLabel("No solid model colours"));
            button("Save", () -> change(slot, id, () -> configurations.setConfiguration(GROUP, key(player, id), encode(draft))));
            button("Reset", () -> change(slot, id, () -> {
                draft.clear();
                configurations.unsetConfiguration(GROUP, key(player, id));
                edit(slot, id);
            }));
            button("Back", () -> change(slot, id, () -> {
                draft.clear();
                draft.putAll(saved(player, id));
                selected = null;
                showItems(null);
            }));
            refresh();
        });
    }

    private void change(KitType slot, int id, Runnable update) {
        clientThread.invoke(() -> {
            Player player = client.getLocalPlayer();
            if (slot != selected || !isWearing(player, slot, id)) return;
            update.run();
            apply(player, slot, draft);
        });
    }

    private boolean isWearing(Player player, KitType slot, int id) {
        return player != null && player.getPlayerComposition() != null
            && player.getPlayerComposition().getTransformedNpcId() == -1
            && player.getPlayerComposition().getEquipmentId(slot) == id;
    }

    private void apply(Player player, KitType slot, Map<Integer, Integer> colours) {
        try {
            wornColours.apply(player.getPlayerComposition(), slot, client, colours);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            showItems("Armour recolouring is unavailable on this client.");
        }
    }

    private Map<Integer, Integer> saved(Player player, int item) {
        Map<Integer, Integer> results = new TreeMap<>();
        String data = configurations.getConfiguration(GROUP, key(player, item));
        if (data == null) return results;
        for (String pair : data.split(",")) {
            if (!pair.matches("[0-9a-f]{4}=[0-9a-f]{4}")) continue;
            results.put(Integer.parseInt(pair.substring(0, 4), 16), Integer.parseInt(pair.substring(5), 16));
        }
        return results;
    }

    private static String key(Player player, int item) {
        return player.getName().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "_") + "." + item;
    }

    private static String encode(Map<Integer, Integer> colours) {
        java.util.StringJoiner encoded = new java.util.StringJoiner(",");
        colours.forEach((source, target) -> encoded.add(String.format("%04x=%04x", source, target)));
        return encoded.toString();
    }

    private JButton button(String name, Runnable action) {
        JButton button = new JButton(name);
        button.setMaximumSize(new Dimension(Integer.MAX_VALUE, button.getPreferredSize().height));
        button.addActionListener(event -> action.run());
        contents.add(button);
        return button;
    }

    private void refresh() {
        contents.revalidate();
        contents.repaint();
    }

    private static Icon swatchIcon(Color colour) {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(colour);
        graphics.fillRect(0, 0, 16, 16);
        graphics.setColor(Color.GRAY);
        graphics.drawRect(0, 0, 15, 15);
        graphics.dispose();
        return new javax.swing.ImageIcon(image);
    }

    static int packedColour(Color rgb) {
        double r = rgb.getRed() / 255.0, g = rgb.getGreen() / 255.0, b = rgb.getBlue() / 255.0;
        double max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        double light = (max + min) / 2, delta = max - min;
        double saturation = delta == 0 ? 0 : delta / (1 - Math.abs(2 * light - 1));
        double hue = delta == 0 ? 0 : (max == r ? (g - b) / delta :
            max == g ? 2 + (b - r) / delta : 4 + (r - g) / delta) / 6;
        return ((int) ((hue + 1) * 64) & 63) << 10 | Math.min(7, (int) (saturation * 8)) << 7
            | Math.min(126, (int) (light * 128));
    }

    private static Color displayColour(int packed) {
        float hue = (packed >> 10 & 63) / 64f;
        float saturation = (packed >> 7 & 7) / 8f;
        float light = (packed & 127) / 127f;
        float value = light + saturation * Math.min(light, 1 - light);
        return Color.getHSBColor(hue, value == 0 ? 0 : 2 * (1 - light / value), value);
    }
}
