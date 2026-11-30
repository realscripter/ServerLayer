package io.github.realscripter.serverlayer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** The validated UI description and the complete server-provided archive. */
public final class FullContentWire {
    private static final int MAGIC = 0x534c5031;

    private FullContentWire() {}

    public record Package(byte[] ui, byte[] archive) {}

    public static byte[] encode(byte[] ui, byte[] archive) throws IOException {
        validateSizes(ui.length, archive.length);
        var buffer = new ByteArrayOutputStream(12 + ui.length + archive.length);
        try (var output = new DataOutputStream(buffer)) {
            output.writeInt(MAGIC);
            output.writeInt(ui.length);
            output.writeInt(archive.length);
            output.write(ui);
            output.write(archive);
        }
        return buffer.toByteArray();
    }

    public static Package decode(byte[] payload) throws IOException {
        try (var input = new DataInputStream(new ByteArrayInputStream(payload))) {
            if (input.readInt() != MAGIC) throw new IOException("Invalid content package");
            int uiSize = input.readInt();
            int archiveSize = input.readInt();
            validateSizes(uiSize, archiveSize);
            if ((long) uiSize + archiveSize != input.available()) throw new IOException("Invalid content lengths");
            return new Package(input.readNBytes(uiSize), input.readNBytes(archiveSize));
        }
    }

    private static void validateSizes(int uiSize, int archiveSize) throws IOException {
        if (uiSize <= 0 || uiSize > ContentWire.MAX || archiveSize < 0 || archiveSize > ContentWire.ARCHIVE_MAX)
            throw new IOException("Content package exceeds the allowed size");
    }
}
