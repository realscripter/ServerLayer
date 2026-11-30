package io.github.realscripter.serverlayer;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;

final class PreJoinContentScreen extends Screen {
    private final ClientContent content;
    private final Connection connection;
    private Button accept;
    private Button decline;

    PreJoinContentScreen(ClientContent content, Connection connection) {
        super(Component.literal(ClientContent.promptText("Server content", "Serverinhoud")));
        this.content = content;
        this.connection = connection;
    }

    @Override protected void init() {
        int middle = width / 2;
        int buttonWidth = Math.max(1, Math.min(130, (width - 24) / 2));
        accept = addRenderableWidget(Button.builder(Component.literal(
            ClientContent.promptText("Accept download", "Download toestaan")), button -> content.acceptOffer())
            .bounds(middle - buttonWidth - 4, choiceY(), buttonWidth, 20).build());
        decline = addRenderableWidget(Button.builder(Component.literal(content.requiresDownload()
            ? ClientContent.promptText("Decline and leave", "Weigeren en verlaten")
            : ClientContent.promptText("Skip", "Overslaan")), button -> content.skipOffer())
            .bounds(middle + 4, choiceY(), buttonWidth, 20).build());
        int footerY = Math.min(height - 20, choiceY() + 24);
        addRenderableWidget(Button.builder(Component.translatable("menu.disconnect"), button -> onClose())
            .bounds(middle - 74, footerY, 148, 20).build());
    }

    private int choiceY() { return Math.max(0, Math.min(height - 46, height / 2 + 38)); }

    @Override public void tick() {
        // This screen replaces ConnectScreen, which normally pumps the configuration connection.
        if (connection.isConnected()) connection.tick();
        else connection.handleDisconnection();
    }

    @Override public void onClose() {
        connection.disconnect(Component.translatable("connect.aborted"));
        connection.handleDisconnection();
    }

    @Override public boolean shouldCloseOnEsc() { return false; }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
        boolean asking = content.awaitingConsent();
        accept.visible = accept.active = asking;
        decline.visible = decline.active = asking;
        super.extractRenderState(graphics, mouseX, mouseY, tick);
        if (asking) content.drawConsent(graphics, font, width, choiceY());
        else content.drawProgress(graphics, font, width, height / 2);
    }
}
