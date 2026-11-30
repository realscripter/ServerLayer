package io.github.realscripter.serverlayer;

import java.io.*;
import java.util.UUID;

/** Display information bound to a specific content offer. */
public record OfferDetails(UUID offer, String name, String description) {
    public static final int MAX_BYTES = 1024;

    public OfferDetails {
        if (offer == null || name == null || description == null || name.isBlank()
            || name.length() > 80 || description.length() > 400
            || name.codePoints().anyMatch(Character::isISOControl)
            || description.codePoints().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Invalid package name or description");
    }

    public byte[] encode() throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var output = new DataOutputStream(bytes)) {
            output.writeLong(offer.getMostSignificantBits());
            output.writeLong(offer.getLeastSignificantBits());
            output.writeUTF(name);
            output.writeUTF(description);
        }
        byte[] encoded = bytes.toByteArray();
        if (encoded.length > MAX_BYTES) throw new IOException("Package description exceeds protocol limit");
        return encoded;
    }

    public static OfferDetails decode(byte[] bytes) throws IOException {
        if (bytes.length > MAX_BYTES) throw new IOException("Package description exceeds protocol limit");
        try (var input = new DataInputStream(new ByteArrayInputStream(bytes))) {
            var result = new OfferDetails(new UUID(input.readLong(), input.readLong()), input.readUTF(), input.readUTF());
            if (input.available() != 0) throw new IOException("Unexpected package description data");
            return result;
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid package description", invalid);
        }
    }
}
