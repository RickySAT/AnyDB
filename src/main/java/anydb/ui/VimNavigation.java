package anydb.ui;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JTabbedPane;
import java.awt.KeyboardFocusManager;

import javax.swing.text.JTextComponent;
import java.awt.Component;
import java.awt.Container;
import java.awt.KeyEventDispatcher;
import java.awt.event.ContainerAdapter;
import java.awt.event.ContainerEvent;
import java.awt.event.ContainerListener;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.IdentityHashMap;
import java.util.Map;

public final class VimNavigation implements KeyEventDispatcher, AutoCloseable {
    private final JFrame frame;
    private final JTabbedPane tabs;
    private final JLabel status;
    private final Map<JTextComponent, Boolean> originallyEditable = new IdentityHashMap<>();
    private final Map<Container, Boolean> observedContainers = new IdentityHashMap<>();
    private final ContainerListener containerListener = new ContainerAdapter() {
        @Override
        public void componentAdded(ContainerEvent event) {
            registerTextComponents(event.getChild());
            Component focusOwner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
            applyTextEditability(insertMode && focusOwner instanceof JTextComponent
                    ? (JTextComponent) focusOwner : null);
        }

        @Override
        public void componentRemoved(ContainerEvent event) {
            unregisterTextComponents(event.getChild());
        }
    };
    private boolean insertMode;

    public VimNavigation(JFrame frame, JTabbedPane tabs, JLabel status) {
        this.frame = frame;
        this.tabs = tabs;
        this.status = status;
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(this);
        applyNormalMode();
        showMode();
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                close();
            }
        });
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getID() != KeyEvent.KEY_PRESSED || !frame.isActive()
                || event.isAltDown() || event.isControlDown() || event.isMetaDown()) {
            return false;
        }

        Component focusOwner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        if (insertMode) {
            if (event.getKeyCode() == KeyEvent.VK_ESCAPE) {
                if (focusOwner instanceof JComboBox && ((JComboBox<?>) focusOwner).isPopupVisible()) {
                    ((JComboBox<?>) focusOwner).hidePopup();
                    event.consume();
                    return true;
                }
                insertMode = false;
                applyNormalMode();
                showMode();
                event.consume();
                return true;
            }
            return false;
        }

        switch (event.getKeyCode()) {
            case KeyEvent.VK_J:
                if (focusOwner instanceof JComboBox && ((JComboBox<?>) focusOwner).isPopupVisible()) {
                    JComboBox<?> combo = (JComboBox<?>) focusOwner;
                    combo.setSelectedIndex(Math.min(combo.getItemCount() - 1, combo.getSelectedIndex() + 1));
                } else {
                    KeyboardFocusManager.getCurrentKeyboardFocusManager().focusNextComponent();
                }
                event.consume();
                return true;
            case KeyEvent.VK_K:
                if (focusOwner instanceof JComboBox && ((JComboBox<?>) focusOwner).isPopupVisible()) {
                    JComboBox<?> combo = (JComboBox<?>) focusOwner;
                    combo.setSelectedIndex(Math.max(0, combo.getSelectedIndex() - 1));
                } else {
                    KeyboardFocusManager.getCurrentKeyboardFocusManager().focusPreviousComponent();
                }
                event.consume();
                return true;
            case KeyEvent.VK_H:
                changeTab(-1);
                event.consume();
                return true;
            case KeyEvent.VK_L:
                changeTab(1);
                event.consume();
                return true;
            case KeyEvent.VK_I:
                enterInsertMode(focusOwner);
                event.consume();
                return true;
            case KeyEvent.VK_ENTER:
                activate(focusOwner);
                event.consume();
                return true;
            case KeyEvent.VK_SLASH:
                if (event.isShiftDown()) {
                    showHelp();
                    event.consume();
                    return true;
                }
                return false;
            default:
                return false;
        }
    }

    private void enterInsertMode(Component focusOwner) {
        if (!(focusOwner instanceof JTextComponent)) {
            return;
        }
        JTextComponent text = (JTextComponent) focusOwner;
        registerTextComponents(frame);
        if (!Boolean.TRUE.equals(originallyEditable.get(text))) {
            return;
        }
        insertMode = true;
        applyTextEditability(text);
        showMode();
    }

    private void activate(Component focusOwner) {
        if (focusOwner instanceof JButton) {
            ((JButton) focusOwner).doClick();
        } else if (focusOwner instanceof JCheckBox) {
            ((JCheckBox) focusOwner).doClick();
        } else if (focusOwner instanceof JComboBox) {
            JComboBox<?> combo = (JComboBox<?>) focusOwner;
            if (combo.isPopupVisible()) {
                combo.hidePopup();
            } else {
                combo.showPopup();
            }
        } else if (focusOwner instanceof JTextComponent) {
            enterInsertMode(focusOwner);
        }
    }

    private void changeTab(int direction) {
        int count = tabs.getTabCount();
        if (count == 0) {
            return;
        }
        int next = (tabs.getSelectedIndex() + direction + count) % count;
        tabs.setSelectedIndex(next);
    }

    private void registerTextComponents(Component component) {
        if (component instanceof JTextComponent) {
            JTextComponent text = (JTextComponent) component;
            if (!originallyEditable.containsKey(text)) {
                originallyEditable.put(text, text.isEditable());
                if (!insertMode) {
                    text.setEditable(false);
                }
            }
        }
        if (component instanceof Container) {
            Container container = (Container) component;
            if (!observedContainers.containsKey(container)) {
                observedContainers.put(container, Boolean.TRUE);
                container.addContainerListener(containerListener);
            }
            for (Component child : container.getComponents()) {
                registerTextComponents(child);
            }
        }
    }

    private void unregisterTextComponents(Component component) {
        if (component instanceof JTextComponent) {
            originallyEditable.remove((JTextComponent) component);
        }
        if (component instanceof Container) {
            Container container = (Container) component;
            if (observedContainers.remove(container) != null) {
                container.removeContainerListener(containerListener);
            }
            for (Component child : container.getComponents()) {
                unregisterTextComponents(child);
            }
        }
    }

    private void applyNormalMode() {
        registerTextComponents(frame);
        applyTextEditability(null);
    }

    private void applyTextEditability(JTextComponent activeEditor) {
        for (Map.Entry<JTextComponent, Boolean> entry : originallyEditable.entrySet()) {
            JTextComponent text = entry.getKey();
            boolean editable = insertMode && text == activeEditor && Boolean.TRUE.equals(entry.getValue());
            text.setEditable(editable);
        }
    }

    private void showMode() {
        String mode = insertMode ? "INSERT" : "NORMAL";
        status.setText(mode + "  |  j/k: focus  h/l: tab  i or Enter: edit/activate  Esc: normal  ?: help");
    }

    private void showHelp() {
        javax.swing.JOptionPane.showMessageDialog(frame,
                "NORMAL mode\n"
                        + "  j / k   Move focus forward / backward\n"
                        + "  h / l   Previous / next tab\n"
                        + "  i       Edit the focused text field\n"
                        + "  Enter   Edit a field or activate a control\n"
                        + "  Esc     Return to NORMAL mode\n\n"
                        + "In INSERT mode, typing is passed to the focused control.",
                "Vim key bindings", javax.swing.JOptionPane.INFORMATION_MESSAGE);
    }

    @Override
    public void close() {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(this);
    }
}
