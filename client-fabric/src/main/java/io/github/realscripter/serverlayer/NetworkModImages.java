package io.github.realscripter.serverlayer;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

final class NetworkModImages {
    private final List<Image> images;
    private final Identifier[] textures;

    NetworkModImages(NetworkModPackage pack) throws IOException {
        var decoded = new ArrayList<Image>();
        int remaining = 8_388_608;
        for (String name : pack.pngAssets()) {
            byte[] data = pack.asset(name);
            var reader = javax.imageio.ImageIO.getImageReadersByFormatName("PNG").next();
            try (var input = new javax.imageio.stream.MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 4096 || height > 4096 || width * height > remaining) {
                    throw new IOException("Network mod image pixel budget exceeded");
                }
                remaining -= width * height;
                var image = reader.read(0);
                decoded.add(new Image(width, height, image.getRGB(0, 0, width, height, null, 0, width)));
            } finally {
                reader.dispose();
            }
        }
        images = List.copyOf(decoded);
        textures = new Identifier[images.size()];
    }

    void draw(GuiGraphicsExtractor graphics, NetworkModRuntime.Picture picture, int opacity) {
        int index = picture.index();
        if (index < 0 || index >= images.size() || picture.width() <= 0 || picture.height() <= 0
            || picture.width() > 4096 || picture.height() > 4096
            || Math.abs((long) picture.x()) > 8192 || Math.abs((long) picture.y()) > 8192) return;
        Image image = images.get(index);
        var source = picture.source();
        if (source == null) source = new NetworkModRuntime.ImageRegion(0, 0, image.width(), image.height());
        if (source.x() < 0 || source.y() < 0 || source.width() <= 0 || source.height() <= 0
            || (long) source.x() + source.width() > image.width()
            || (long) source.y() + source.height() > image.height()) return;
        if (textures[index] == null) {
            var id = Identifier.fromNamespaceAndPath("serverlayer", "network/" + UUID.randomUUID());
            var pixels = new NativeImage(image.width(), image.height(), false);
            for (int y = 0; y < image.height(); y++) {
                for (int x = 0; x < image.width(); x++) pixels.setPixel(x, y, image.argb()[y * image.width() + x]);
            }
            var texture = new DynamicTexture(() -> "ServerLayer network mod image", pixels);
            try {
                Minecraft.getInstance().getTextureManager().register(id, texture);
                textures[index] = id;
            } catch (RuntimeException failure) {
                texture.close();
                throw failure;
            }
        }
        var pose = graphics.pose();
        pose.pushMatrix();
        try {
            pose.translate(picture.x(), picture.y());
            pose.scale((float) picture.width() / source.width(), (float) picture.height() / source.height());
            graphics.blit(RenderPipelines.GUI_TEXTURED, textures[index], 0, 0, source.x(), source.y(),
                source.width(), source.height(), image.width(), image.height(), (opacity << 24) | 0xFFFFFF);
        } finally {
            pose.popMatrix();
        }
    }

    void close() {
        var manager = Minecraft.getInstance().getTextureManager();
        for (int i = 0; i < textures.length; i++) {
            if (textures[i] != null) {
                manager.release(textures[i]);
                textures[i] = null;
            }
        }
    }

    private record Image(int width, int height, int[] argb) {}
}
