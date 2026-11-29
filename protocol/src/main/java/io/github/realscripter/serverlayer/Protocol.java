package io.github.realscripter.serverlayer;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

public final class Protocol {
    public static final String MINECRAFT = "26.2";
    public static final String VERSION = "0.1.0";
    public static final String CHALLENGE = "serverlayer:challenge";
    public static final String REPLY = "serverlayer:reply";
    public static final int NONCE_SIZE = 32;
    public static final int PACKET_SIZE = 10 + NONCE_SIZE;
    private static final int MAGIC = 0x534C4159;
    private static final int REVISION = 1;
    private static final int RELEASE_AND_CAPABILITIES = 0x00010000; // 0.1.0, no optional capabilities
    private static final SecureRandom RANDOM = new SecureRandom();

    private Protocol() {}

    public static byte[] challenge() {
        byte[] nonce = new byte[NONCE_SIZE];
        RANDOM.nextBytes(nonce);
        return encode(1, nonce);
    }

    public static byte[] reply(byte[] challenge) {
        return encode(2, decode(challenge, 1));
    }

    public static boolean matches(byte[] challenge, byte[] reply) {
        try {
            return MessageDigest.isEqual(decode(challenge, 1), decode(reply, 2));
        } catch (IllegalArgumentException rejected) {
            return false;
        }
    }

    private static byte[] encode(int kind, byte[] nonce) {
        return ByteBuffer.allocate(PACKET_SIZE).putInt(MAGIC).put((byte) REVISION)
            .put((byte) kind).putInt(RELEASE_AND_CAPABILITIES).put(nonce).array();
    }

    private static byte[] decode(byte[] bytes, int kind) {
        if (bytes.length != PACKET_SIZE) throw new IllegalArgumentException("Packet length");
        ByteBuffer frame = ByteBuffer.wrap(bytes);
        if (frame.getInt() != MAGIC || frame.get() != REVISION ||
            frame.get() != kind || frame.getInt() != RELEASE_AND_CAPABILITIES)
            throw new IllegalArgumentException("Unsupported handshake");
        return Arrays.copyOfRange(bytes, frame.position(), bytes.length);
    }
}
