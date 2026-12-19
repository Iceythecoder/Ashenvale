package org.alter.runelite.quest;

import java.awt.GridLayout;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.InventoryID;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.Player;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetInfo;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.input.KeyListener;
import org.alter.runelite.quest.AbilityCooldownBar.Ability;

final class AbilityHotkeys implements KeyListener {
    private static final String CONFIG_GROUP = "alterabilityhotkeys";
    private static final int ACTIVATE_OPTION = 2;
    private final Client client;
    private final ClientThread clientThread;
    private final ConfigManager config;
    private volatile Profile profile;

    private static final class Profile {
        final String account;
        final Map<Ability, String> bindings = new ConcurrentHashMap<>();
        final Set<Integer> held = ConcurrentHashMap.newKeySet();

        Profile(String account) {
            this.account = account;
        }

        String configKey(Ability ability) {
            return account + "." + ability.name();
        }
    }

    AbilityHotkeys(Client client, ClientThread clientThread, ConfigManager config) {
        this.client = client;
        this.clientThread = clientThread;
        this.config = config;
    }

    void refreshAccount() {
        String account = currentAccount();
        Profile active = profile;
        if (account == null) {
            profile = null;
            return;
        }
        if (active != null && account.equals(active.account)) return;
        Profile next = new Profile(account);
        for (Ability ability : Ability.values()) {
            String saved = config.getConfiguration(CONFIG_GROUP, next.configKey(ability));
            if (saved != null && saved.matches("(Shift|Alt)-[A-Z0-9]") && !next.bindings.containsValue(saved)) {
                next.bindings.put(ability, saved);
            }
        }
        profile = next;
    }

    private String currentAccount() {
        if (client.getGameState() != GameState.LOGGED_IN) return null;
        Player player = client.getLocalPlayer();
        return accountKey(player == null ? null : player.getName());
    }

    static String accountKey(String name) {
        if (name == null || name.isBlank()) return null;
        return name.replace('\u00a0', ' ').trim().toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    String get(Ability ability) {
        Profile active = profile;
        return active == null ? null : active.bindings.get(ability);
    }

    static String combination(int keyCode, int modifiers) {
        if (modifiers != InputEvent.SHIFT_DOWN_MASK && modifiers != InputEvent.ALT_DOWN_MASK) return null;
        if (!(keyCode >= KeyEvent.VK_A && keyCode <= KeyEvent.VK_Z) &&
            !(keyCode >= KeyEvent.VK_0 && keyCode <= KeyEvent.VK_9)) return null;
        return (modifiers == InputEvent.SHIFT_DOWN_MASK ? "Shift-" : "Alt-") + (char) keyCode;
    }

    void choose(Ability ability) {
        Profile active = profile;
        if (active != null) SwingUtilities.invokeLater(() -> showPicker(active, ability));
    }

    private void showPicker(Profile active, Ability ability) {
        if (profile != active) return;
        String old = active.bindings.get(ability);
        JTextField capture = new JTextField(old == null ? "" : old, 14);
        capture.setEditable(false);
        JLabel feedback = new JLabel("Press Shift or Alt with a letter or number.");
        capture.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                String key = combination(event.getKeyCode(), event.getModifiersEx());
                if (key == null) return;
                capture.setText(key);
                feedback.setText("Press Save to assign " + key + ".");
                event.consume();
            }
        });
        JPanel content = new JPanel(new GridLayout(0, 1, 0, 6));
        content.add(feedback);
        content.add(capture);
        Object[] options = {"Save", "Clear hotkey", "Cancel"};
        JOptionPane picker = new JOptionPane(content, JOptionPane.PLAIN_MESSAGE, JOptionPane.DEFAULT_OPTION,
            null, options, options[0]);
        var dialog = picker.createDialog(client.getCanvas(), "Set hotkey — " + ability.label);
        SwingUtilities.invokeLater(capture::requestFocusInWindow);
        dialog.setVisible(true);
        dialog.dispose();
        if (profile != active) return;
        Object result = picker.getValue();
        if (options[1].equals(result)) {
            config.unsetConfiguration(CONFIG_GROUP, active.configKey(ability));
            active.bindings.remove(ability);
        } else if (options[0].equals(result) && !capture.getText().isEmpty()) {
            String key = capture.getText();
            for (Map.Entry<Ability, String> entry : active.bindings.entrySet()) {
                if (entry.getKey() != ability && entry.getValue().equals(key)) {
                    JOptionPane.showMessageDialog(client.getCanvas(),
                        key + " is assigned to " + entry.getKey().label + ". Clear that binding first.",
                        "Hotkey already assigned", JOptionPane.INFORMATION_MESSAGE);
                    return;
                }
            }
            config.setConfiguration(CONFIG_GROUP, active.configKey(ability), key);
            active.bindings.put(ability, key);
        }
    }

    @Override
    public void keyPressed(KeyEvent event) {
        String key = combination(event.getKeyCode(), event.getModifiersEx());
        Profile active = profile;
        if (key == null || active == null || client.getGameState() != GameState.LOGGED_IN) return;
        for (Map.Entry<Ability, String> entry : active.bindings.entrySet()) {
            if (!key.equals(entry.getValue())) continue;
            event.consume();
            if (active.held.add(event.getKeyCode())) {
                Ability ability = entry.getKey();
                clientThread.invoke(() -> {
                    if (profile == active && active.account.equals(currentAccount())) activate(client, ability);
                });
            }
            return;
        }
    }

    @Override
    public void keyTyped(KeyEvent event) {
        int key = Character.toUpperCase(event.getKeyChar());
        Profile active = profile;
        if (active != null && active.held.contains(key)) event.consume();
    }

    @Override
    public void keyReleased(KeyEvent event) {
        Profile active = profile;
        if (active != null && active.held.remove(event.getKeyCode())) event.consume();
    }

    @Override
    public void focusLost() {
        Profile active = profile;
        if (active != null) active.held.clear();
    }

    static void activate(Client client, Ability ability) {
        if (client.getGameState() != GameState.LOGGED_IN || client.isMenuOpen()) return;
        if (SigilCooldownOverlay.remainingSeconds(client, ability.itemId) > 0) return;
        ItemContainer inventory = client.getItemContainer(InventoryID.INVENTORY);
        if (inventory == null) return;
        int slot = inventory.find(ability.itemId);
        if (slot < 0) return;
        Widget widget = client.getWidget(WidgetInfo.INVENTORY);
        if (widget == null) return;
        Widget item = widget.getChild(slot);
        if (item == null || item.getItemId() != ability.itemId) return;
        client.menuAction(slot, widget.getId(), MenuAction.CC_OP, ACTIVATE_OPTION, ability.itemId, "Activate", ability.label);
    }
}
