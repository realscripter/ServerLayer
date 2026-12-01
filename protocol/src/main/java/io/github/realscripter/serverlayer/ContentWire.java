package io.github.realscripter.serverlayer;

import io.github.realscripter.serverlayer.api.Ui;
import java.io.*;
import java.util.ArrayList;
import java.util.UUID;

public final class ContentWire {
    public static final String READY = "serverlayer:ready";
    public static final String CONTENT = "serverlayer:content";
    public static final String UI = "serverlayer:ui";
    public static final String REFRESH = "serverlayer:refresh";
    public static final String ACTION = "serverlayer:action";
    public static final int CHUNK = 1024;
    public static final int MAX = 131072;
    public static final int MENU_TOKEN_BYTES = 16;
    public static final int MENU_FRAME_MAX = MAX + MENU_TOKEN_BYTES;
    public static final int ARCHIVE_MAX = 400_000_000;
    public static final int REPLACE_DISCONNECT = 1;
    public static final int OPEN_ON_JOIN = 2;
    public static final int HUD = 4;
    public static final int CAMERA = 8;
    public static final int FEEDBACK = 16;
    public static final int MUSIC = 32;
    public static final int PARTICLES = 64;
    public static final int POSITIONAL_SOUND = 128;
    public static final int KNOWN_FLAGS = REPLACE_DISCONNECT | OPEN_ON_JOIN | HUD | CAMERA | FEEDBACK | MUSIC |
        PARTICLES | POSITIONAL_SOUND;

    public static boolean musicId(String id) {
        return id.length() <= 96 && id.matches("(?:minecraft:music[.][a-z0-9_.]+|serverlayer:music/[a-z0-9_-]+)");
    }
    public static final String CONFIG_FULL_PROBE = "prejoin/probe-full";
    public static final String CONFIG_WINDOW = "prejoin/window";
    public static final int FULL_MANIFEST = 3;
    public static final int REQUIRED_FULL_MANIFEST = 4;
    public static final String CONFIG_PROBE = "prejoin/probe";
    public static final String CONFIG_CACHE_PROBE = "prejoin/probe-cache";
    public static final String CONFIG_CACHE_DECISION = "prejoin/decision-cache";
    public static final String CONFIG_DETAILS = "prejoin/details";
    public static final String CONFIG_OFFER = "prejoin/offer";
    public static final String CONFIG_DECISION = "prejoin/decision";
    public static final String CONFIG_CHUNK = "prejoin/chunk";
    public static final String CONFIG_RESULT = "prejoin/result";
    public static final int REQUIRED_MANIFEST = 2;
    public static final int MANIFEST_SIZE = 1 + Integer.BYTES + 1 + 16 + 32;

    static boolean matchesOffer(String action, String prefix, UUID offer) {
        return offer != null && action.length() == prefix.length() + 36
            && action.startsWith(prefix) && action.regionMatches(prefix.length(), offer.toString(), 0, 36);
    }
    private ContentWire() {}

    public static byte[] encode(Ui ui) {
        try {
            var bytes = new ByteArrayOutputStream();
            var out = new DataOutputStream(bytes);
            out.writeUTF(ui.title());
            out.writeShort(ui.layers().size());
            for (Ui.Layer layer : ui.layers()) {
                switch (layer) {
                    case Ui.Box box -> {
                        out.writeByte(1);
                        coords(out, box.x(), box.y(), box.width(), box.height());
                        out.writeInt(box.topArgb());
                        out.writeInt(box.bottomArgb());
                    }
                    case Ui.Label label -> {
                        out.writeByte(2);
                        out.writeShort(label.x());
                        out.writeShort(label.y());
                        out.writeInt(label.argb());
                        out.writeUTF(label.text());
                    }
                    case Ui.Image image -> {
                        out.writeByte(4);
                        coords(out, image.x(), image.y(), image.width(), image.height());
                        out.writeByte(image.pixelWidth());
                        out.writeByte(image.pixelHeight());
                        for (int pixel : image.argb()) out.writeInt(pixel);
                    }
                    case Ui.Progress progress -> {
                        out.writeByte(5);
                        coords(out, progress.x(), progress.y(), progress.width(), progress.height());
                        out.writeShort(progress.value());
                        out.writeInt(progress.trackArgb());
                        out.writeInt(progress.fillArgb());
                    }
                    case Ui.Countdown countdown -> {
                        out.writeByte(6);
                        out.writeShort(countdown.x());
                        out.writeShort(countdown.y());
                        out.writeInt(countdown.argb());
                        out.writeInt(countdown.seconds());
                    }
                    case Ui.ItemPreview preview -> {
                        out.writeByte(preview.modelId().isEmpty() ? 7 : 9);
                        coords(out, preview.x(), preview.y(), preview.width(), preview.height());
                        out.writeUTF(preview.itemId());
                        if (!preview.modelId().isEmpty()) out.writeUTF(preview.modelId());
                    }
                    case Ui.Checkbox checkbox -> {
                        out.writeByte(8);
                        out.writeShort(checkbox.x());
                        out.writeShort(checkbox.y());
                        out.writeShort(checkbox.width());
                        out.writeShort(checkbox.id());
                        out.writeUTF(checkbox.text());
                        out.writeBoolean(checkbox.selected());
                    }
                    case Ui.TextBlock block -> {
                        out.writeByte(10);
                        coords(out, block.x(), block.y(), block.width(), block.height());
                        out.writeInt(block.argb());
                        out.writeByte(block.align().ordinal());
                        out.writeUTF(block.text());
                    }
                    case Ui.Tooltip tooltip -> {
                        out.writeByte(11);
                        coords(out, tooltip.x(), tooltip.y(), tooltip.width(), tooltip.height());
                        out.writeUTF(tooltip.text());
                    }
                    case Ui.RoundedPanel panel -> {
                        out.writeByte(15);
                        coords(out, panel.x(), panel.y(), panel.width(), panel.height());
                        out.writeInt(panel.topArgb());
                        out.writeInt(panel.bottomArgb());
                        out.writeInt(panel.borderArgb());
                        out.writeByte(panel.radius());
                        out.writeByte(panel.borderWidth());
                        out.writeBoolean(panel.replaceBackground());
                    }
                    case Ui.Panel panel -> {
                        out.writeByte(12);
                        coords(out, panel.x(), panel.y(), panel.width(), panel.height());
                        out.writeInt(panel.topArgb());
                        out.writeInt(panel.bottomArgb());
                        out.writeInt(panel.borderArgb());
                    }
                    case Ui.Sprite sprite -> {
                        out.writeByte(13);
                        var sheet = sprite.sheet();
                        coords(out, sheet.x(), sheet.y(), sheet.width(), sheet.height());
                        out.writeByte(sheet.pixelWidth());
                        out.writeByte(sheet.pixelHeight());
                        for (int pixel : sheet.argb()) out.writeInt(pixel);
                        out.writeByte(sprite.frames());
                        out.writeByte(sprite.ticksPerFrame());
                        out.writeBoolean(sprite.loop());
                    }
                    case Ui.Choice choice -> {
                        out.writeByte(14);
                        coords(out, choice.x(), choice.y(), choice.width(), choice.height());
                        out.writeByte(choice.options().size());
                        out.writeByte(choice.selected());
                        for (var option : choice.options()) {
                            out.writeShort(option.id());
                            out.writeUTF(option.label());
                        }
                    }
                    case Ui.Button button -> {
                        out.writeByte(3);
                        coords(out, button.x(), button.y(), button.width(), button.height());
                        out.writeShort(button.id());
                        out.writeUTF(button.text());
                    }
                }
            }
            byte[] data = bytes.toByteArray();
            if (data.length > MAX) throw new IllegalArgumentException("UI is too large");
            return data;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static void coords(DataOutputStream out, int x, int y, int width, int height) throws IOException {
        out.writeShort(x);
        out.writeShort(y);
        out.writeShort(width);
        out.writeShort(height);
    }

    public static Ui decode(byte[] data) throws IOException {
        if (data.length > MAX) throw new IOException("UI is too large");
        var in = new DataInputStream(new ByteArrayInputStream(data));
        String title = in.readUTF();
        int count = in.readUnsignedShort();
        if (count > 128) throw new IOException("Too many UI layers");
        var layers = new ArrayList<Ui.Layer>(count);
        for (int i = 0; i < count; i++) {
            int type = in.readUnsignedByte();
            int x = in.readUnsignedShort();
            int y = in.readUnsignedShort();
            layers.add(switch (type) {
                case 1 -> new Ui.Box(x, y, in.readUnsignedShort(), in.readUnsignedShort(), in.readInt(), in.readInt());
                case 2 -> new Ui.Label(x, y, in.readInt(), in.readUTF());
                case 3 -> new Ui.Button(x, y, in.readUnsignedShort(), in.readUnsignedShort(), in.readUnsignedShort(), in.readUTF());
                case 4 -> image(in, x, y);
                case 5 -> new Ui.Progress(x, y, in.readUnsignedShort(), in.readUnsignedShort(),
                    in.readUnsignedShort(), in.readInt(), in.readInt());
                case 6 -> new Ui.Countdown(x, y, in.readInt(), in.readInt());
                case 7 -> new Ui.ItemPreview(x, y, in.readUnsignedShort(), in.readUnsignedShort(), in.readUTF());
                case 9 -> new Ui.ItemPreview(x, y, in.readUnsignedShort(), in.readUnsignedShort(), in.readUTF(), in.readUTF());
                case 8 -> {
                    int width = in.readUnsignedShort(), id = in.readUnsignedShort();
                    String label = in.readUTF();
                    int selected = in.readUnsignedByte();
                    if (selected > 1) throw new IOException("Invalid checkbox state");
                    yield new Ui.Checkbox(x, y, width, id, label, selected == 1);
                }
                case 10 -> {
                    int width = in.readUnsignedShort(), height = in.readUnsignedShort(), argb = in.readInt();
                    int align = in.readUnsignedByte();
                    if (align > 2) throw new IOException("Invalid text alignment");
                    yield new Ui.TextBlock(x, y, width, height, argb, Ui.Align.values()[align], in.readUTF());
                }
                case 11 -> new Ui.Tooltip(x, y, in.readUnsignedShort(), in.readUnsignedShort(), in.readUTF());
                case 12 -> new Ui.Panel(x, y, in.readUnsignedShort(), in.readUnsignedShort(), in.readInt(), in.readInt(), in.readInt());
                case 13 -> {
                    Ui.Image sheet = image(in, x, y);
                    int frames = in.readUnsignedByte(), ticks = in.readUnsignedByte(), loop = in.readUnsignedByte();
                    if (loop > 1) throw new IOException("Invalid sprite loop flag");
                    yield new Ui.Sprite(sheet, frames, ticks, loop == 1);
                }
                case 15 -> new Ui.RoundedPanel(x, y, in.readUnsignedShort(), in.readUnsignedShort(),
                    in.readInt(), in.readInt(), in.readInt(), in.readUnsignedByte(), in.readUnsignedByte(), in.readBoolean());
                case 14 -> {
                    int width = in.readUnsignedShort(), height = in.readUnsignedShort();
                    int choices = in.readUnsignedByte(), selected = in.readUnsignedByte();
                    if (choices < 2 || choices > 8) throw new IOException("Invalid option count");
                    var options = new ArrayList<Ui.Option>(choices);
                    for (int choice = 0; choice < choices; choice++)
                        options.add(new Ui.Option(in.readUnsignedShort(), in.readUTF()));
                    yield new Ui.Choice(x, y, width, height, options, selected);
                }
                default -> throw new IOException("Unknown UI layer type");
            });
        }
        if (in.read() != -1) throw new IOException("Trailing UI data");
        return new Ui(title, layers);
    }

    private static Ui.Image image(DataInputStream in, int x, int y) throws IOException {
        int width = in.readUnsignedShort(), height = in.readUnsignedShort();
        int px = in.readUnsignedByte(), py = in.readUnsignedByte();
        if (px < 1 || px > 128 || py < 1 || py > 128 || px * py * 4 > in.available())
            throw new IOException("Invalid texture");
        int[] data = new int[px * py];
        for (int i = 0; i < data.length; i++) data[i] = in.readInt();
        return new Ui.Image(x, y, width, height, px, py, data);
    }

    public static void putToken(java.nio.ByteBuffer data, UUID token) {
        data.putLong(token.getMostSignificantBits()).putLong(token.getLeastSignificantBits());
    }

    public static UUID readToken(java.nio.ByteBuffer data) {
        return new UUID(data.getLong(), data.getLong());
    }
}
