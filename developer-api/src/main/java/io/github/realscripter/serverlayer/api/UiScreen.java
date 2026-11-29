package io.github.realscripter.serverlayer.api;

import java.util.Map;
import java.util.UUID;

/** An immutable screen definition with callbacks that run exclusively on Paper. */
public final class UiScreen {
    private final Ui canvas;
    private final Map<Integer, UiAction> actions;

    UiScreen(Ui canvas, Map<Integer, UiAction> actions) {
        this.canvas = canvas;
        this.actions = Map.copyOf(actions);
    }

    public Ui canvas() { return canvas; }

    void dispatch(UUID player, int buttonId) {
        UiAction action = actions.get(buttonId);
        if (action != null) action.onClick(new UiClick(player, buttonId));
    }
}
