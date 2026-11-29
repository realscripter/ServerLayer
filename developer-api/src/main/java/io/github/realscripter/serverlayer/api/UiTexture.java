package io.github.realscripter.serverlayer.api;

/** In-memory pixels only. This type has no file or URL loader. */
public final class UiTexture {
    private final int width;
    private final int height;
    private final int[] pixels;

    public UiTexture(int width, int height, int[] argb) {
        if (width < 1 || width > 128 || height < 1 || height > 128 ||
            argb.length != width * height) throw new IllegalArgumentException("Invalid UI texture");
        this.width = width;
        this.height = height;
        this.pixels = argb.clone();
    }

    public Ui.Image fit(UiRect bounds) {
        return new Ui.Image(bounds.x(), bounds.y(), bounds.width(), bounds.height(), width, height, pixels);
    }
}
