package io.github.realscripter.serverlayer.api;

import java.util.Objects;

public record UiTheme(UiColor top, UiColor bottom, UiColor heading, UiColor text, UiColor accent) {
    public static final UiTheme OCEAN = new UiTheme(
        new UiColor(0xF0284254), new UiColor(0xF0132330), new UiColor(0xFF9BE1F5),
        new UiColor(0xFFF1F6F8), new UiColor(0xFF5DC7EA));

    public UiTheme {
        Objects.requireNonNull(top);
        Objects.requireNonNull(bottom);
        Objects.requireNonNull(heading);
        Objects.requireNonNull(text);
        Objects.requireNonNull(accent);
    }
}
