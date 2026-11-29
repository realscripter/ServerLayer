package io.github.realscripter.serverlayer.api;

import java.util.List;

/** Prebuilt layouts that still use the same restricted canvas model. */
public final class UiLayouts {
    private UiLayouts() {}

    public record Choice(int id, String caption, UiAction action) {}

    public static UiScreen choices(String title, UiTheme theme, List<Choice> choices) {
        if (choices.isEmpty() || choices.size() > 6) throw new IllegalArgumentException("Use one to six choices");
        var screen = UiBuilder.screen(title)
            .panel(new UiRect(160, 100, 680, 800), theme.top(), theme.bottom())
            .label(210, 155, title, theme.heading());
        var slots = new UiRect(210, 260, 580, 560).rows(choices.size(), 22);
        for (int index = 0; index < choices.size(); index++) {
            Choice choice = choices.get(index);
            screen.button(slots.get(index), choice.id(), choice.caption(), choice.action());
        }
        return screen.build();
    }
}
