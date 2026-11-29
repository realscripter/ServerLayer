# Local test server

Use Java 25 and Paper 26.2. Build the project first. With a clean directory and your own copy of Paper, run:

```powershell
./integration-tests/start-test-server.ps1 -PaperJar C:/path/to/paper-26.2.jar -AcceptMinecraftEula
```

This creates a separate world in `.local/paper-test` and listens at `127.0.0.1:25588`. Join with a matching Fabric client. A vanilla client should receive an installation message before it can join. Press F8 in a connected modded client to disconnect. Use the console command `stop` when finished.

Run `python integration-tests/vanilla-probe.py` while the local server is up to verify the required-mod disconnect. To launch a clean Fabric development client against it, run `gradlew.bat :client-fabric:runClient -PserverlayerTestJoin`.
