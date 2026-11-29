# Content JAR reference

[Developer Wiki](README.md)

A ServerLayer content JAR is a ZIP archive with a `.jar` extension. Put `serverlayer/ui.txt` (UTF-8) at that path inside the archive. Put any referenced images under `serverlayer/textures/`. Place the finished JAR in `plugins/ServerLayer/packs/`, set `ui.jar` to its filename in `plugins/ServerLayer/config.yml`, then run `/serverlayer reload`. Use `/serverlayer log` if it fails. A failed reload keeps the previous content active.

## What goes in ui.txt

Write one entry per line. Separate fields with `|`. Empty lines and lines beginning with `#` are ignored. Coordinates and sizes use **0–1000** across the drawable area. Colors are eight hexadecimal digits in **ARGB** order, without a leading hash.

| Entry and field order | What it adds |
| --- | --- |
| `title: text` | Menu title |
| `box: x, y, width, height, topColor, bottomColor` | Gradient rectangle |
| `panel: x, y, width, height, topColor, bottomColor, borderColor` | Gradient rectangle with a border |
| `text: x, y, color, text` | Single line |
| `paragraph: x, y, width, height, color, alignment, text` | Wrapped text. Alignment is left, center or right |
| `tooltip: x, y, width, height, text` | Hover text for an area |
| `image: x, y, width, height, filename` | PNG or JPEG image |
| `sprite: x, y, width, height, filename, frames, ticksPerFrame, loop` | Horizontal sprite sheet. Use 2–16 equal frames, 1–200 ticks per frame and true or false for looping |
| `item: x, y, width, height, itemId, optionalModelId` | Minecraft item icon with an optional model ID from an active resource pack |
| `progress: x, y, width, height, value, trackColor, fillColor` | Progress bar with value from 0 to 1000 |
| `countdown: x, y, seconds, color` | Display timer, up to 86,400 seconds, starting when the menu opens |
| `button: x, y, width, height, id, text` | Clickable button |
| `checkbox: x, y, width, id, text, selected` | Checkbox starting at true or false |
| `choice: x, y, width, height, selected, options` | Cycles through 2–8 options. Selected is zero-based. Each option uses `id:label`, separated with semicolons |

The table uses commas for readability. In the file, separate the entry name and each field with a pipe. Omit the final field for an item with no custom model. Action IDs are unique across the whole menu and range from 0 to 65,535. Content-JAR controls use the built-in click handler. Use the [Paper API](paper-api.md) to attach gameplay actions.

## Limits and assets

- Up to 128 layers and 24,000 decoded image pixels per menu. Each image is up to 128 × 128 pixels and 256 KiB. Image filenames use letters, digits, underscores or hyphens and end in `.png`, `.jpg` or `.jpeg`.
- The archive limit is 400 MB on Paper. The client receives up to 128 KiB of validated menu data after the player accepts. Java classes, scripts and embedded JARs are never executed.
- Item models and custom music go in a Minecraft resource pack. The content JAR references models by ID. Paper plugins can play music by sound ID through the media API.
- Set `ui.open-on-join` to true to open the menu automatically after the player accepts and loads the package.
