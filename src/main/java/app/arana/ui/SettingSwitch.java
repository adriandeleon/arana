package app.arana.ui;

import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleAttribute;
import javafx.scene.AccessibleRole;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;

import atlantafx.base.controls.ToggleSwitch;

/**
 * The on/off switch of a Settings row (KBD-18), after Editora's: AtlantaFX's {@link ToggleSwitch} reacts to a mouse
 * release only and reports the role {@code PARENT}, so it could be tabbed to but never flipped, and a screen reader
 * heard a group. This one takes focus, toggles on Space and Enter, reports {@code TOGGLE_BUTTON} with its state, and
 * toggles through the accessibility API's FIRE.
 */
final class SettingSwitch extends ToggleSwitch {

    SettingSwitch() {
        setAccessibleRole(AccessibleRole.TOGGLE_BUTTON);
        setFocusTraversable(true);
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (isToggleKey(e.getCode(), e.isShortcutDown() || e.isAltDown() || e.isControlDown() || e.isMetaDown())) {
                toggle();
                e.consume();
            }
        });
        selectedProperty().addListener((o, was, now) -> notifyAccessibleAttributeChanged(AccessibleAttribute.SELECTED));
    }

    /** Whether a key press flips the switch: Space or Enter, with no modifier. Pure. */
    static boolean isToggleKey(KeyCode code, boolean modified) {
        return !modified && (code == KeyCode.SPACE || code == KeyCode.ENTER);
    }

    private void toggle() {
        if (!isDisabled()) {
            setSelected(!isSelected());
        }
    }

    @Override
    public Object queryAccessibleAttribute(AccessibleAttribute attribute, Object... parameters) {
        if (attribute == AccessibleAttribute.SELECTED) {
            return isSelected();
        }
        return super.queryAccessibleAttribute(attribute, parameters);
    }

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        if (action == AccessibleAction.FIRE) {
            toggle();
        } else {
            super.executeAccessibleAction(action, parameters);
        }
    }
}
