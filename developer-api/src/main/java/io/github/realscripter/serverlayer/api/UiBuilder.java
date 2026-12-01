package io.github.realscripter.serverlayer.api;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Objects;

public final class UiBuilder {
    private final String title;
    private final ArrayList<Ui.Layer> layers = new ArrayList<>();
    private final HashMap<Integer, UiAction> actions = new HashMap<>();

    private UiBuilder(String title) { this.title = Objects.requireNonNull(title); }

    public static UiBuilder screen(String title) { return new UiBuilder(title); }

    public UiBuilder layer(Ui.Layer layer) {
        if (layers.size() >= 128) throw new IllegalArgumentException("At most 128 layers");
        layers.add(Objects.requireNonNull(layer));
        return this;
    }

    public UiBuilder panel(UiRect r, UiColor top, UiColor bottom) {
        return layer(new Ui.Box(r.x(), r.y(), r.width(), r.height(), top.argb(), bottom.argb()));
    }

    public UiBuilder label(int x, int y, String text, UiColor color) {
        return layer(new Ui.Label(x, y, color.argb(), text));
    }

    public UiBuilder textBlock(UiRect r, String text, UiColor color, Ui.Align align) {
        return layer(new Ui.TextBlock(r.x(), r.y(), r.width(), r.height(), color.argb(), align, text));
    }

    public UiBuilder tooltip(UiRect r, String text) {
        return layer(new Ui.Tooltip(r.x(), r.y(), r.width(), r.height(), text));
    }

    public UiBuilder roundedPanel(UiRect r, UiColor top, UiColor bottom, UiColor border,
                                  int radius, int borderWidth, boolean replaceBackground) {
        return layer(new Ui.RoundedPanel(r.x(), r.y(), r.width(), r.height(),
            top.argb(), bottom.argb(), border.argb(), radius, borderWidth, replaceBackground));
    }

    public UiBuilder borderedPanel(UiRect r, UiColor top, UiColor bottom, UiColor border) {
        return layer(new Ui.Panel(r.x(), r.y(), r.width(), r.height(), top.argb(), bottom.argb(), border.argb()));
    }

    public UiBuilder sprite(UiRect r, UiTexture texture, int frames, int ticksPerFrame, boolean loop) {
        return layer(new Ui.Sprite(texture.fit(r), frames, ticksPerFrame, loop));
    }

    public UiBuilder choice(UiRect r, java.util.List<Ui.Option> options, int selected, UiAction action) {
        Objects.requireNonNull(action);
        var choice = new Ui.Choice(r.x(), r.y(), r.width(), r.height(), options, selected);
        var ids = new java.util.HashSet<Integer>();
        for (Ui.Option option : choice.options())
            if (!ids.add(option.id()) || actions.containsKey(option.id())) throw new IllegalArgumentException("Duplicate option ID");
        layer(choice);
        ids.forEach(id -> actions.put(id, action));
        return this;
    }

    public UiBuilder itemPreview(UiRect bounds, String itemId) {
        return layer(new Ui.ItemPreview(bounds.x(), bounds.y(), bounds.width(), bounds.height(), itemId));
    }

    public UiBuilder image(UiRect bounds, UiTexture texture) { return layer(texture.fit(bounds)); }

    public UiBuilder button(UiRect r, int id, String text, UiAction action) {
        Objects.requireNonNull(action);
        if (actions.containsKey(id)) throw new IllegalArgumentException("Duplicate button " + id);
        layer(new Ui.Button(r.x(), r.y(), r.width(), r.height(), id, text));
        actions.put(id, action);
        return this;
    }

    public UiBuilder checkbox(int x, int y, int width, int id, String text, boolean selected, UiAction action) {
        Objects.requireNonNull(action);
        if (actions.containsKey(id)) throw new IllegalArgumentException("Duplicate control " + id);
        layer(new Ui.Checkbox(x, y, width, id, text, selected));
        actions.put(id, action);
        return this;
    }

    public UiBuilder progress(UiRect r, double value, UiColor track, UiColor fill) {
        if (!Double.isFinite(value) || value < 0 || value > 1)
            throw new IllegalArgumentException("Invalid progress value");
        return layer(new Ui.Progress(r.x(), r.y(), r.width(), r.height(), (int) Math.round(value * 1000),
            track.argb(), fill.argb()));
    }

    public UiBuilder countdown(int x, int y, int seconds, UiColor color) {
        return layer(new Ui.Countdown(x, y, color.argb(), seconds));
    }

    public UiScreen build() { return new UiScreen(new Ui(title, layers), actions); }
}
