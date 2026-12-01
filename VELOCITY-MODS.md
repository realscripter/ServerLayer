# Velocity network mods

Install ServerLayer once on Velocity. The proxy advertises one approved mod package for the network. Backends do not need a copy of the package. Individual backend plugins can integrate with the network mod to provide server-specific gameplay data.

## Connection lifecycle

- Negotiate the network package before entering the first world. Present the package identity, content digest and requested permissions. Bind approval to the proxy identity, digest and permissions.
- Keep one runtime instance for the lifetime of the proxy connection. Treat backend transfers as world changes within that session. Suspend world-bound callbacks, release objects from the old world and resume against the new world. Keep network-wide HUD and mod state.
- Close the runtime on proxy disconnect or consent withdrawal. Cancel queued work and release every client object owned by the runtime. Ignore updates addressed to a closed session or previous backend generation.
- Negotiate separately when connecting to another proxy. Approvals and running state belong to the network that offered them.

## Developer API

The mod contains developer-written code in a restricted runtime. Give it building blocks that can be composed into arbitrary UI and effects within the granted permissions.

| Area | API scope |
| --- | --- |
| Screen drawing | Text, images, shapes, clipping, transforms, layering, animation and layout |
| UI and input | Buttons, menus, focus, pointer events and scoped key bindings |
| HUD | Persistent overlays, status displays, progress and notifications |
| World rendering | Markers, effects and models anchored to tracked entities |
| Audio and camera | Scoped sounds, camera and view effects with client limits |
| Gameplay integration | Typed messages routed through Velocity to authorized backend handlers |

ServerLayer reserves the native disconnect action and its rendered region. Module drawing, layout and input routing cannot replace or intercept it. Bound execution and object allocation per module. Expose gameplay data already intended for the player through explicit interfaces. Apply anti-Xray on the backend before sending chunk data.

## Delivery order

1. Add the Velocity plugin and versioned network negotiation. Verify delivery through the proxy to two backends without per-backend package installation.
2. Execute one developer-written module in the bounded runtime and expose screen rendering plus input. Verify the same instance persists through a backend switch and the native disconnect stays usable.
3. Add world rendering, gameplay messages, audio and camera controls. Verify world-owned state is discarded when switching backend and all screen and input state is discarded when leaving the proxy.
4. Document packaging and permission prompts. Exercise interrupted downloads, denied permissions, stalled modules and reconnects before release.

## Prototype module ABI

Put the compiled binary at `serverlayer/module.wasm` inside `network-mod.jar`. Place the JAR in the Velocity plugin data directory and restart the proxy to read it. The package limit is 16 MiB. Store PNG images under `serverlayer/assets/` to draw them with the image import.

- Export `render(width: i32, height: i32, tick: i32)` for the HUD. Coordinates are scaled Minecraft screen pixels with the origin at the top left.
- For an interactive screen, also export `render_menu(width: i32, height: i32, tick: i32)`. For clicks, optionally export `click(x: i32, y: i32, button: i32)`. The player can assign the Network mod menu key in Controls. The usable menu height excludes the protected footer.
- Import `serverlayer.rect(left: i32, top: i32, right: i32, bottom: i32, argb: i32)` and optionally `serverlayer.text(pointer: i32, length: i32, x: i32, y: i32, argb: i32)`. Text is UTF-8 bytes from the module memory, limited to 256 bytes per call. Both imports return void.
- Keep menu state in module globals or linear memory. Update it from the click handler and draw it from the next render callback. Supply a memory maximum of 64 pages if using memory. The prototype permits neither tables nor a WebAssembly start section, and exposes no WASI imports.

A local smoke test exercised packaging, byte transfer, validation and a click that changed the next rendered rectangle. It ran the interpreter directly. The live Fabric-to-Velocity transport and backend switching still need integration verification.

Build the archive from a compiled module with Gradle. The optional third argument is the assets directory. Use a new output path on each run or remove an old archive before replacing it.

```powershell
.\gradlew.bat :protocol:packNetworkMod '--args="module.wasm" "network-mod.jar" "assets"'
```

The interactive screen also supports the optional export `key_pressed(key: i32, modifiers: i32) -> i32`. Arguments use GLFW key codes and modifier flags. Return 1 when your mod handles the key or 0 to leave it to Minecraft. Minecraft handles its own shortcuts first, and Escape remains reserved.

To draw hover states or tooltips, export `render_menu_pointer(width: i32, height: i32, tick: i32, x: i32, y: i32)` instead of `render_menu`. Both coordinates are -1 when the cursor is outside the mod canvas, including over the protected footer.

Use the optional void import `serverlayer.gradient(left: i32, top: i32, right: i32, bottom: i32, top_argb: i32, bottom_argb: i32)` to draw a vertical color gradient. Coordinates are clipped to the mod canvas. Gradients use the same per-frame draw budget as text and rectangles.

Export `world_changed(present: i32)` optionally. It runs once at runtime activation and on client world changes. A value of 0 releases old world state. A value of 1 signals a new world. A direct replacement can send both in one tick. Keep network-wide state separately so it survives world changes.

Export `tick(elapsed_ticks: i32)` optionally for updates that should run even while the HUD is hidden. It runs once per client tick while the approved runtime is active and a play connection is available. The tick counter is relative to the network session and may advance during a world transition. Issue draw commands from render callbacks.

Use `serverlayer.image(index: i32, x: i32, y: i32, width: i32, height: i32)` to draw a packaged PNG. Indices start at zero and follow lexicographic order of relative PNG paths. Images may be up to 4096 pixels per axis and 8,388,608 pixels across all images. The client releases uploaded textures when the runtime stops.
To draw a region of a PNG, import `serverlayer.sprite(index: i32, x: i32, y: i32, width: i32, height: i32, source_x: i32, source_y: i32, source_width: i32, source_height: i32)`. Source coordinates are image pixels. A region outside the image is skipped. Use the same image index with different source regions to animate or draw icons.


Export `scroll(x: i32, y: i32, horizontal: i32, vertical: i32)` optionally for scrolling. Each scroll unit is 1024 and each axis is bounded to 16 units per event. Minecraft widgets handle input first, and scroll input is limited to the mod canvas.

Use `serverlayer.clip(left: i32, top: i32, right: i32, bottom: i32)` to restrict subsequent drawing to a region of the canvas. `serverlayer.reset_clip()` restores the canvas bounds. Each clip replaces the previous custom region, and the renderer resets clipping after every frame.

### Fades and animation

- Import `serverlayer.time_ms() -> i32` for elapsed milliseconds since runtime initialization. Use it in a render callback for frame-rate-independent motion, fades and sprite sequences. Keep animation start times in module globals.
- Import `serverlayer.opacity(alpha: i32)` to multiply the opacity of subsequent rectangles, gradients, text and PNGs. Values run from 0 to 255. Each frame starts at 255. Set 255 again to end a fade group.
- Each frame can submit up to 512 drawing commands. The package still has a 16 MiB compressed size limit.
- To fade an image in over 300 ms, compute `clamp((time_ms() - start_ms) * 255 / 300, 0, 255)`, pass that to `opacity`, draw the image, then restore opacity to 255.
## Rounded Canvas panels

Use `UiBuilder.roundedPanel(bounds, top, bottom, border, radius, borderWidth, replaceBackground)`. Bounds are normalized canvas coordinates. Radius and border width are logical GUI pixels. Supply a separate ARGB value for the border, for example `FF000000` for opaque black alongside partially transparent fill colors. Setting `replaceBackground` skips the default Canvas backdrop.

The archive directive is `rounded-panel|x|y|width|height|topArgb|bottomArgb|borderArgb|radius|borderWidth|replaceBackground`. Use `UiRect.inset(top, right, bottom, left)` for padding and `UiRect.align(width, height, horizontal, vertical)` to position child bounds. Vertical alignment uses LEFT for top and RIGHT for bottom. Existing `panel` entries retain their original rendering. Rounded panels require the matching updated Paper plugin and Fabric client.
