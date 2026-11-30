# Local test server

Use Java 25 and Paper 26.3. Build the project first. With a clean directory and your own copy of Paper, run:

```powershell
./integration-tests/start-test-server.ps1 -PaperJar C:/path/to/paper-26.3.jar -AcceptMinecraftEula
```

This creates a separate world in `.local/paper-test` and listens at `127.0.0.1:25588`. Join with a matching Fabric client. A vanilla client should receive an installation message before it can join. Open the pause menu and use the ServerLayer Disconnect button. The local server requires a valid Minecraft account. Use the console command `stop` when finished.

The vanilla probe requires a separate offline harness. Use a normal Minecraft account when joining the authenticated server.
