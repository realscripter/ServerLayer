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
            String[] p = line.split("\\|", line.startsWith("rounded-panel|") ? 11 : line.startsWith("sprite|") || line.startsWith("choice|") ? 9 : 8);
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
                case "paragraph" -> {
                    check(p, 8);
                    layers.add(new Ui.TextBlock(num(p,1), num(p,2), num(p,3), num(p,4), color(p[5]),
                        Ui.Align.valueOf(p[6].toUpperCase(java.util.Locale.ROOT)), p[7]));
                }
                case "tooltip" -> {
                    check(p, 6);
                    layers.add(new Ui.Tooltip(num(p,1), num(p,2), num(p,3), num(p,4), p[5]));
                }
                case "rounded-panel" -> {
                    check(p, 11);
                    if (!p[10].equals("true") && !p[10].equals("false")) throw new IOException("Invalid background flag");
                    layers.add(new Ui.RoundedPanel(num(p,1), num(p,2), num(p,3), num(p,4), color(p[5]),
                        color(p[6]), color(p[7]), num(p,8), num(p,9), Boolean.parseBoolean(p[10])));
                }
                case "panel" -> {
                    check(p, 8);
                    layers.add(new Ui.Panel(num(p,1), num(p,2), num(p,3), num(p,4), color(p[5]), color(p[6]), color(p[7])));
                }
                case "choice" -> {
                    check(p, 7);
                    var options = new ArrayList<Ui.Option>();
                    for (String option : p[6].split(";", 9)) {
                        String[] fields = option.split(":", 2);
                        check(fields, 2);
                        options.add(new Ui.Option(Integer.parseInt(fields[0]), fields[1]));
                    }
                    layers.add(new Ui.Choice(num(p,1), num(p,2), num(p,3), num(p,4), options, num(p,5)));
                }
                case "sprite" -> {
                    check(p, 9);
                    if (!p[8].equals("true") && !p[8].equals("false")) throw new IOException("Invalid sprite loop flag");
                    Ui.Image sheet = image(archive, p, 24000 - imagePixels);
                    imagePixels += sheet.pixelWidth() * sheet.pixelHeight();
                    layers.add(new Ui.Sprite(sheet, num(p,6), num(p,7), Boolean.parseBoolean(p[8])));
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
        String filename = row[5];
        if (!filename.matches("[A-Za-z0-9_-]{1,64}\\.(png|jpg|jpeg)")) throw new IOException("Invalid texture filename");
        var entry = archive.getEntry("serverlayer/textures/" + filename);
        if (entry == null || entry.isDirectory()) throw new IOException("Missing texture " + filename);
        byte[] encoded;
        try (var stream = archive.getInputStream(entry)) { encoded = stream.readNBytes(262145); }
        if (encoded.length < 4 || encoded.length > 262144) throw new IOException("Invalid texture file size");

        boolean png = filename.endsWith(".png");
        var header = java.nio.ByteBuffer.wrap(encoded);
        if (png) {
            if (encoded.length < 33 || header.getLong() != 0x89504e470d0a1a0aL ||
                header.getInt() != 13 || header.getInt() != 0x49484452)
                throw new IOException("Texture is not a PNG");
            checkTextureSize(header.getInt(), header.getInt(), pixelBudget);
        } else if (Short.toUnsignedInt(header.getShort()) != 0xFFD8 ||
                   Byte.toUnsignedInt(header.get()) != 0xFF) {
            throw new IOException("Texture is not a JPEG");
        }

        var readers = javax.imageio.ImageIO.getImageReadersByFormatName(png ? "PNG" : "JPEG");
        if (!readers.hasNext()) throw new IOException("Texture decoder unavailable");
        var reader = readers.next();
        try (var input = new javax.imageio.stream.MemoryCacheImageInputStream(new ByteArrayInputStream(encoded))) {
            reader.setInput(input, true, true);
            int width = reader.getWidth(0), height = reader.getHeight(0);
            checkTextureSize(width, height, pixelBudget);
            var pixels = reader.read(0);
            return new Ui.Image(num(row,1), num(row,2), num(row,3), num(row,4), width, height,
                pixels.getRGB(0, 0, width, height, null, 0, width));
        } finally {
            reader.dispose();
        }
    }

    private static void checkTextureSize(int width, int height, int pixelBudget) throws IOException {
        if (width < 1 || height < 1 || width > 128 || height > 128 || width * height > pixelBudget)
            throw new IOException("Texture dimensions or total pixel budget exceeded");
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
