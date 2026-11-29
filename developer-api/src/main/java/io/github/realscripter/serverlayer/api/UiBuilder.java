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

    public UiBuilder image(UiRect bounds, UiTexture texture) { return layer(texture.fit(bounds)); }

    public UiBuilder button(UiRect r, int id, String text, UiAction action) {
        Objects.requireNonNull(action);
        if (actions.containsKey(id)) throw new IllegalArgumentException("Duplicate button " + id);
        layer(new Ui.Button(r.x(), r.y(), r.width(), r.height(), id, text));
        actions.put(id, action);
        return this;
    }

    public UiBuilder progress(UiRect r, double value, UiColor track, UiColor fill) {
        if (!Double.isFinite(value) || value < 0 || value > 1 || layers.size() > 126)
            throw new IllegalArgumentException("Invalid progress value or layer limit");
        panel(r, track, track);
        int visible = (int) Math.round(r.width() * value);
        if (visible > 0) panel(new UiRect(r.x(), r.y(), visible, r.height()), fill, fill);
        return this;
    }

    public UiScreen build() { return new UiScreen(new Ui(title, layers), actions); }
}
