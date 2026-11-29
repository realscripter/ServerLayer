package io.github.realscripter.serverlayer;

import java.util.concurrent.CompletableFuture;

public final class Handshake {
    private final byte[] challenge = Protocol.challenge();
    private final long deadline;
    private final CompletableFuture<Boolean> result = new CompletableFuture<>();

    public Handshake(long deadline) {
        this.deadline = deadline;
    }

    public byte[] challenge() { return challenge.clone(); }
    public CompletableFuture<Boolean> result() { return result.copy(); }

    public void accept(byte[] reply, long now) {
        if (!result.isDone()) result.complete(now - deadline < 0 && Protocol.matches(challenge, reply));
    }

    public void abort() { result.complete(false); }
}
