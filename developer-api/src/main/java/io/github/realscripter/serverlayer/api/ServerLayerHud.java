package io.github.realscripter.serverlayer.api;

import java.util.UUID;

/** Client-owned HUD rows for a server plugin's status. Call on Paper's main thread. */
public interface ServerLayerHud {
    int MAX_ROWS = 5;

    /** Updates the original status row. An empty string clears it. */
    boolean show(UUID player, String text);

    /** Updates row 0–4. Progress uses thousandths, or -1 for text only. */
    boolean showRow(UUID player, int row, String text, int progress);
}
