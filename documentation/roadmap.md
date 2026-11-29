# Development plan

1. Ship and verify a bounded configuration handshake on direct Paper 26.2, a Fabric client, strict version matching, and a client-owned disconnect key.
2. Add a restricted pack manifest and content-addressed cache. Validate every manifest and enforce size and decoding limits before introducing textures or audio. Test transfer and cancellation with warm and cold caches.
3. Add declarative UI and server-side action validation. Keep pause and disconnect controls client-owned.
4. Evaluate a restricted scripting VM. Introduce capabilities and quotas only with isolation tests.
5. Add server-owned items and blocks, rendering adapters, and per-player asset audiences.
6. Publish a Java SDK, documented pack tooling, examples, and tested builds for each supported Minecraft version.
7. Audit loading, compatibility and resource use before declaring a production release.

The v1 handshake exchanges a fixed-size binary challenge and reply using Minecraft configuration cookies. Vanilla returns an empty response immediately. ServerLayer handles only its handshake namespace and does not save a cookie. A vanilla client or an older ServerLayer build must install the matching release. The reply must use the same random nonce, wire revision and release identifier. No optional capabilities are negotiated in 0.1.0. On an unmodified direct Paper 26.2 connection, Minecraft validates the underlying protocol. Proxy and ViaVersion setups require a future adapter that can independently confirm the original protocol.
