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
The default leaves both buttons visible. `ui.open-on-join` is false by default. Use
`/serverlayer ui` as an operator to open the active pack manually.
