"""Record framebuffer RGB metrics without altering the source image."""
import argparse
import json
from pathlib import Path
from PIL import Image

parser = argparse.ArgumentParser()
parser.add_argument("image", type=Path)
parser.add_argument("output", type=Path)
args = parser.parse_args()
if args.output.exists():
    raise SystemExit("Refusing to overwrite evidence: " + str(args.output))
with Image.open(args.image) as source:
    rgb = source.convert("RGB")
    extrema = rgb.getextrema()
    result = {"image": str(args.image), "size": rgb.size, "rgbExtrema": extrema,
              "allBlack": all(low == 0 and high == 0 for low, high in extrema)}
args.output.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
print(json.dumps(result))
