package io.github.realscripter.serverlayer;

import io.github.realscripter.serverlayer.api.Ui;
import java.util.IdentityHashMap;
import java.util.UUID;
import java.util.function.IntConsumer;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class CanvasScreen extends ProtectedControls.ProtectedScreen {
    private final Ui model;
    private final boolean replaceBackground;
    private final java.util.Map<Ui.RoundedPanel, PanelTexture> roundedTextures = new java.util.HashMap<>();

    private record PanelTexture(Identifier id, int width, int height) {}
    private final String[] labelValues = new String[128];

    void updateLabel(int index, String text) {
        if (index < model.layers().size() && model.layers().get(index) instanceof Ui.Label)
            labelValues[index] = text;
    }

    private final int[] progressValues = new int[128];

    void updateProgress(java.util.Map<Integer, Integer> updates) {
        updates.forEach((index, value) -> {
            if (index < model.layers().size() && model.layers().get(index) instanceof Ui.Progress)
                progressValues[index] = value;
        });
    }
    private final java.util.Map<Ui.Choice, Integer> choiceStates = new java.util.HashMap<>();
    private final java.util.Map<Ui.TextBlock, java.util.List<net.minecraft.util.FormattedCharSequence>> wrappedText = new java.util.HashMap<>();
    private final java.util.function.BooleanSupplier reducedMotion;
    private final UUID handle;
    private final Runnable dismiss;
    private final java.util.Map<Integer, Boolean> checkboxStates = new java.util.HashMap<>();
    private final long openedAt = System.nanoTime();
    private final java.util.Map<Integer, String> countdownLabels = new java.util.HashMap<>();
    private long previousElapsed = -1;
    private final IntConsumer action;
    private final java.util.Map<Ui.ItemPreview, net.minecraft.world.item.ItemStack> itemPreviews = new java.util.HashMap<>();
    private final IdentityHashMap<Ui.Image, Identifier> textures = new IdentityHashMap<>();

    CanvasScreen(Ui model, UUID handle, IntConsumer action, Runnable dismiss, java.util.function.BooleanSupplier reducedMotion) {
        super(Component.literal(model.title()));
        this.model = model;
        replaceBackground = model.layers().stream().anyMatch(layer ->
            layer instanceof Ui.RoundedPanel panel && panel.replaceBackground());
        this.handle = handle;
        this.dismiss = dismiss;
        this.reducedMotion = reducedMotion;
        java.util.Arrays.fill(progressValues, -1);
        this.action = action;
    }

    @Override protected void beforeClose() { dismiss.run(); }

    boolean matches(UUID expected) { return expected.equals(handle); }

    @Override protected void init() {
        releasePanels();
        wrappedText.clear();
        for (var layer : model.layers()) {
            if (layer instanceof Ui.Image image && !textures.containsKey(image)) createTexture(image);
            if (layer instanceof Ui.Sprite sprite && !textures.containsKey(sprite.sheet())) createTexture(sprite.sheet());
            if (layer instanceof Ui.TextBlock block) {
                int maxWidth = Math.max(1, x(block.x() + block.width()) - x(block.x()));
                wrappedText.put(block, font.split(Component.literal(block.text()), maxWidth));
            }
            if (layer instanceof Ui.Choice choice && action != null) {
                int left = x(choice.x()), top = y(choice.y());
                int w = x(choice.x() + choice.width()) - left, h = y(choice.y() + choice.height()) - top;
                if (w > 0 && h > 0) {
                    int current = choiceStates.getOrDefault(choice, choice.selected());
                    addRenderableWidget(Button.builder(choiceLabel(choice, current), button -> {
                        int next = (choiceStates.getOrDefault(choice, choice.selected()) + 1) % choice.options().size();
                        choiceStates.put(choice, next);
                        button.setMessage(choiceLabel(choice, next));
                        action.accept(choice.options().get(next).id());
                    }).bounds(left, top, w, h).build());
                }
            }
            if (layer instanceof Ui.ItemPreview preview)
                itemPreviews.computeIfAbsent(preview, this::createItemPreview);
            if (layer instanceof Ui.Checkbox checkbox && action != null) {
                int x = x(checkbox.x()), y = y(checkbox.y());
                int w = x(checkbox.x() + checkbox.width()) - x;
                int boxSize = net.minecraft.client.gui.components.Checkbox.getBoxSize(font);
                if (w >= boxSize && y + boxSize <= height - ProtectedControls.FOOTER)
                    addRenderableWidget(net.minecraft.client.gui.components.Checkbox.builder(Component.literal(checkbox.text()), font)
                        .pos(x, y).maxWidth(w).selected(checkboxStates.getOrDefault(checkbox.id(), checkbox.selected()))
                        .onValueChange((widget, selected) -> {
                            checkboxStates.put(checkbox.id(), selected);
                            action.accept(checkbox.id());
                        }).build());
            }
            if (layer instanceof Ui.Button button && action != null) {
                int x = x(button.x()), y = y(button.y());
                int w = x(button.x() + button.width()) - x;
                int h = y(button.y() + button.height()) - y;
                if (w > 0 && h > 0)
                    addRenderableWidget(Button.builder(Component.literal(button.text()), clicked -> action.accept(button.id()))
                        .bounds(x, y, w, h).build());
            }
        }
    }

    private static Component choiceLabel(Ui.Choice choice, int selected) {
        return Component.literal(choice.options().get(selected).label() + "  ›");
    }

    private void drawImage(GuiGraphicsExtractor graphics, Ui.Image image, int frame, int frames) {
        Identifier texture = textures.get(image);
        if (texture == null || image.width() == 0 || image.height() == 0) return;
        int px = x(image.x()), py = y(image.y());
        int pw = x(image.x() + image.width()) - px, ph = y(image.y() + image.height()) - py;
        if (pw < 1 || ph < 1) return;
        int frameWidth = image.pixelWidth() / frames;
        var matrix = graphics.pose();
        matrix.pushMatrix();
        matrix.translate(px, py);
        matrix.scale((float) pw / frameWidth, (float) ph / image.pixelHeight());
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, frame * frameWidth, 0f,
            frameWidth, image.pixelHeight(), image.pixelWidth(), image.pixelHeight());
        matrix.popMatrix();
    }

    private net.minecraft.world.item.ItemStack createItemPreview(Ui.ItemPreview preview) {
        var stack = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(Identifier.parse(preview.itemId()))
            .map(net.minecraft.world.item.ItemStack::new).orElse(net.minecraft.world.item.ItemStack.EMPTY);
        if (!stack.isEmpty() && !preview.modelId().isEmpty()) {
            var model = Identifier.parse(preview.modelId());
            var resource = model.withPath("items/" + model.getPath() + ".json");
            if (minecraft.getResourceManager().getResource(resource).isPresent())
                stack.set(net.minecraft.core.component.DataComponents.ITEM_MODEL, model);
        }
        return stack;
    }

    private void createTexture(Ui.Image image) {
        var id = Identifier.fromNamespaceAndPath("serverlayer", "ui/" + UUID.randomUUID());
        var pixels = new NativeImage(image.pixelWidth(), image.pixelHeight(), false);
        int[] data = image.argb();
        for (int row = 0; row < image.pixelHeight(); row++)
            for (int col = 0; col < image.pixelWidth(); col++)
                pixels.setPixel(col, row, data[row * image.pixelWidth() + col]);
        var texture = new DynamicTexture(() -> "ServerLayer canvas image", pixels);
        minecraft.getTextureManager().register(id, texture);
        textures.put(image, id);
    }

    @Override public void removed() {
        for (var texture : textures.values()) minecraft.getTextureManager().release(texture);
        textures.clear();
        releasePanels();
        super.removed();
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics, int mx, int my, float tick) {
        if (!replaceBackground) super.extractBackground(graphics, mx, my, tick);
    }

    private void releasePanels() {
        for (var texture : roundedTextures.values()) minecraft.getTextureManager().release(texture.id());
        roundedTextures.clear();
    }

    private void drawRoundedPanel(GuiGraphicsExtractor graphics, Ui.RoundedPanel panel) {
        int left = x(panel.x()), top = y(panel.y());
        int w = x(panel.x() + panel.width()) - left, h = y(panel.y() + panel.height()) - top;
        if (w <= 0 || h <= 0) return;
        var texture = roundedTextures.computeIfAbsent(panel, key -> bakePanel(key, w, h));
        var pose = graphics.pose();
        pose.pushMatrix();
        try {
            pose.translate(left, top);
            pose.scale((float) w / texture.width(), (float) h / texture.height());
            graphics.blit(RenderPipelines.GUI_TEXTURED, texture.id(), 0, 0, 0f, 0f,
                texture.width(), texture.height(), texture.width(), texture.height());
        } finally {
            pose.popMatrix();
        }
    }

    private PanelTexture bakePanel(Ui.RoundedPanel panel, int w, int h) {
        long count = model.layers().stream().filter(Ui.RoundedPanel.class::isInstance).count();
        double scale = Math.min(2, Math.sqrt(2_000_000.0 / (count * w * h)));
        int tw = Math.max(1, (int) (w * scale)), th = Math.max(1, (int) (h * scale));
        double radius = Math.min(panel.radius(), Math.min(w, h) / 2.0);
        double edge = Math.min(panel.borderWidth(), Math.min(w, h) / 2.0);
        var pixels = new NativeImage(tw, th, false);
        for (int row = 0; row < th; row++) {
            double py = (row + 0.5) * h / th;
            double blend = py / h;
            int fill = mix(panel.topArgb(), panel.bottomArgb(), blend);
            for (int col = 0; col < tw; col++) {
                double px = (col + 0.5) * w / tw;
                double outer = coverage(px, py, w, h, radius, scale);
                double inner = w > 2 * edge && h > 2 * edge
                    ? coverage(px - edge, py - edge, w - 2 * edge, h - 2 * edge, Math.max(0, radius - edge), scale) : 0;
                inner = Math.min(inner, outer);
                pixels.setPixel(col, row, composite(fill, panel.borderArgb(), inner, outer - inner));
            }
        }
        var id = Identifier.fromNamespaceAndPath("serverlayer", "panel/" + UUID.randomUUID());
        var texture = new DynamicTexture(() -> "ServerLayer rounded panel", pixels);
        try {
            minecraft.getTextureManager().register(id, texture);
        } catch (RuntimeException failure) {
            texture.close();
            throw failure;
        }
        return new PanelTexture(id, tw, th);
    }

    private static double coverage(double x, double y, double w, double h, double radius, double scale) {
        double dx = Math.abs(x - w / 2) - (w / 2 - radius);
        double dy = Math.abs(y - h / 2) - (h / 2 - radius);
        double distance = Math.hypot(Math.max(0, dx), Math.max(0, dy)) + Math.min(0, Math.max(dx, dy)) - radius;
        return Math.clamp(0.5 - distance * scale, 0, 1);
    }

    private static int mix(int top, int bottom, double t) {
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int a = (top >>> shift) & 255, b = (bottom >>> shift) & 255;
            result |= (int) Math.round(a + (b - a) * t) << shift;
        }
        return result;
    }

    private static int composite(int fill, int border, double fillCoverage, double borderCoverage) {
        double a = (fill >>> 24) * fillCoverage, b = (border >>> 24) * borderCoverage;
        double total = a + b;
        if (total < 0.5) return 0;
        int result = (int) Math.round(total) << 24;
        for (int shift = 0; shift < 24; shift += 8) {
            result |= (int) Math.round((((fill >>> shift) & 255) * a + ((border >>> shift) & 255) * b) / total) << shift;
        }
        return result;
    }

    private int x(int units) { return units * width / 1000; }
    private int y(int units) { return units * Math.max(0, height - ProtectedControls.FOOTER) / 1000; }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mx, int my, float tick) {
        long elapsed = (System.nanoTime() - openedAt) / 1_000_000_000L;
        if (elapsed != previousElapsed) {
            countdownLabels.clear();
            previousElapsed = elapsed;
        }
        int contentHeight = Math.max(0, height - ProtectedControls.FOOTER);
        Component itemName = null;
        graphics.enableScissor(0, 0, width, contentHeight);
        for (int index = 0; index < model.layers().size(); index++) {
            switch (model.layers().get(index)) {
                case Ui.Box box -> graphics.fillGradient(x(box.x()), y(box.y()), x(box.x() + box.width()),
                    y(box.y() + box.height()), box.topArgb(), box.bottomArgb());
                case Ui.Label label -> graphics.text(font, labelValues[index] == null ? label.text() : labelValues[index], x(label.x()), y(label.y()), label.argb());
                case Ui.Image image -> drawImage(graphics, image, 0, 1);
                case Ui.Sprite sprite -> {
                    long frame = reducedMotion.getAsBoolean() ? 0 :
                        (System.nanoTime() - openedAt) / (50_000_000L * sprite.ticksPerFrame());
                    int visible = sprite.loop() ? (int) (frame % sprite.frames()) : (int) Math.min(frame, sprite.frames() - 1);
                    drawImage(graphics, sprite.sheet(), visible, sprite.frames());
                }
                case Ui.TextBlock block -> {
                    int left = x(block.x()), right = x(block.x() + block.width());
                    int top = y(block.y()), bottom = y(block.y() + block.height());
                    graphics.enableScissor(left, top, right, bottom);
                    for (var line : wrappedText.getOrDefault(block, java.util.List.of())) {
                        if (top + 9 > bottom) break;
                        int textX = switch (block.align()) {
                            case LEFT -> left;
                            case CENTER -> (left + right - font.width(line)) / 2;
                            case RIGHT -> right - font.width(line);
                        };
                        graphics.text(font, line, textX, top, block.argb());
                        top += 10;
                    }
                    graphics.disableScissor();
                }
                case Ui.Tooltip tip -> {
                    if (mx >= x(tip.x()) && mx < x(tip.x() + tip.width()) &&
                        my >= y(tip.y()) && my < y(tip.y() + tip.height())) itemName = Component.literal(tip.text());
                }
                case Ui.RoundedPanel panel -> drawRoundedPanel(graphics, panel);
                case Ui.Panel panel -> {
                    int left = x(panel.x()), top = y(panel.y());
                    int right = x(panel.x() + panel.width()), bottom = y(panel.y() + panel.height());
                    if (right > left && bottom > top) {
                        graphics.fillGradient(left, top, right, bottom, panel.topArgb(), panel.bottomArgb());
                        graphics.outline(left, top, right - left, bottom - top, panel.borderArgb());
                    }
                }
                case Ui.Choice choice -> { }
                case Ui.Progress bar -> {
                    int left = x(bar.x()), top = y(bar.y());
                    int right = x(bar.x() + bar.width()), bottom = y(bar.y() + bar.height());
                    graphics.fill(left, top, right, bottom, bar.trackArgb());
                    int value = progressValues[index] < 0 ? bar.value() : progressValues[index];
                    int fill = ((right - left) * value + 500) / 1000;
                    if (fill > 0) graphics.fill(left, top, left + fill, bottom, bar.fillArgb());
                }
                case Ui.Countdown timer -> {
                    String label = countdownLabels.computeIfAbsent(timer.seconds(), seconds -> {
                        long remaining = Math.max(0, seconds - elapsed);
                        return String.format(java.util.Locale.ROOT, "%02d:%02d", remaining / 60, remaining % 60);
                    });
                    graphics.text(font, label, x(timer.x()), y(timer.y()), timer.argb());
                }
                case Ui.ItemPreview preview -> {
                    var stack = itemPreviews.get(preview);
                    if (stack == null || stack.isEmpty()) continue;
                    int left = x(preview.x()), top = y(preview.y());
                    int w = x(preview.x() + preview.width()) - left;
                    int h = y(preview.y() + preview.height()) - top;
                    int size = Math.min(64, Math.min(w, h));
                    if (size < 1) continue;
                    var matrix = graphics.pose();
                    matrix.pushMatrix();
                    int iconX = left + (w - size) / 2, iconY = top + (h - size) / 2;
                    if (mx >= iconX && mx < iconX + size && my >= iconY && my < iconY + size && my < contentHeight)
                        itemName = stack.getHoverName();
                    matrix.translate(iconX, iconY);
                    matrix.scale(size / 16f, size / 16f);
                    graphics.fakeItem(stack, 0, 0);
                    matrix.popMatrix();
                }
                case Ui.Control control -> { }
            }
        }
        if (itemName != null && contentHeight >= 16 && width > 12) {
            String name = font.plainSubstrByWidth(itemName.getString(), width - 12);
            int textWidth = font.width(name);
            int left = Math.clamp(mx + 8, 4, width - textWidth - 4);
            int top = Math.clamp(my - 17, 3, contentHeight - 13);
            graphics.nextStratum();
            graphics.fill(left - 3, top - 2, left + textWidth + 3, top + 11, 0xF0181023);
            graphics.text(font, name, left, top, 0xFFFFFFFF);
        }
        graphics.disableScissor();
        super.extractRenderState(graphics, mx, my, tick);
    }
}
