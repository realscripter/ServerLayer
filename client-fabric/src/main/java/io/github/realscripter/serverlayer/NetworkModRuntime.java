package io.github.realscripter.serverlayer;

import com.dylibso.chicory.runtime.HostFunction;
import com.dylibso.chicory.runtime.ImportValues;
import com.dylibso.chicory.runtime.Instance;
import com.dylibso.chicory.wasm.Parser;
import com.dylibso.chicory.wasm.types.ValType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class NetworkModRuntime {
    private static final int MAX_PAGES = 64;
    private static final int MAX_INSTRUCTIONS = 25_000;
    private static final int MAX_DRAW_COMMANDS = 512;
    private static final long[] VOID = new long[0];
    private final ArrayList<DrawCommand> commands = new ArrayList<>();
    private final Instance instance;
    private int instructions;
    private long frameStarted;
    private final boolean interactive;
    private final boolean keyboard;
    private final boolean clickable;
    private final boolean scrollable;
    private final boolean pointerMenu;
    private final boolean worldCallback;
    private final boolean tickCallback;

    NetworkModRuntime(NetworkModPackage pack) {
        frameStarted = System.nanoTime();
        var module = Parser.parse(pack.module());
        var exports = module.exportSection();
        boolean menu = false;
        boolean key = false;
        boolean click = false;
        boolean scroll = false;
        boolean hasPointerMenu = false;
        boolean world = false;
        boolean tick = false;
        for (int i = 0; i < exports.exportCount(); i++) {
            var export = exports.getExport(i);
            if (export.exportType() != com.dylibso.chicory.wasm.types.ExternalType.FUNCTION) continue;
            if (export.name().equals("render_menu")) menu = true;
            if (export.name().equals("key_pressed")) key = true;
            if (export.name().equals("click")) click = true;
            if (export.name().equals("scroll")) scroll = true;
            if (export.name().equals("render_menu_pointer")) hasPointerMenu = true;
            if (export.name().equals("world_changed")) world = true;
            if (export.name().equals("tick")) tick = true;
        }
        interactive = menu || hasPointerMenu;
        pointerMenu = hasPointerMenu;
        worldCallback = world;
        tickCallback = tick;
        keyboard = key;
        clickable = click;
        scrollable = scroll;
        if (module.startSection().isPresent() || module.tableSection().tableCount() != 0) {
            throw new IllegalArgumentException("Unsupported network mod start or table section");
        }
        module.memorySection().ifPresent(section -> {
            if (section.memoryCount() > 1) throw new IllegalArgumentException("Multiple memories are unsupported");
            for (int i = 0; i < section.memoryCount(); i++) {
                var limits = section.getMemory(i).limits();
                if (limits.shared() || limits.maximumPages() > MAX_PAGES) {
                    throw new IllegalArgumentException("Network mod must declare at most 64 memory pages");
                }
            }
        });
        var rectangle = new HostFunction("serverlayer", "rect", Collections.nCopies(5, ValType.I32),
            List.of(), (ignored, args) -> {
                if (commands.size() >= MAX_DRAW_COMMANDS) throw new IllegalStateException("Too many HUD draw commands");
                commands.add(new Rectangle((int) args[0], (int) args[1], (int) args[2], (int) args[3], (int) args[4]));
                return VOID;
            });
        var gradient = new HostFunction("serverlayer", "gradient", Collections.nCopies(6, ValType.I32),
            List.of(), (ignored, args) -> {
                if (commands.size() >= MAX_DRAW_COMMANDS) throw new IllegalStateException("Too many HUD draw commands");
                commands.add(new Gradient((int) args[0], (int) args[1], (int) args[2], (int) args[3],
                    (int) args[4], (int) args[5]));
                return VOID;
            });
        var image = new HostFunction("serverlayer", "image", Collections.nCopies(5, ValType.I32),
            List.of(), (ignored, args) -> {
                if (commands.size() >= MAX_DRAW_COMMANDS) throw new IllegalStateException("Too many HUD draw commands");
                commands.add(new Picture((int) args[0], (int) args[1], (int) args[2], (int) args[3], (int) args[4], null));
                return VOID;
            });
        var sprite = new HostFunction("serverlayer", "sprite", Collections.nCopies(9, ValType.I32),
            List.of(), (ignored, args) -> {
                if (commands.size() >= MAX_DRAW_COMMANDS) throw new IllegalStateException("Too many HUD draw commands");
                var source = new ImageRegion((int) args[5], (int) args[6], (int) args[7], (int) args[8]);
                commands.add(new Picture((int) args[0], (int) args[1], (int) args[2],
                    (int) args[3], (int) args[4], source));
                return VOID;
            });
        var clip = new HostFunction("serverlayer", "clip", Collections.nCopies(4, ValType.I32),
            List.of(), (ignored, args) -> {
                if (commands.size() >= MAX_DRAW_COMMANDS) throw new IllegalStateException("Too many HUD draw commands");
                commands.add(new Clip((int) args[0], (int) args[1], (int) args[2], (int) args[3]));
                return VOID;
            });
        var resetClip = new HostFunction("serverlayer", "reset_clip", List.of(), List.of(),
            (ignored, args) -> {
                if (commands.size() >= MAX_DRAW_COMMANDS) throw new IllegalStateException("Too many HUD draw commands");
                commands.add(new ResetClip());
                return VOID;
            });
        var opacity = new HostFunction("serverlayer", "opacity", List.of(ValType.I32), List.of(),
            (ignored, args) -> {
                if (commands.size() >= MAX_DRAW_COMMANDS) throw new IllegalStateException("Too many HUD draw commands");
                commands.add(new Opacity(Math.clamp((int) args[0], 0, 255)));
                return VOID;
            });
        var milliseconds = new HostFunction("serverlayer", "time_ms", List.of(), List.of(ValType.I32),
            (ignored, args) -> new long[] { (int) ((System.nanoTime() - frameStarted) / 1_000_000L) });
        var text = new HostFunction("serverlayer", "text", Collections.nCopies(5, ValType.I32),
            List.of(), (wasm, args) -> {
                if (commands.size() >= MAX_DRAW_COMMANDS) throw new IllegalStateException("Too many HUD draw commands");
                int pointer = (int) args[0], length = (int) args[1];
                var memory = wasm.memory();
                if (pointer < 0 || length < 0 || length > 256 || memory == null
                    || (long) pointer + length > (long) memory.pages() * 65_536) {
                    throw new IllegalArgumentException("Invalid HUD text buffer");
                }
                String label = new String(memory.readBytes(pointer, length), java.nio.charset.StandardCharsets.UTF_8);
                label = label.replaceAll("[\\p{Cntrl}§]", "");
                commands.add(new Text(label, (int) args[2], (int) args[3], (int) args[4]));
                return VOID;
            });
        instructions = MAX_INSTRUCTIONS;
        instance = Instance.builder(module).withStart(false)
            .withImportValues(ImportValues.builder().addFunction(rectangle, gradient, text, image, sprite, clip, resetClip, opacity, milliseconds).build())
            .withUnsafeExecutionListener((instruction, stack) -> {
                if (--instructions < 0) throw new IllegalStateException("Network mod instruction limit reached");
            }).build();
    }

    List<DrawCommand> frame(int width, int height, int tick, boolean menu, int pointerX, int pointerY) {
        commands.clear();
        instructions = MAX_INSTRUCTIONS;
        if (menu && pointerMenu) {
            instance.export("render_menu_pointer").apply(width, height, tick, pointerX, pointerY);
        } else {
            instance.export(menu ? "render_menu" : "render").apply(width, height, tick);
        }
        return List.copyOf(commands);
    }

    boolean interactive() { return interactive; }

    boolean click(int x, int y, int button) {
        if (!clickable) return false;
        runEvent("click", x, y, button);
        return true;
    }

    boolean scroll(int x, int y, int horizontal, int vertical) {
        if (!scrollable) return false;
        runEvent("scroll", x, y, horizontal, vertical);
        return true;
    }

    boolean keyPressed(int key, int modifiers) {
        if (!keyboard) return false;
        instructions = MAX_INSTRUCTIONS;
        commands.clear();
        try {
            return instance.export("key_pressed").apply(key, modifiers)[0] != 0;
        } finally {
            commands.clear();
        }
    }

    void tick(int elapsedTicks) {
        if (tickCallback) runEvent("tick", elapsedTicks);
    }

    void worldChanged(boolean hasWorld) {
        if (worldCallback) runEvent("world_changed", hasWorld ? 1 : 0);
    }

    private void runEvent(String name, long... arguments) {

        instructions = MAX_INSTRUCTIONS;
        commands.clear();
        try {
            instance.export(name).apply(arguments);
        } finally {
            commands.clear();
        }
    }

    sealed interface DrawCommand permits Rectangle, Gradient, Text, Picture, Clip, ResetClip, Opacity {}
    record Opacity(int alpha) implements DrawCommand {}
    record Clip(int left, int top, int right, int bottom) implements DrawCommand {}
    record ResetClip() implements DrawCommand {}
    record Rectangle(int left, int top, int right, int bottom, int argb) implements DrawCommand {}
    record Gradient(int left, int top, int right, int bottom, int topArgb, int bottomArgb) implements DrawCommand {}
    record ImageRegion(int x, int y, int width, int height) {}
    record Picture(int index, int x, int y, int width, int height, ImageRegion source) implements DrawCommand {}
    record Text(String label, int x, int y, int argb) implements DrawCommand {}
}
