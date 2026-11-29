package io.github.realscripter.serverlayer;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

final class ServerMusicTrack extends AbstractSoundInstance implements TickableSoundInstance {
    static final long MAX_FADE = 400_000_000L;
    private final float gain;
    private final long start, end, fade;

    ServerMusicTrack(String id, int percent, boolean loop, long start, long end) {
        super(Identifier.parse(id), SoundSource.MUSIC, RandomSource.create());
        this.start = start;
        this.end = end;
        fade = Math.max(1, Math.min(MAX_FADE, (end - start) / 3));
        gain = percent / 100f;
        pitch = 1;
        looping = loop;
        relative = true;
        attenuation = Attenuation.NONE;
    }

    @Override public boolean canStartSilent() { return true; }

    @Override public boolean isStopped() { return end - System.nanoTime() <= 0; }

    @Override public void tick() {
        long now = System.nanoTime();
        long ramp = Math.min(fade, Math.min(now - start, end - now));
        volume = gain * Math.max(0, ramp) / fade;
    }

    long endsAt() { return end; }
    long fadeStartsAt() { return end - fade; }
}
