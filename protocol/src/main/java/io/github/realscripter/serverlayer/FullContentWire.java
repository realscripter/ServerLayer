package io.github.realscripter.serverlayer;

import java.io.IOException;
import java.nio.ByteBuffer;

/** A validated UI description followed by the complete resource pack. */
public final class FullContentWire {
    private static final int MAGIC = 0x534c5031;
    private static final int HEADER_SIZE = 12;

    private FullContentWire() {}

    public record Package(byte[] ui, byte[] payload, int archiveOffset, int archiveSize) {}

    public static byte[] encode(byte[] ui, byte[] archive) throws IOException {
        validateSizes(ui.length, archive.length);
        return ByteBuffer.allocate(HEADER_SIZE + ui.length + archive.length)
            .putInt(MAGIC).putInt(ui.length).putInt(archive.length).put(ui).put(archive).array();
    }

    public static Package decode(byte[] payload) throws IOException {
        if (payload.length < HEADER_SIZE) throw new IOException("Truncated content header");
        ByteBuffer input = ByteBuffer.wrap(payload);
        if (input.getInt() != MAGIC) throw new IOException("Invalid content package");
        int uiSize = input.getInt();
        int archiveSize = input.getInt();
        validateSizes(uiSize, archiveSize);
        if ((long) uiSize + archiveSize != input.remaining()) throw new IOException("Invalid content lengths");
        byte[] ui = new byte[uiSize];
        input.get(ui);
        return new Package(ui, payload, HEADER_SIZE + uiSize, archiveSize);
    }

    private static void validateSizes(int uiSize, int archiveSize) throws IOException {
        if (uiSize <= 0 || uiSize > ContentWire.MAX || archiveSize < 0 || archiveSize > ContentWire.ARCHIVE_MAX)
            throw new IOException("Content package exceeds the allowed size");
    }
}
