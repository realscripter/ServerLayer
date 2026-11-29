# Menus and controls

[Developer Wiki](README.md)

A canvas holds a title and a list of layers. Build one with `UiBuilder`, then call `build()` to get a `UiScreen`. Use `UiRect` for size and position, `UiColor` for colors, `UiTheme` for palettes and `UiTexture` for pixels. Coordinates run from 0 to 1000 across the usable area. The client reserves the bottom strip for its controls. See the [layer reference](ui.md) for all components and limits.

| Builder methods | What they do |
| --- | --- |
| `panel`, `borderedPanel` | Draw a gradient background, optionally with a border |
| `label`, `textBlock`, `tooltip` | Draw a line, wrap text, or display text on hover |
| `image`, `sprite`, `itemPreview` | Show an image, animation or item |
| `progress`, `countdown` | Show a bar or a display timer. Builder progress is a fraction from 0 to 1 |
| `button`, `checkbox`, `choice` | Attach actions to interactive controls |
| `layer` | Insert a layer directly |

Use `UiRect.rows` or `columns` to divide an area. `UiLayouts.choices` creates a button list.

## Menu lifecycle

1. Wait for `ServerLayerReadyEvent` or check `ServerLayerUi.isReady`.
2. Call `open` to queue the menu. Use `openTracked` to get a handle for later changes.
3. `ServerLayerMenuOpenedEvent` reports that the client opened the menu. It includes its handle.
4. Call `updateLabel` or `updateProgress` with that handle and the original zero-based layer index. Live progress uses 0–1000.
5. Call `close` with the handle to close that specific menu. `ServerLayerMenuDismissedEvent` reports when a player explicitly closes the current menu. Use Paper’s quit event for disconnect cleanup.

A click gives Paper an action ID. Each selector option has a separate ID. A checkbox reports its action ID without sending a separate checked value. Keep state on Paper and check permissions, prices and eligibility before applying any gameplay action.
