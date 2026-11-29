# ServerLayer

ServerLayer lets a Minecraft server add features through one client mod. It checks the mod version before joining and lets Paper plugins show custom screens with text, buttons and textures. ServerLayer adds its own Disconnect button to the pause menu.

| Minecraft | Client | Server | Java |
| --- | --- | --- | --- |
| 26.2 | Fabric Loader 0.19.5+ and Fabric API for 26.2 | Paper 26.2, direct connection | 25 |

## Get started

1. Ask the server admin for the matching ServerLayer build.
2. Put the Fabric JAR and Fabric API in the client’s `mods` folder.
3. Put the Paper JAR in the server’s `plugins` folder and start Paper.
4. Connect as usual. Admins can run `/serverlayer status`.

## Build

Run `./gradlew build` with Java 25. On Windows, use `gradlew.bat build`. The two JARs are in `client-fabric/build/libs` and `server-paper/build/libs`.

See [the test server instructions](integration-tests/README.md) and [the development plan](documentation/roadmap.md). This is an early release. See the [UI package and API guide](documentation/ui.md). Scripts, custom blocks and additional UI components are planned.

## Camera effects

On Paper 26.2 with the matching Fabric mod, an operator can run
`/customeffect motionblur 5 3` to blur their view while turning for five seconds.
Duration can be 0.25–30 seconds and strength can be 1–5. The effect respects the
client's background blur setting when it is off.

The renderer is bundled with the mod. Installing this version requires starting
the client with the updated JAR once. Running the command again while connected
takes effect immediately.

## Server content and download consent

ServerLayer asks each player before it transfers a content package. The prompt
shows the download size and the in-game features the server requests. Players
can skip the download and keep playing. Changed content or permissions require
new consent after `/serverlayer reload`.

The configured server-side JAR container can be up to 400 MB (400,000,000 bytes).
Only supported UI data and referenced PNG and JPEG textures are read. The client receives the
validated UI data, capped at 128 KiB per screen package, rather than the source
JAR. Java code inside a content package is never loaded.

Paper plugins can open menus, update the HUD, and use the optional
`ServerLayerFeedback` service for titles, action bars, and preset sounds.
Set `features.feedback: true` to offer that permission. Camera effects and the
HUD also have their own switches under `features`.

## Music and particles

Set `features.music: true` or `features.particles: true` in the Paper config and
reload ServerLayer. Once a player accepts the revised offer, OPs can try
`/customeffect music`, `/customeffect stopmusic`, and `/customeffect particles`.
Paper plugins can use the `ServerLayerMedia` service to start or stop one music
track at a time and send short sparks, smoke, heart, or portal bursts.

Music respects Minecraft's Music volume. The Pause menu has a separate
ServerLayer mute button. Music stops on package reload, disconnect, or timeout.
For custom music, register a sound such as `serverlayer:music/boss` in an active
Minecraft resource pack. This API plays registered sounds and does not download
audio files or fetch audio URLs.

## Progress bars and countdowns

Use `UiBuilder.progress(bounds, value, track, fill)` for fractions from 0 to 1
and `UiBuilder.countdown(x, y, seconds, color)` for a local display timer.
A countdown starts when its menu opens and stops at zero. Gameplay timers
should remain authoritative on Paper.

An archive descriptor can use these rows (coordinates and progress value are
in thousandths, colors are ARGB hex):

```text
progress|265|660|310|25|625|FF1C232C|FF62D6A3
countdown|630|655|90|FFE3EBEF
```

The pause menu's ServerLayer options let players block custom menus, reduce
camera motion, and mute ServerLayer music. These choices stay on the client
and are remembered across server switches and Minecraft restarts. Press F9 to disconnect immediately
from a ServerLayer server. The keyboard shortcut can be changed in Controls.

Under ServerLayer options, **Server content** lists the currently active package
and its capabilities. **Withdraw permission** stops ServerLayer content for
that connection, even if the server reloads its package. Players can request
a fresh consent prompt from the same options page. Minecraft's own server features continue to work.

## HUD rows

`ServerLayerHud.show(player, text)` still updates the original status row.
Use `showRow(player, row, text, progress)` for up to five ordered rows per
player (indices 0–4). Use -1 for text only or 0–1000 to show a progress bar.
An empty string clears the row. HUD updates require the player's consent.
