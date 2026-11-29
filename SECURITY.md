# Security policy

Send suspected vulnerabilities privately through GitHub Security if enabled, or contact the maintainer privately.

- The nonce binds a response to one connection. Modified clients can imitate the handshake.
- UI archives are read as bounded data. The server reads only the declared descriptor and PNG entries, never extracts an archive, and never loads uploaded Java classes.
- The client verifies the transfer hash, limits sizes and texture pixels, checks frame order, and keeps each UI in the current connection only.
- Server-side callbacks are scoped to the current player and canvas token, restricted to declared button IDs and rate limited. Integrating plugins must still enforce gameplay permissions.
- The client owns Escape and the protected Disconnect button. Server-rendered content is clipped above that area. These controls depend on the game JVM being responsive.
- ServerLayer provides no guarantee that an uploaded file is malware-free. Java plugins installed into Paper's ordinary plugins directory still have Paper plugin privileges.

The local test server uses Minecraft authentication and only binds to loopback.
