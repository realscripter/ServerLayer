package io.github.realscripter.serverlayer;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipInputStream;

/** Opens a network mod without extracting it or loading JVM classes. */
public final class NetworkModPackage {
    private static final String MODULE = "serverlayer/module.wasm";
    private static final byte[] WASM_HEADER = { 0, 'a', 's', 'm', 1, 0, 0, 0 };
    private static final int MAX_ENTRIES = 256;
    private static final int MAX_MODULE_BYTES = 2 * 1024 * 1024;
    private static final int MAX_EXPANDED_BYTES = 24 * 1024 * 1024;
    private final Map<String, byte[]> entries;

    private NetworkModPackage(Map<String, byte[]> entries) {
        this.entries = Map.copyOf(entries);
    }

    public static NetworkModPackage read(byte[] archive) throws IOException {
        if (archive.length == 0 || archive.length > NetworkModWire.MAX_PACKAGE_BYTES) {
            throw new IOException("Invalid network mod archive size");
        }
        var entries = new HashMap<String, byte[]>();
        int remaining = MAX_EXPANDED_BYTES;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            var entry = zip.getNextEntry();
            for (int count = 0; entry != null; count++, entry = zip.getNextEntry()) {
                if (count >= MAX_ENTRIES) throw new IOException("Too many archive entries");
                String name = entry.getName();
                if (entry.isDirectory()) {
                    if (zip.read() != -1) throw new IOException("Archive directory contains data");
                    continue;
                }
                boolean module = MODULE.equals(name);
                if (!module && !isAsset(name)) throw new IOException("Unsupported network mod entry");
                int limit = module ? Math.min(MAX_MODULE_BYTES, remaining) : remaining;
                byte[] data = zip.readNBytes(limit + 1);
                if (data.length > limit) throw new IOException("Network mod exceeds expanded size limit");
                if (entries.putIfAbsent(name, data) != null) throw new IOException("Duplicate network mod entry");
                remaining -= data.length;
            }
        }
        byte[] module = entries.get(MODULE);
        if (module == null || module.length < WASM_HEADER.length
            || !Arrays.equals(module, 0, WASM_HEADER.length, WASM_HEADER, 0, WASM_HEADER.length)) {
            throw new IOException("Missing or invalid WebAssembly module header");
        }
        return new NetworkModPackage(entries);
    }

    private static boolean isAsset(String name) {
        return name.length() <= 160 &&
            name.matches("serverlayer/assets/(?:[a-z0-9_-]+/)*[a-z0-9_-]+\\.(?:png|ogg|json)");
    }

    public byte[] module() { return entries.get(MODULE).clone(); }

    public java.util.List<String> pngAssets() {
        String prefix = "serverlayer/assets/";
        return entries.keySet().stream().filter(name -> name.startsWith(prefix) && name.endsWith(".png"))
            .map(name -> name.substring(prefix.length())).sorted().toList();
    }

    public byte[] asset(String relativePath) {
        byte[] data = entries.get("serverlayer/assets/" + relativePath);
        return data == null ? null : data.clone();
    }
}
