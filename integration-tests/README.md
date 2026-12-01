# Local test server

Use Java 25 and Paper 26.3. Build the project first. With a clean directory and your own copy of Paper, run:

```powershell
./integration-tests/start-test-server.ps1 -PaperJar C:/path/to/paper-26.3.jar -AcceptMinecraftEula
```

This creates a separate world in `.local/paper-test` and listens at `127.0.0.1:25588`. Join with a matching Fabric client. A vanilla client should receive an installation message before it can join. Open the pause menu and use the ServerLayer Disconnect button. The local server requires a valid Minecraft account. Use the console command `stop` when finished.

The vanilla probe requires a separate offline harness. Use a normal Minecraft account when joining the authenticated server.

## Velocity network mod lifecycle

Compile `network-switch-fixture.wat` with `wat2wasm` and package the output with `:protocol:packNetworkMod`. Put `network-mod.jar` in the ServerLayer plugin data directory of an isolated Velocity proxy. Install ServerLayer on the proxy and Fabric client. Use two disposable backends with no ServerLayer plugin installed.

1. Connect through Velocity and accept the offer. A blue rectangle and a thin gold bar should appear.
2. Open **Network mod menu** from the pause menu and click the blue rectangle. Close the mod menu. The HUD rectangle should now be green.
3. Switch to the other backend without disconnecting from Velocity. The rectangle should stay green, the gold bar should be present once the new world loads, and no second approval should appear.
4. Use **Stop network mod**. The rectangle should disappear and the connection should stay open.
5. Disconnect and join again. Approve the same package. It should reuse cached content and show blue again, demonstrating a fresh runtime.
6. Disconnect again and join a different server. The old HUD and menu should stay absent.

To prepare the isolated directories, run `prepare-velocity-lifecycle.ps1` with the Velocity, Paper, ServerLayer Velocity and network package JAR paths and the EULA flag. The script prints the three directories. Start each Paper JAR with `--nogui` from its own directory, then start Velocity from the proxy directory. Join the proxy on loopback and use `/server beta` for the switch. The proxy uses online authentication and the disposable backends are bound only to loopback.
