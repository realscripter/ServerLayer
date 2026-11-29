package io.github.realscripter.serverlayer;

import io.github.realscripter.serverlayer.api.ServerLayerHud;
import java.io.*;
import java.util.ArrayList;
import java.util.List;

final class HudWire {
    record Row(String text, int progress) {
        Row {
            if (text.length() > 48 || text.codePoints().anyMatch(c -> Character.isISOControl(c) || c == 167
                || c >= Character.MIN_SURROGATE && c <= Character.MAX_SURROGATE)
                || progress < -1 || progress > 1000) throw new IllegalArgumentException("Invalid HUD row");
        }
    }

    static byte[] encode(List<Row> rows) {
        if (rows.size() > ServerLayerHud.MAX_ROWS) throw new IllegalArgumentException("Too many HUD rows");
        var output = new ByteArrayOutputStream();
        try (var data = new DataOutputStream(output)) {
            data.writeByte(rows.size());
            for (Row row : rows) {
                data.writeUTF(row.text());
                data.writeShort(row.progress());
            }
        } catch (IOException impossible) { throw new UncheckedIOException(impossible); }
        return output.toByteArray();
    }

    static List<Row> decode(byte[] bytes) throws IOException {
        if (bytes.length == 0 || bytes.length > 1 + ServerLayerHud.MAX_ROWS * 148)
            throw new IOException("Invalid HUD packet size");
        var input = new DataInputStream(new ByteArrayInputStream(bytes));
        int count = input.readUnsignedByte();
        if (count > ServerLayerHud.MAX_ROWS) throw new IOException("Too many HUD rows");
        var result = new ArrayList<Row>(count);
        for (int row = 0; row < count; row++) result.add(new Row(input.readUTF(), input.readShort()));
        if (input.read() != -1) throw new IOException("Trailing HUD data");
        return List.copyOf(result);
    }

    private HudWire() {}
}
