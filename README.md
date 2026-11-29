# ServerLayer

ServerLayer lets a Minecraft server add features through one client mod. The first version checks that the player has the right mod before letting them in. Players can press **F8** to leave a ServerLayer connection.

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

See [the test server instructions](integration-tests/README.md) and [the development plan](documentation/roadmap.md). This is an early release. Packs, menus, scripts, custom blocks and assets are planned.
