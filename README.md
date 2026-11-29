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
