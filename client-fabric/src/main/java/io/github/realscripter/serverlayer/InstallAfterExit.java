package io.github.realscripter.serverlayer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;

/** Standalone installer launched from a private temporary classpath. */
public final class InstallAfterExit {
    public static void main(String[] args) throws Exception {
        Path source = Path.of(args[1]), target = Path.of(args[2]);
        var parent = ProcessHandle.of(Long.parseLong(args[0]));
        if (parent.isPresent()) parent.get().onExit().get(24, TimeUnit.HOURS);
        if (!args[3].equals(digest(source)) || !args[4].equals(digest(target))) return;
        Path temporary = Files.createTempFile(target.getParent(), ".serverlayer-", ".part");
        try {
            Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING);
            if (!args[3].equals(digest(temporary)) || !args[4].equals(digest(target))) return;
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    static String digest(Path path) throws Exception {
        var digest = MessageDigest.getInstance("SHA-256");
        try (var stream = Files.newInputStream(path);
             var input = new java.security.DigestInputStream(stream, digest)) {
            input.transferTo(java.io.OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
