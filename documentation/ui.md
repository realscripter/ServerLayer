# UI packages and API

An uploaded UI JAR is a ZIP with one descriptor and optional PNG images. Put it in
`plugins/ServerLayer/packs`, set `ui.jar: "demo-ui.jar"` in `config.yml`, then run
`/serverlayer reload`. Use `/serverlayer log` to see why an upload was accepted or rejected.
The previous UI remains active if validation fails.

## Package layout

- `serverlayer/ui.txt` contains UTF-8 rows.
- `serverlayer/textures/<name>.png` contains PNG textures up to 128 × 128 pixels.
- Run `python examples/make-demo.py` to build the sample package.
- Coordinates are in thousandths of the drawable area. The bottom strip belongs to the client.

```text
title|My menu
box|100|100|800|660|F02B424E|F015222C
text|180|220|FFFFFFFF|Welcome
image|700|180|120|260|badge.png
button|180|400|340|120|1|Continue
```

The JAR is never installed as a plugin, unpacked onto disk, or sent to players. Only validated
drawing instructions and pixel data are sent. Class files, nested JARs, native binaries, and
scripts are ignored.

## Paper API

Add the release's API JAR as a compile-only dependency. Declare `depend: [ServerLayer]` in your
plugin.yml. Don't shade another copy of the API into your plugin.

```java
var api = Bukkit.getServicesManager().load(ServerLayerUi.class);
if (api != null && api.isReady(player.getUniqueId())) {
    var ui = new Ui("Hello", List.of(new Ui.Button(200, 300, 350, 100, 1, "Continue")));
    api.open(player.getUniqueId(), ui, id -> {
        if (id == 1 && player.hasPermission("myplugin.continue")) {
            player.sendMessage("Continued.");
        }
    });
}
```

The two API types are in `io.github.realscripter.serverlayer.api`. Call from the Paper main thread.
API canvases currently support panels, gradients, labels, buttons and small pixel textures.
The active canvas is replaced on subsequent opens. Live API frames are limited to 24 KB.
Use permission and gameplay checks in the callback. A client can send requests for its own
buttons, so receiving a callback alone does not grant permission.

## Player controls

Server-controlled UI can't edit the ServerLayer footer or its Disconnect button. Escape opens
the native pause menu. `ui.hide-vanilla-disconnect` can hide the original disconnect button only.
The default leaves both buttons visible. `ui.open-on-join` is false by default. Open player screens from a Paper plugin with the API.

## Canvas builder

The builder adds themes, normalized rectangles, row and column layouts, progress bars,
in-memory textures and server-side button callbacks. These helpers compile down to the
existing wire format. A plugin can replace a screen by opening an updated canvas. Escape
and Disconnect remain outside this API.

```java
var ui = UiBuilder.screen("Quests")
    .panel(new UiRect(180, 130, 640, 660), UiTheme.OCEAN.top(), UiTheme.OCEAN.bottom())
    .label(230, 200, "Daily quests", UiTheme.OCEAN.heading())
    .progress(new UiRect(230, 330, 530, 24), 0.65, UiTheme.OCEAN.bottom(), UiTheme.OCEAN.accent())
    .button(new UiRect(230, 470, 530, 115), 1, "View rewards", click -> {
        if (player.hasPermission("quests.rewards")) showRewards(player);
    })
    .build();
api.open(player.getUniqueId(), ui);
```

For a ready-made menu, use `UiLayouts.choices`. For arrays of pixels already prepared by
your Paper plugin, use `UiTexture`. The API cannot instruct the client to read paths,
open external URLs, start processes, or run downloaded code.

## Connecting a plugin to the mod

Listen to `ServerLayerReadyEvent` and get the API from Bukkit's ServicesManager. From that
event onward you can call `api.open(player.getUniqueId(), screen)`. The event fires again
after a content reload that the client acknowledges.

## Items and block visuals

`new PackModel(Material.PAPER, new NamespacedKey("example", "ticket")).item(1)` makes an item
with a namespaced model. Define that model with `assets/example/items/ticket.json` and
include its model and PNG in a Minecraft resource pack distributed by your server.
`PackModel.blockVisual(location)` places the same model visually, centered at a block.
Use a real block or your plugin's own server-side rules for collision, mining, drops
and interactions. Neither helper dynamically registers Minecraft item or block types.

## Demo economy

Install the separate demo-money JAR alongside ServerLayer on Paper. Join with the Fabric mod.
Players start with $100 and see their balance in the upper-right of the HUD.

- `/money` shows your balance.
- `/money items` provides a coin, ticket and crystal for operators.
- `/money redeem` exchanges the coin in your main hand for $25.
- `/money add 35` and `/money spend 10` change the balance for an operator.

The demo uses Minecraft base items with custom names. The balance is stored with the player.
Other Paper plugins can get `ServerLayerHud` through Bukkit's ServicesManager and call
`show(playerId, text)` after `ServerLayerReadyEvent`.
