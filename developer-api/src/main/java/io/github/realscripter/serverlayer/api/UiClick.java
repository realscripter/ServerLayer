package io.github.realscripter.serverlayer.api;

import java.util.UUID;

/** A validated button request. Business rules and permissions remain the plugin's responsibility. */
public record UiClick(UUID player, int buttonId) {}
