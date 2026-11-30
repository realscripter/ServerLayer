# ServerLayer

ServerLayer is a dependency for Minecraft projects. Its Paper plugin and Fabric mod give other projects an API for interactive menus, live HUDs, custom textures and item models, animations, camera effects, music, spatial audio and particles. Your project defines the content and gameplay. Players install one shared Fabric mod.

## Install

1. Get the matching Fabric and Paper JARs from [Releases](https://github.com/realscripter/ServerLayer/releases).
2. On Minecraft **26.3**, put the Fabric JAR and Fabric API in `mods/`. Use Fabric Loader 0.20.1 or newer.
3. Put the Paper JAR in `plugins/` on a Paper **26.3** server running **Java 25**. Start the server and join.

## Velocity

Install ServerLayer on the Paper backends that use it. Set `connection-mode: velocity` in `plugins/ServerLayer/config.yml` on each of those backends. Velocity must use authenticated modern forwarding and the backend must use the matching forwarding secret. Keep backend ports private. Use Minecraft 26.3 end to end. Restart Paper after changing the connection mode. [Velocity forwarding setup](https://docs.papermc.io/velocity/player-information-forwarding/)

## Add content

Start with the [Developer Wiki](https://github.com/realscripter/ServerLayer/wiki).

- **Content JAR** adds a menu with text, images, animation, item previews, buttons, selectors and more. [Content JAR reference](https://github.com/realscripter/ServerLayer/wiki/Content-JARs)
- **Paper plugin** controls menus, HUD, effects, music, particles and resource-pack items during play. [Paper API guide](https://github.com/realscripter/ServerLayer/wiki/Paper-API)
- **Player settings** show what the server requests before downloading. Players can skip, cancel or withdraw permission, and mute audio or disable effects from the pause menu.

Run `/serverlayer reload` after editing the pack or config. Use `/serverlayer log` to see what loaded.

## Build

Run `./gradlew build` with Java 25, or `gradlew.bat build` on Windows. The Fabric, Paper and API JARs are in their modules’ `build/libs/` folders. [Local testing](integration-tests/README.md) · [Roadmap](https://github.com/realscripter/ServerLayer/wiki/Roadmap)

## Licensing

ServerLayer is source-available software with an openly licensed Developer API.

- **Server owners** can use official releases for free on personal or commercial servers, monetize their servers, and keep private modifications. Share a link to the official downloads. Redistribution, unofficial releases, and bundling ServerLayer require written permission. [ServerLayer License v1.0](LICENSE)
- **Developers** can create, modify, share, and sell independent plugins, extensions, integrations, and content packs. They can declare ServerLayer as a dependency. API code may be redistributed under MIT with its required notice. [Developer API MIT License](developer-api/LICENSE)

Rights already granted under Apache 2.0 remain in effect for the material previously released under it. [Apache License 2.0](LICENSE-APACHE-2.0)
