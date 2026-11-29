# Paper API guide

[Developer Wiki](README.md)

Install matching Fabric and Paper builds for Minecraft 26.2. Use Java 25 and connect directly to Paper. The client needs Fabric API.

Build your own plugin against the release’s Developer API JAR as a **compile-only** dependency. Server owners install the ServerLayer Paper plugin alongside your plugin, and players install the matching Fabric mod. Declare `depend: [ServerLayer]` in your `plugin.yml`. Import types from `io.github.realscripter.serverlayer.api` and get services through Bukkit’s ServicesManager. Call the services on Paper’s main thread. Listen for `ServerLayerReadyEvent` before sending content to a player.

| API | Use it for |
| --- | --- |
| `ServerLayerUi` and `UiBuilder` | Build and open menus. Use `openTracked` for a handle, then update labels or progress bars and close the same menu. |
| `ServerLayerMenuOpenedEvent`, `ServerLayerMenuDismissedEvent` | Track when a player opens or dismisses a menu. Validate gameplay and permissions on Paper before acting on any client input. |
| `ServerLayerHud` | Show up to five live rows, with optional progress bars. |
| `ServerLayerFeedback` | Show titles and action bars, with optional presets for notification sounds. |
| `ServerLayerMedia` | Play or stop music, queue up to eight tracks, play short positional sounds and show particles. Custom tracks come from an active resource pack. |
| `PackItem`, `PackModel` | Create identifiable custom items, show resource-pack item models in menus and place visual displays in the world. Paper plugins handle collision, mining and interactions. |

## Enable features

Set the desired keys under `features` in `plugins/ServerLayer/config.yml`, then run `/serverlayer reload`. HUD and camera effects default to on. Feedback, music, particles and positional sound default to off. Players must accept the requested features.

The keys are `hud`, `camera-effects`, `feedback`, `music`, `particles` and `positional-sound`. Use `/customeffect` for the built-in operator effects and its usage hints.
