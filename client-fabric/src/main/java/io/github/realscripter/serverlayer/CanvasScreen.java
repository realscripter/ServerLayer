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
    private final IntConsumer action;
    private final IdentityHashMap<Ui.Image, Identifier> textures = new IdentityHashMap<>();

    CanvasScreen(Ui model, IntConsumer action) {
        super(Component.literal(model.title()));
        this.model = model;
        this.action = action;
    }

    @Override protected void init() {
        for (var layer : model.layers()) {
            if (layer instanceof Ui.Image image && !textures.containsKey(image)) createTexture(image);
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
        graphics.enableScissor(0, 0, width, Math.max(0, height - ProtectedControls.FOOTER));
        for (var layer : model.layers()) {
            switch (layer) {
                case Ui.Box box -> graphics.fillGradient(x(box.x()), y(box.y()), x(box.x() + box.width()),
                    y(box.y() + box.height()), box.topArgb(), box.bottomArgb());
                case Ui.Label label -> graphics.text(font, label.text(), x(label.x()), y(label.y()), label.argb());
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
                case Ui.Button button -> { }
            }
        }
        graphics.disableScissor();
        super.extractRenderState(graphics, mx, my, tick);
    }
}
