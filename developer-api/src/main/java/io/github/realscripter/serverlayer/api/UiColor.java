package io.github.realscripter.serverlayer.api;

public record UiColor(int argb) {
    public static UiColor rgb(int red, int green, int blue) { return rgba(red, green, blue, 255); }

    public static UiColor rgba(int red, int green, int blue, int alpha) {
        if ((red | green | blue | alpha) < 0 || red > 255 || green > 255 || blue > 255 || alpha > 255)
            throw new IllegalArgumentException("Color channels must be between 0 and 255");
        return new UiColor(alpha << 24 | red << 16 | green << 8 | blue);
    }
}
