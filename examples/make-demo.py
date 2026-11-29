from pathlib import Path
from struct import pack
from zipfile import ZipFile, ZIP_DEFLATED
import sys
import zlib

HERE = Path(__file__).resolve().parent

def chunk(tag, data):
    return pack(">I", len(data)) + tag + data + pack(">I", zlib.crc32(tag + data))

size = 64
rows = bytearray()
for y in range(size):
    rows.append(0)
    for x in range(size):
        radius = abs(x - 31.5) + abs(y - 31.5)
        if radius > 30:
            rgba = (0, 0, 0, 0)
        elif radius > 27:
            rgba = (152, 224, 250, 255)
        elif (x + y) % 16 < 8:
            rgba = (42, 113, 153, 255)
        else:
            rgba = (28, 72, 105, 255)
        rows.extend(rgba)
png = b"\x89PNG\r\n\x1a\n"
png += chunk(b"IHDR", pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
png += chunk(b"IDAT", zlib.compress(rows))
png += chunk(b"IEND", b"")

target = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("demo-ui.jar")
target.parent.mkdir(parents=True, exist_ok=True)
with ZipFile(target, "w", ZIP_DEFLATED) as jar:
    jar.write(HERE / "ui.txt", "serverlayer/ui.txt")
    jar.writestr("serverlayer/textures/badge.png", png)
