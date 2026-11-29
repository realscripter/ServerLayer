# Security policy

Send suspected vulnerabilities privately through the repository's GitHub Security tab if private reporting is enabled. Otherwise contact the maintainer privately before filing a public issue.

ServerLayer's random nonce ties one handshake response to one pending connection. It does not authenticate an unmodified client. Gameplay rules and permissions remain server-authoritative. The prototype parses fixed-size packets, limits pending negotiations and enforces a short deadline. It accepts no executable content, external URLs, packs or scripts. F8 is controlled by the client and cannot run if the client JVM freezes.

Use Minecraft authentication for public deployments. The offline localhost test server is for local development.
