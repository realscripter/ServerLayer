# ServerLayer

A Fabric mod and Paper plugin for interactive Minecraft menus, live HUDs, custom textures and item models, animations, camera effects, music, spatial audio and particles. Players install one client mod.

## Install

1. Get the matching Fabric and Paper JARs from [Releases](https://github.com/realscripter/ServerLayer/releases).
2. On Minecraft **26.2**, put the Fabric JAR and Fabric API in `mods/`. Use Fabric Loader 0.19.5 or newer.
3. Put the Paper JAR in `plugins/` on a directly connected Paper **26.2** server running **Java 25**. Start the server and join.

## Add content

- **Content JAR** adds a menu with text, images, animation, item previews, buttons, selectors and more. [Content JAR reference](documentation/ui.md)
- **Paper plugin** controls menus, HUD, effects, music, particles and resource-pack items during play. [Paper API guide](documentation/paper-api.md)
- **Player settings** show what the server requests before downloading. Players can skip, cancel or withdraw permission, and mute audio or disable effects from the pause menu.

Run `/serverlayer reload` after editing the pack or config. Use `/serverlayer log` to see what loaded.

## Build

Run `./gradlew build` with Java 25, or `gradlew.bat build` on Windows. The Fabric, Paper and API JARs are in their modules’ `build/libs/` folders. [Local testing](integration-tests/README.md) · [Roadmap](documentation/roadmap.md)
