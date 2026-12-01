package io.github.realscripter.serverlayer.api;

import java.util.List;
import java.util.Objects;

/** A layered canvas. Coordinates are in thousandths of the content area (0 to 1000). */
public record Ui(String title, List<Layer> layers) {
    public Ui {
        text(title);
        layers = List.copyOf(layers);
        if (layers.size() > 128) throw new IllegalArgumentException("At most 128 layers.");
        var ids = new java.util.HashSet<Integer>();
        int pixels = 0;
        for (var layer : layers) {
            if (layer instanceof Image image) pixels += image.pixelWidth() * image.pixelHeight();
            if (layer instanceof Sprite sprite) pixels += sprite.sheet().pixelWidth() * sprite.sheet().pixelHeight();
            if (layer instanceof Choice choice) {
                for (var option : choice.options())
                    if (!ids.add(option.id())) throw new IllegalArgumentException("Duplicate control id: " + option.id());
            }
            if (layer instanceof Control control && !ids.add(control.id()))
                throw new IllegalArgumentException("Duplicate control id: " + control.id());
        }
        if (pixels > 24000) throw new IllegalArgumentException("UI texture budget exceeded");
    }

    public sealed interface Layer permits Box, Label, Control, Image, Progress, Countdown, ItemPreview, TextBlock, Tooltip, Panel, RoundedPanel, Sprite, Choice { }

    public sealed interface Control extends Layer permits Button, Checkbox {
        int id();
    }

    public record Box(int x, int y, int width, int height, int topArgb, int bottomArgb) implements Layer {
        public Box { bounds(x, y, width, height); }
    }

    public record Label(int x, int y, int argb, String text) implements Layer {
        public Label { bounds(x, y, 0, 0); Ui.text(text); }
    }

    public record Button(int x, int y, int width, int height, int id, String text) implements Control {
        public Button {
            bounds(x, y, width, height);
            if (id < 0 || id > 65535 || width == 0 || height == 0) throw new IllegalArgumentException("Invalid button");
            Ui.text(text);
        }
    }

    /** A bar filled to the given number of thousandths. */
    public record Progress(int x, int y, int width, int height, int value, int trackArgb, int fillArgb) implements Layer {
        public Progress {
            bounds(x, y, width, height);
            if (width == 0 || height == 0 || value < 0 || value > 1000)
                throw new IllegalArgumentException("Invalid progress bar");
        }
    }

    /** A local timer, started when the menu opens. It never triggers a server action. */
    public record Countdown(int x, int y, int argb, int seconds) implements Layer {
        public Countdown {
            bounds(x, y, 0, 0);
            if (seconds < 0 || seconds > 86400) throw new IllegalArgumentException("Invalid countdown");
        }
    }

    public record Checkbox(int x, int y, int width, int id, String text, boolean selected) implements Control {
        public Checkbox {
            bounds(x, y, width, 0);
            if (y == 1000 || width < 1 || id < 0 || id > 65535) throw new IllegalArgumentException("Invalid checkbox");
            Ui.text(text);
        }
    }

    public record ItemPreview(int x, int y, int width, int height, String itemId, String modelId) implements Layer {
        public ItemPreview(int x, int y, int width, int height, String itemId) {
            this(x, y, width, height, itemId, "");
        }

        public ItemPreview {
            bounds(x, y, width, height);
            if (width == 0 || height == 0 || itemId.length() > 80 || !itemId.matches("minecraft:[a-z0-9_]+"))
                throw new IllegalArgumentException("Invalid item preview");
            if (!modelId.isEmpty() && (modelId.length() > 128 ||
                !modelId.matches("[a-z0-9_.-]+:[a-z0-9_-]+(?:/[a-z0-9_-]+)*")))
                throw new IllegalArgumentException("Invalid item preview model");
        }
    }

    public enum Align { LEFT, CENTER, RIGHT }

    public record TextBlock(int x, int y, int width, int height, int argb, Align align, String text) implements Layer {
        public TextBlock { area(x, y, width, height); Objects.requireNonNull(align); Ui.text(text); }
    }

    public record Tooltip(int x, int y, int width, int height, String text) implements Layer {
        public Tooltip { area(x, y, width, height); Ui.text(text); }
    }

    /** Radius and border width are in logical GUI pixels. Colors use independent ARGB alpha. */
    public record RoundedPanel(int x, int y, int width, int height, int topArgb, int bottomArgb,
                               int borderArgb, int radius, int borderWidth, boolean replaceBackground) implements Layer {
        public RoundedPanel {
            area(x, y, width, height);
            if (radius < 0 || radius > 64 || borderWidth < 0 || borderWidth > 16)
                throw new IllegalArgumentException("Invalid rounded panel edge");
        }
    }

    public record Panel(int x, int y, int width, int height, int topArgb, int bottomArgb, int borderArgb) implements Layer {
        public Panel { area(x, y, width, height); }
    }

    /** Plays a horizontal sprite sheet from left to right. */
    public record Sprite(Image sheet, int frames, int ticksPerFrame, boolean loop) implements Layer {
        public Sprite {
            Objects.requireNonNull(sheet);
            if (sheet.width() == 0 || sheet.height() == 0 || frames < 2 || frames > 16 ||
                sheet.pixelWidth() % frames != 0 || ticksPerFrame < 1 || ticksPerFrame > 200)
                throw new IllegalArgumentException("Invalid sprite animation");
        }
    }

    public record Option(int id, String label) {
        public Option {
            if (id < 0 || id > 65535) throw new IllegalArgumentException("Invalid option ID");
            text(label);
        }
    }

    /** A bounded selector. Each option has its own action ID. */
    public record Choice(int x, int y, int width, int height, List<Option> options, int selected) implements Layer {
        public Choice {
            area(x, y, width, height);
            options = List.copyOf(options);
            if (options.size() < 2 || options.size() > 8 || selected < 0 || selected >= options.size())
                throw new IllegalArgumentException("Invalid selector");
        }
    }

    private static void area(int x, int y, int width, int height) {
        bounds(x, y, width, height);
        if (width == 0 || height == 0) throw new IllegalArgumentException("Empty area");
    }

    public record Image(int x, int y, int width, int height, int pixelWidth, int pixelHeight, int[] argb) implements Layer {
        public Image {
            bounds(x, y, width, height);
            if (pixelWidth < 1 || pixelWidth > 128 || pixelHeight < 1 || pixelHeight > 128 ||
                argb.length != pixelWidth * pixelHeight) throw new IllegalArgumentException("Invalid texture dimensions");
            argb = argb.clone();
        }
        @Override public int[] argb() { return argb.clone(); }
    }

    private static void bounds(int x, int y, int width, int height) {
        if (x < 0 || y < 0 || x > 1000 || y > 1000 || width < 0 || height < 0 ||
            width > 1000 - x || height > 1000 - y) throw new IllegalArgumentException("Layer is outside the canvas");
    }

    private static void text(String value) {
        Objects.requireNonNull(value);
        if (value.length() > 256 || value.codePoints().anyMatch(c -> Character.isISOControl(c) || c == 167))
            throw new IllegalArgumentException("Invalid UI text");
    }
}
