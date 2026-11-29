package io.github.realscripter.serverlayer;

import io.github.realscripter.serverlayer.api.Ui;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipFile;

final class UiArchive {
    private UiArchive() {}

    static Ui read(Path folder, String name) throws IOException {
        if (name.isBlank()) return demo();
        if (!name.matches("[a-zA-Z0-9_-][a-zA-Z0-9_.-]{0,80}\\.jar"))
            throw new IOException("ui-jar must be a .jar filename in the packs folder");
        Path file = folder.resolve(name);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > ContentWire.ARCHIVE_MAX)
            throw new IOException("The UI JAR is missing or exceeds 400 MB");
        try (var archive = new ZipFile(file.toFile())) {
            var entry = archive.getEntry("serverlayer/ui.txt");
            if (entry == null || entry.isDirectory()) throw new IOException("Missing serverlayer/ui.txt");
            try (var stream = archive.getInputStream(entry)) {
                byte[] text = stream.readNBytes(ContentWire.MAX + 1);
                if (text.length > ContentWire.MAX) throw new IOException("UI descriptor too large");
                return parse(archive, new String(text, StandardCharsets.UTF_8));
            }
        }
    }

    private static Ui parse(ZipFile archive, String text) throws IOException {
        String title = "Server content";
        var layers = new ArrayList<Ui.Layer>();
        int imagePixels = 0;
        for (String line : text.lines().toList()) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] p = line.split("\\|", 8);
            if (layers.size() >= 128) throw new IllegalArgumentException("Too many layers");
            switch (p[0]) {
                case "title" -> { check(p, 2); title = p[1]; }
                case "box" -> { check(p, 7); layers.add(new Ui.Box(num(p,1), num(p,2), num(p,3), num(p,4), color(p[5]), color(p[6]))); }
                case "text" -> { check(p, 5); layers.add(new Ui.Label(num(p,1), num(p,2), color(p[3]), p[4])); }
                case "button" -> { check(p, 7); layers.add(new Ui.Button(num(p,1), num(p,2), num(p,3), num(p,4), num(p,5), p[6])); }
                case "progress" -> {
                    check(p, 8);
                    layers.add(new Ui.Progress(num(p,1), num(p,2), num(p,3), num(p,4),
                        num(p,5), color(p[6]), color(p[7])));
                }
                case "countdown" -> {
                    check(p, 5);
                    layers.add(new Ui.Countdown(num(p,1), num(p,2), color(p[4]), num(p,3)));
                }
                case "checkbox" -> {
                    check(p, 7);
                    if (!p[6].equals("true") && !p[6].equals("false")) throw new IOException("Invalid checkbox state");
                    layers.add(new Ui.Checkbox(num(p,1), num(p,2), num(p,3), num(p,4), p[5], Boolean.parseBoolean(p[6])));
                }
                case "item" -> {
                    if (p.length != 6 && p.length != 7) throw new IOException("Bad item entry");
                    layers.add(new Ui.ItemPreview(num(p,1), num(p,2), num(p,3), num(p,4), p[5], p.length == 7 ? p[6] : ""));
                }
                case "image" -> {
                    check(p, 6);
                    Ui.Image image = image(archive, p, 24000 - imagePixels);
                    imagePixels += image.pixelWidth() * image.pixelHeight();
                    layers.add(image);
                }
                default -> throw new IllegalArgumentException("Unknown UI entry " + p[0]);
            }
        }
        return new Ui(title, layers);
    }

    private static Ui.Image image(ZipFile archive, String[] row, int pixelBudget) throws IOException {
        if (!row[5].matches("[A-Za-z0-9_-]{1,64}\\.png")) throw new IOException("Invalid PNG filename");
        var entry = archive.getEntry("serverlayer/textures/" + row[5]);
        if (entry == null || entry.isDirectory()) throw new IOException("Missing PNG " + row[5]);
        byte[] png;
        try (var stream = archive.getInputStream(entry)) { png = stream.readNBytes(262145); }
        if (png.length < 33 || png.length > 262144) throw new IOException("Invalid PNG size");
        var header = java.nio.ByteBuffer.wrap(png);
        if (header.getLong() != 0x89504e470d0a1a0aL || header.getInt() != 13 || header.getInt() != 0x49484452)
            throw new IOException("Only PNG textures are supported");
        int width = header.getInt(), height = header.getInt();
        if (width < 1 || height < 1 || width > 128 || height > 128 || width * height > pixelBudget)
            throw new IOException("PNG dimensions or total pixel budget exceeded");
        var reader = javax.imageio.ImageIO.getImageReadersByFormatName("png").next();
        try (var input = new javax.imageio.stream.MemoryCacheImageInputStream(new ByteArrayInputStream(png))) {
            reader.setInput(input, true, true);
            var pixels = reader.read(0);
            return new Ui.Image(num(row,1), num(row,2), num(row,3), num(row,4), width, height,
                pixels.getRGB(0, 0, width, height, null, 0, width));
        } finally {
            reader.dispose();
        }
    }

    private static void check(String[] row, int expected) {
        if (row.length != expected) throw new IllegalArgumentException("Bad " + row[0] + " entry");
    }

    private static int num(String[] row, int index) { return Integer.parseInt(row[index]); }
    private static int color(String value) { return Integer.parseUnsignedInt(value, 16); }

    private static Ui demo() {
        return new Ui("ServerLayer", List.of(
            new Ui.Box(220, 250, 560, 480, 0xF0243647, 0xF0162430),
            new Ui.Label(265, 330, 0xFF82D5F5, "ServerLayer UI"),
            new Ui.Label(265, 420, 0xFFE3EBEF, "This content came from the server."),
            new Ui.Button(265, 530, 240, 105, 1, "Try button"),
            new Ui.Progress(265, 660, 310, 25, 625, 0xFF1C232C, 0xFF62D6A3),
            new Ui.Countdown(630, 655, 0xFFE3EBEF, 90)));
    }
}
