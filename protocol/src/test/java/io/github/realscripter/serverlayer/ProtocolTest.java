package io.github.realscripter.serverlayer;

import io.github.realscripter.serverlayer.api.Ui;

import java.util.Arrays;

public final class ProtocolTest {
    public static void main(String[] args) throws java.io.IOException {
        checkNewMenuLayers();
        var panel = new Ui.RoundedPanel(100, 100, 800, 700, 0x40112233, 0x80334455,
            0xFF000000, 18, 3, true);
        var rounded = new Ui("Rounded panel", java.util.List.of(panel));
        require(rounded.equals(ContentWire.decode(ContentWire.encode(rounded))));
        var hud = java.util.List.of(new HudWire.Row("Coins: 50", -1), new HudWire.Row("Quest", 450));
        byte[] hudPacket = HudWire.encode(hud);
        if (!HudWire.decode(hudPacket).equals(hud)) throw new AssertionError("HUD round trip failed");
        try {
            HudWire.decode(java.util.Arrays.copyOf(hudPacket, hudPacket.length - 1));
            throw new AssertionError("Truncated HUD packet accepted");
        } catch (java.io.IOException expected) { }
        var label = new MenuLabelWire(java.util.UUID.randomUUID(), 12, "Saldo • €10");
        if (!label.equals(MenuLabelWire.decode(label.encode()))) throw new AssertionError("Label update round trip failed");
        var oldOffer = java.util.UUID.fromString("04ac43fa-130b-4999-81ea-e6775e9cc064");
        var currentOffer = java.util.UUID.fromString("e40af727-7cae-47a5-96f8-25063dd2cac6");
        if (!ContentWire.matchesOffer("loaded/" + currentOffer, "loaded/", currentOffer)
            || ContentWire.matchesOffer("loaded/" + oldOffer, "loaded/", currentOffer)
            || ContentWire.matchesOffer("accept/" + currentOffer, "loaded/", currentOffer)
            || ContentWire.matchesOffer("loaded/" + currentOffer + "a", "loaded/", currentOffer)
            || ContentWire.matchesOffer("loaded/" + currentOffer, "loaded/", null))
            throw new AssertionError("Incorrect confirmation offer binding");
        var menu = new io.github.realscripter.serverlayer.api.Ui("Quest", java.util.List.of(
            new io.github.realscripter.serverlayer.api.Ui.Progress(10, 20, 700, 40, 625, 0xFF222222, 0xFF44EE99),
            new io.github.realscripter.serverlayer.api.Ui.Countdown(10, 60, 0xFFFFFFFF, 90),
            new io.github.realscripter.serverlayer.api.Ui.ItemPreview(100, 160, 100, 100, "minecraft:diamond"),
            new io.github.realscripter.serverlayer.api.Ui.Checkbox(10, 220, 500, 17, "Music", true),
            new io.github.realscripter.serverlayer.api.Ui.ItemPreview(210, 160, 100, 100, "minecraft:paper", "serverlayer:items/badge")));
        if (!ContentWire.decode(ContentWire.encode(menu)).equals(menu))
            throw new AssertionError("Progress and countdown round trip failed");
        try {
            new io.github.realscripter.serverlayer.api.Ui.Progress(0, 0, 100, 20, 1001, -1, -1);
            throw new AssertionError("Invalid progress value accepted");
        } catch (IllegalArgumentException expected) { }
        var tracks = java.util.List.of(
            new io.github.realscripter.serverlayer.api.ServerLayerMedia.Track("minecraft:music.game", 10, 60),
            new io.github.realscripter.serverlayer.api.ServerLayerMedia.Track("serverlayer:music/boss", 20, 90));
        byte[] playlist = PlaylistWire.encode(tracks, true, 45);
        if (!PlaylistWire.decode(playlist).equals(new PlaylistWire.Playlist(tracks, true, 45)))
            throw new AssertionError("Playlist round trip failed");
        for (int n = 0; n < playlist.length; n++) {
            try {
                PlaylistWire.decode(java.util.Arrays.copyOf(playlist, n));
                throw new AssertionError("Truncated playlist accepted");
            } catch (IllegalArgumentException expected) { }
        }
        if (!ContentWire.musicId("minecraft:music.game") || !ContentWire.musicId("serverlayer:music/boss-1")
            || ContentWire.musicId("https://example.invalid/track.ogg")
            || ContentWire.musicId("serverlayer:music/../track")
            || ContentWire.musicId("minecraft:music." + "x".repeat(97)))
            throw new AssertionError("Music identifier validation failed");
        var one = new Handshake(20);
        var two = new Handshake(20);
        byte[] response = Protocol.reply(one.challenge());
        byte[] otherRelease = response.clone();
        otherRelease[6] ^= 1;
        require(!Protocol.matches(one.challenge(), otherRelease));
        require(!Protocol.matches(one.challenge(), new byte[42]));
        one.accept(response, 19);
        require(one.result().join());
        two.accept(response, 19);
        require(!two.result().join());
        var expired = new Handshake(20);
        expired.accept(Protocol.reply(expired.challenge()), 20);
        require(!expired.result().join());

        byte[] challenge = Protocol.challenge();
        byte[] valid = Protocol.reply(challenge);
        require(Protocol.matches(challenge, valid));
        for (int length = 0; length < 100; length++) {
            if (length != valid.length) require(!Protocol.matches(challenge, Arrays.copyOf(valid, length)));
        }
        for (int index = 0; index < valid.length; index++) {
            byte[] changed = valid.clone();
            changed[index] ^= 1;
            require(!Protocol.matches(challenge, changed));
        }
        var failed = new Handshake(20);
        failed.accept(new byte[0], 10);
        failed.accept(Protocol.reply(failed.challenge()), 11);
        require(!failed.result().join());
        System.out.println("Protocol checks passed");
    }

    private static void require(boolean result) {
        if (!result) throw new AssertionError("Protocol check failed");
    }

    private static void checkNewMenuLayers() throws java.io.IOException {
        var choice = new Ui.Choice(0, 0, 500, 120, java.util.List.of(
            new Ui.Option(21, "One"), new Ui.Option(22, "Two")), 1);
        var menu = new Ui("Menu", java.util.List.of(
            new Ui.TextBlock(0, 120, 500, 180, -1, Ui.Align.CENTER, "A wrapped label"),
            new Ui.Tooltip(0, 0, 500, 120, "Details"),
            new Ui.Panel(0, 0, 500, 500, 0xFF101010, 0xFF202020, -1),
            new Ui.Sprite(new Ui.Image(500, 0, 120, 120, 4, 1, new int[]{1, 2, 3, 4}), 2, 4, true),
            choice));
        byte[] encoded = ContentWire.encode(menu);
        if (!java.util.Arrays.equals(encoded, ContentWire.encode(ContentWire.decode(encoded))))
            throw new AssertionError("Expanded menu layer round trip failed");
        try {
            new Ui("Collision", java.util.List.of(choice, new Ui.Button(500, 0, 80, 80, 22, "Collision")));
            throw new AssertionError("Duplicate choice action accepted");
        } catch (IllegalArgumentException expected) { }
        try {
            ContentWire.decode(java.util.Arrays.copyOf(encoded, encoded.length - 1));
            throw new AssertionError("Truncated choice accepted");
        } catch (java.io.IOException expected) { }
    }
}
