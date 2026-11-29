package io.github.realscripter.serverlayer;

import io.github.realscripter.serverlayer.api.ServerLayerMedia.Track;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class PlaylistWire {
    private static final int MAX_TRACKS = 8;
    record Playlist(List<Track> tracks, boolean repeat, int maxSeconds) {}

    static byte[] encode(List<Track> tracks, boolean repeat, int maxSeconds) {
        if (tracks.isEmpty() || tracks.size() > MAX_TRACKS || maxSeconds < 1 || maxSeconds > 600)
            throw new IllegalArgumentException("Invalid playlist size or duration");
        var buffer = ByteBuffer.allocate(ContentWire.CHUNK);
        buffer.put((byte) tracks.size()).put((byte) (repeat ? 1 : 0)).putShort((short) maxSeconds);
        for (Track track : tracks) {
            validate(track);
            byte[] id = track.soundId().getBytes(StandardCharsets.US_ASCII);
            buffer.put((byte) id.length).put(id).putShort((short) track.seconds()).put((byte) track.volumePercent());
        }
        return java.util.Arrays.copyOf(buffer.array(), buffer.position());
    }

    static Playlist decode(byte[] bytes) {
        if (bytes.length < 4 || bytes.length > ContentWire.CHUNK) throw new IllegalArgumentException("Invalid playlist size");
        var buffer = ByteBuffer.wrap(bytes);
        int count = Byte.toUnsignedInt(buffer.get());
        int repeat = Byte.toUnsignedInt(buffer.get());
        int maxSeconds = Short.toUnsignedInt(buffer.getShort());
        if (count < 1 || count > MAX_TRACKS || repeat > 1 || maxSeconds < 1 || maxSeconds > 600)
            throw new IllegalArgumentException("Invalid playlist header");
        var tracks = new ArrayList<Track>(count);
        for (int i = 0; i < count; i++) {
            if (!buffer.hasRemaining()) throw new IllegalArgumentException("Missing track");
            int length = Byte.toUnsignedInt(buffer.get());
            if (length < 1 || length > 96 || buffer.remaining() < length + 3)
                throw new IllegalArgumentException("Invalid track length");
            byte[] id = new byte[length];
            buffer.get(id);
            Track track = new Track(new String(id, StandardCharsets.US_ASCII),
                Short.toUnsignedInt(buffer.getShort()), Byte.toUnsignedInt(buffer.get()));
            validate(track);
            tracks.add(track);
        }
        if (buffer.hasRemaining()) throw new IllegalArgumentException("Trailing playlist data");
        return new Playlist(List.copyOf(tracks), repeat == 1, maxSeconds);
    }

    private static void validate(Track track) {
        if (!ContentWire.musicId(track.soundId()) || track.seconds() < 1 || track.seconds() > 600 ||
            track.volumePercent() < 1 || track.volumePercent() > 100) throw new IllegalArgumentException("Invalid track");
    }

    private PlaylistWire() {}
}
