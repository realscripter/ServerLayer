package io.github.realscripter.serverlayer.api;

import java.util.ArrayList;
import java.util.List;

/** A rectangle in the normalized 1000 by 1000 server canvas. */
public record UiRect(int x, int y, int width, int height) {
    public static final UiRect CANVAS = new UiRect(0, 0, 1000, 1000);

    public UiRect {
        if (x < 0 || y < 0 || x > 1000 || y > 1000 || width < 0 || height < 0 ||
            width > 1000 - x || height > 1000 - y) throw new IllegalArgumentException("Invalid canvas rectangle");
    }

    public UiRect inset(int amount) {
        if (amount < 0 || amount > Math.min(width, height) / 2)
            throw new IllegalArgumentException("Inset exceeds rectangle");
        return new UiRect(x + amount, y + amount, width - amount * 2, height - amount * 2);
    }

    public UiRect inset(int top, int right, int bottom, int left) {
        if (top < 0 || right < 0 || bottom < 0 || left < 0
            || left > width || right > width - left || top > height || bottom > height - top)
            throw new IllegalArgumentException("Insets exceed rectangle");
        return new UiRect(x + left, y + top, width - left - right, height - top - bottom);
    }

    /** Places a rectangle inside this one using independent horizontal and vertical alignment. */
    public UiRect align(int childWidth, int childHeight, Ui.Align horizontal, Ui.Align vertical) {
        if (childWidth < 0 || childHeight < 0 || childWidth > width || childHeight > height)
            throw new IllegalArgumentException("Child exceeds rectangle");
        return new UiRect(x + offset(width - childWidth, horizontal),
            y + offset(height - childHeight, vertical), childWidth, childHeight);
    }

    private static int offset(int free, Ui.Align align) {
        return switch (align) {
            case LEFT -> 0;
            case CENTER -> free / 2;
            case RIGHT -> free;
        };
    }

    public List<UiRect> rows(int count, int gutter) { return divide(count, gutter, false); }
    public List<UiRect> columns(int count, int gutter) { return divide(count, gutter, true); }

    private List<UiRect> divide(int count, int gutter, boolean horizontal) {
        int size = horizontal ? width : height;
        if (count <= 0 || count > 128 || gutter < 0 || gutter > 1000)
            throw new IllegalArgumentException("Invalid layout");
        int available = size - (count - 1) * gutter;
        if (available < count) throw new IllegalArgumentException("Not enough room for layout");
        var cells = new ArrayList<UiRect>(count);
        for (int index = 0; index < count; index++) {
            int offset = index * available / count + index * gutter;
            int length = (index + 1) * available / count - index * available / count;
            cells.add(horizontal ? new UiRect(x + offset, y, length, height)
                                 : new UiRect(x, y + offset, width, length));
        }
        return List.copyOf(cells);
    }
}
