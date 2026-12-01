package io.github.realscripter.serverlayer;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

public final class Protocol {
    public static final String MINECRAFT = "26.3";
    public static final String VERSION = release();
    public static final String NAMESPACE = "serverlayer";
    public static final String COOKIE_PREFIX = "handshake/";
    public static final String PROXY_COOKIE_PREFIX = "proxy-handshake/";
    public static final int NONCE_SIZE = 32;
    public static final int PACKET_SIZE = 6 + 32 + NONCE_SIZE;
    private static final int MAGIC = 0x534C4159;
    private static final int REVISION = 2;
    private static final byte[] RELEASE = fingerprint(VERSION);

    private static byte[] fingerprint(String version) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(version.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static String release() {
        try (var input = Protocol.class.getResourceAsStream("/serverlayer/release.txt")) {
            if (input == null) throw new IllegalStateException("Missing ServerLayer release metadata");
            return new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).strip();
        } catch (java.io.IOException failure) {
            throw new IllegalStateException(failure);
        }
    }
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
            .put((byte) kind).put(RELEASE).put(nonce).array();
    }

    private static byte[] decode(byte[] bytes, int kind) {
        if (bytes.length != PACKET_SIZE) throw new IllegalArgumentException("Packet length");
        ByteBuffer frame = ByteBuffer.wrap(bytes);
        if (frame.getInt() != MAGIC || frame.get() != REVISION ||
            frame.get() != kind || !MessageDigest.isEqual(Arrays.copyOfRange(bytes, 6, 38), RELEASE))
            throw new IllegalArgumentException("Unsupported handshake");
        return Arrays.copyOfRange(bytes, 38, bytes.length);
    }
}
