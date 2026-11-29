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
    private final UUID handle;
    private final Runnable dismiss;
    private final java.util.Map<Integer, Boolean> checkboxStates = new java.util.HashMap<>();
    private final long openedAt = System.nanoTime();
    private final java.util.Map<Integer, String> countdownLabels = new java.util.HashMap<>();
    private long previousElapsed = -1;
    private final IntConsumer action;
    private final java.util.Map<Ui.ItemPreview, net.minecraft.world.item.ItemStack> itemPreviews = new java.util.HashMap<>();
    private final IdentityHashMap<Ui.Image, Identifier> textures = new IdentityHashMap<>();

    CanvasScreen(Ui model, UUID handle, IntConsumer action, Runnable dismiss) {
        super(Component.literal(model.title()));
        this.model = model;
        this.handle = handle;
        this.dismiss = dismiss;
        java.util.Arrays.fill(progressValues, -1);
        this.action = action;
    }

    @Override protected void beforeClose() { dismiss.run(); }

    boolean matches(UUID expected) { return expected.equals(handle); }

    @Override protected void init() {
        for (var layer : model.layers()) {
            if (layer instanceof Ui.Image image && !textures.containsKey(image)) createTexture(image);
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
        super.removed();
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
                case Ui.Image image -> {
                    Identifier texture = textures.get(image);
                    if (texture == null || image.width() == 0 || image.height() == 0) continue;
                    int px = x(image.x()), py = y(image.y());
                    int pw = x(image.x() + image.width()) - px, ph = y(image.y() + image.height()) - py;
                    var matrix = graphics.pose();
                    matrix.pushMatrix();
                    matrix.translate(px, py);
                    matrix.scale((float) pw / image.pixelWidth(), (float) ph / image.pixelHeight());
                    graphics.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0f, 0f,
                        image.pixelWidth(), image.pixelHeight(), image.pixelWidth(), image.pixelHeight());
                    matrix.popMatrix();
                }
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
