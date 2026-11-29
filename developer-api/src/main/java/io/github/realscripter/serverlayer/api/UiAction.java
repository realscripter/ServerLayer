package io.github.realscripter.serverlayer.api;

@FunctionalInterface
public interface UiAction {
    void onClick(UiClick click);
}
