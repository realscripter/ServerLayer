package io.github.realscripter.serverlayer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Command-line packager for developer-built network mods. */
public final class NetworkModPackager {
    private NetworkModPackager() {}

    public static void main(String[] args) throws IOException {
        if (args.length < 2 || args.length > 3) {
            throw new IllegalArgumentException("Expected: module.wasm output.jar [assets-directory]");
        }
        Path module = Path.of(args[0]);
        Path output = Path.of(args[1]);
        var archive = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(archive)) {
            long remaining = 24 * 1024 * 1024L - add(zip, "serverlayer/module.wasm", module, 2 * 1024 * 1024L);
            if (args.length == 3) {
                Path root = Path.of(args[2]);
                if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
                    throw new IOException("Assets path must be a directory");
                }
                try (var paths = Files.walk(root)) {
                    var assets = paths.filter(path -> !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS))
                        .limit(256).sorted().toList();
                    if (assets.size() > 255) throw new IOException("Too many assets");
                    for (Path asset : assets) {
                        String name = root.relativize(asset).toString().replace(java.io.File.separatorChar, '/');
                        remaining -= add(zip, "serverlayer/assets/" + name, asset, remaining);
                    }
                }
            }
        }
        byte[] bytes = archive.toByteArray();
        NetworkModPackage.read(bytes);
        Files.write(output, bytes, java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE);
    }

    private static int add(ZipOutputStream zip, String name, Path file, long limit) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Invalid input: " + file);
        try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] data = input.readNBytes(Math.toIntExact(limit + 1));
            if (data.length > limit) throw new IOException("Input exceeds the package size limit: " + file);
            var entry = new ZipEntry(name);
            entry.setTimeLocal(java.time.LocalDateTime.of(1980, 1, 1, 0, 0));
            zip.putNextEntry(entry);
            zip.write(data);
            zip.closeEntry();
            return data.length;
        }
    }
}
