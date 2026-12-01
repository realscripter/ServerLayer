package io.github.realscripter.serverlayer;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Objects;

/** Wire format for a package offered by a Velocity network. */
public final class NetworkModWire {
    public static final String CHANNEL = "serverlayer:network_mod";
    public static final int MAX_PACKAGE_BYTES = 16 * 1024 * 1024;
    public static final int CHUNK_BYTES = 16 * 1024;
    private static final int DIGEST_BYTES = 32;
    private static final int HEADER_BYTES = 1 + Integer.BYTES + DIGEST_BYTES;
    private static final byte OFFER = 1;
    private static final byte CHUNK = 2;

    private NetworkModWire() {}

    public static byte[] offerRequest() { return new byte[] { OFFER }; }
    public static boolean isOfferRequest(byte[] packet) { return packet.length == 1 && packet[0] == OFFER; }

    public static byte[] digest(byte[] bytes) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }

    public static byte[] offer(int length, byte[] digest) {
        return header(OFFER, length, digest, 0).array();
    }

    public static int requestedOffset(byte[] packet, byte[] digest, int length) {
        if (packet.length != HEADER_BYTES || packet[0] != CHUNK || !matchesDigest(packet, digest)) return -1;
        int offset = ByteBuffer.wrap(packet).getInt(1);
        return offset >= 0 && offset < length && offset % CHUNK_BYTES == 0 ? offset : -1;
    }

    public static byte[] chunk(byte[] bytes, byte[] digest, int offset) {
        int length = Math.min(CHUNK_BYTES, bytes.length - offset);
        return header(CHUNK, offset, digest, length).put(bytes, offset, length).array();
    }

    private static ByteBuffer header(byte type, int value, byte[] digest, int extra) {
        if (digest.length != DIGEST_BYTES) throw new IllegalArgumentException("Invalid package digest");
        return ByteBuffer.allocate(HEADER_BYTES + extra).put(type).putInt(value).put(digest);
    }

    private static boolean matchesDigest(byte[] packet, byte[] digest) {
        return MessageDigest.isEqual(digest, java.util.Arrays.copyOfRange(packet, 5, HEADER_BYTES));
    }

    /** Create only after the user has accepted the offer. */
    public static final class Download {
        private final byte[] bytes;
        private final byte[] digest;
        private int received;

        public Download(byte[] acceptedOffer) {
            int length = offeredLength(acceptedOffer);
            bytes = new byte[length];
            digest = java.util.Arrays.copyOfRange(acceptedOffer, 5, HEADER_BYTES);
        }

        public byte[] nextRequest() {
            if (received == bytes.length) throw new IllegalStateException("Download already ended");
            return header(CHUNK, received, digest, 0).array();
        }

        public boolean accept(byte[] packet) {
            int remaining = Math.min(CHUNK_BYTES, bytes.length - received);
            if (remaining == 0 || packet.length != HEADER_BYTES + remaining || packet[0] != CHUNK
                || ByteBuffer.wrap(packet).getInt(1) != received || !matchesDigest(packet, digest)) return false;
            System.arraycopy(packet, HEADER_BYTES, bytes, received, remaining);
            received += remaining;
            return true;
        }

        public int percent() { return (int) (100L * received / bytes.length); }

        public boolean complete() { return received == bytes.length; }

        public byte[] finish() {
            if (!complete() || !MessageDigest.isEqual(digest, digest(bytes))) {
                throw new IllegalStateException("Incomplete or corrupt network package");
            }
            return bytes.clone();
        }
    }

    public static String offerFingerprint(byte[] packet) {
        offeredLength(packet);
        return java.util.HexFormat.of().formatHex(packet, 5, HEADER_BYTES);
    }

    public static int offeredLength(byte[] packet) {
        Objects.requireNonNull(packet);
        if (packet.length != HEADER_BYTES || packet[0] != OFFER) throw new IllegalArgumentException("Invalid package offer");
        int length = ByteBuffer.wrap(packet).getInt(1);
        if (length <= 0 || length > MAX_PACKAGE_BYTES) throw new IllegalArgumentException("Invalid package size");
        return length;
    }
}
