package io.github.realscripter.serverlayer;

import io.github.realscripter.serverlayer.api.Ui;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

record MenuLabelWire(UUID handle, int index, String text) {
    private static final int HEADER_BYTES = ContentWire.MENU_TOKEN_BYTES + 1;

    MenuLabelWire {
        if (index < 0 || index >= 128) throw new IllegalArgumentException("Invalid label index");
        new Ui.Label(0, 0, -1, text);
    }

    byte[] encode() {
        byte[] encoded = text.getBytes(StandardCharsets.UTF_8);
        var buffer = ByteBuffer.allocate(HEADER_BYTES + encoded.length);
        ContentWire.putToken(buffer, handle);
        return buffer.put((byte) index).put(encoded).array();
    }

    static MenuLabelWire decode(byte[] bytes) throws CharacterCodingException {
        if (bytes.length < HEADER_BYTES || bytes.length > HEADER_BYTES + 768)
            throw new IllegalArgumentException("Invalid label update size");
        var buffer = ByteBuffer.wrap(bytes);
        UUID handle = ContentWire.readToken(buffer);
        int index = Byte.toUnsignedInt(buffer.get());
        return new MenuLabelWire(handle, index, StandardCharsets.UTF_8.newDecoder().decode(buffer).toString());
    }
}
