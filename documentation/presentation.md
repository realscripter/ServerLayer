# HUD, effects and audio

[Developer Wiki](README.md)

Enable the relevant [feature setting](paper-api.md#enable-features), reload and wait for the player to accept the content.

| Feature | API and limits |
| --- | --- |
| HUD | `ServerLayerHud.show` sets row 0. `showRow` addresses rows 0–4 with up to 48 characters per row. Progress is 0–1000 or -1 for text only. Empty text clears a row. |
| Titles and action bars | `ServerLayerFeedback.notify` takes up to 72 characters and a cue of `NONE`, `NOTICE` or `SUCCESS`. |
| Music | `ServerLayerMedia.playMusic` takes 1–600 seconds, volume 1–100 and a loop flag. `playPlaylist` accepts up to eight tracks with a total time limit of up to 600 seconds. `stopMusic` stops playback. |
| Nearby sounds | `playSpatialCue` plays a preset within 16 blocks in the same world. Volume is 1–100 percent and pitch is 50–150 percent. |
| Particles | `burst` displays 1–32 sparks, smoke, hearts or portal particles around a player. |
| Camera blur | The operator command `/customeffect motionblur <seconds> <strength>` accepts 0.25–30 seconds and strength 1–5. |

Music uses Minecraft’s Music volume. Use a registered `minecraft:music.` ID or a `serverlayer:music/` ID from an active resource pack. Nearby sounds use Blocks volume. Players can mute ServerLayer audio, disable particles or reduce camera motion through the pause menu.
