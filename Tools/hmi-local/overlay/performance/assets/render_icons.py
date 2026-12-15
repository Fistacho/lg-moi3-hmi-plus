"""Render exact Skin2 glyphs on authored picker backgrounds (Pillow, workstation only)."""
import argparse
from io import BytesIO
from pathlib import Path
import struct
import zlib
from PIL import Image, ImageDraw, ImageFilter

HERE = Path(__file__).resolve().parent
S = 168
BADGES = ((1433, 'electrical-background.png', 'electrical.png'),
          (69, 'car-background.png', 'vehicle.png'))


def factory_icon(data, image_id):
    offsets = {struct.unpack_from('<I', data, 56+i*16)[0]: struct.unpack_from('<I', data, 60+i*16)[0]
               for i in range(struct.unpack_from('<I', data, 48)[0])}
    offset = offsets[image_id]
    width, height, mode = struct.unpack_from('<hhh', data, offset+28)
    length = struct.unpack_from('<I', data, offset+12)[0]
    pixels = zlib.decompress(data[offset+36:offset+36+length])
    if mode != 4356 or len(pixels) != width*height*4:
        raise ValueError('Expected a native RGBA icon: '+str(image_id))
    return Image.frombytes('RGBA', (width, height), pixels)


def render(data, image_id, background):
    base = Image.open(BytesIO(background)).convert('RGBA')
    # Keep the connected badge and its edge/shadow; discard isolated generated speckles.
    alpha = base.getchannel('A')
    component = alpha.point(lambda a: 255 if a > 8 else 0)
    ImageDraw.floodfill(component, (base.width//2, base.height//2), 128)
    keep = component.point(lambda a: 255 if a == 128 else 0).filter(ImageFilter.MaxFilter(3))
    base.putalpha(Image.composite(alpha, Image.new('L', base.size), keep))
    badge = base.crop(keep.getbbox()).convert('RGBa').resize((122, 122), Image.Resampling.LANCZOS).convert('RGBA')
    canvas = Image.new('RGBA', (S, S))
    canvas.alpha_composite(badge, (23, 14))
    glyph = factory_icon(data, image_id)
    bounds = glyph.getchannel('A').point(lambda a: 255 if a > 8 else 0).getbbox()
    glyph = glyph.crop(bounds)
    scale = min(76/glyph.width, 68/glyph.height)
    glyph = glyph.convert('RGBa').resize((round(glyph.width*scale), round(glyph.height*scale)), Image.Resampling.LANCZOS).convert('RGBA')
    canvas.alpha_composite(glyph, ((S-glyph.width)//2, 75-glyph.height//2))
    return canvas


def badge_canvas(background):
    base = Image.open(BytesIO(background)).convert('RGBA')
    alpha = base.getchannel('A')
    component = alpha.point(lambda a: 255 if a > 8 else 0)
    ImageDraw.floodfill(component, (base.width//2, base.height//2), 128)
    keep = component.point(lambda a: 255 if a == 128 else 0).filter(ImageFilter.MaxFilter(3))
    base.putalpha(Image.composite(alpha, Image.new('L', base.size), keep))
    badge = base.crop(keep.getbbox()).convert('RGBa').resize((122, 122), Image.Resampling.LANCZOS).convert('RGBA')
    canvas = Image.new('RGBA', (S, S))
    canvas.alpha_composite(badge, (23, 14))
    return canvas


def render_clock(background):
    canvas = badge_canvas(background)
    draw = ImageDraw.Draw(canvas)
    draw.ellipse((55, 46, 113, 104), outline=(250, 250, 246, 255), width=4)
    for x1, y1, x2, y2 in ((84, 51, 84, 56), (108, 75, 103, 75),
                            (84, 99, 84, 94), (60, 75, 65, 75)):
        draw.line((x1, y1, x2, y2), fill=(250, 250, 246, 255), width=3)
    draw.line((84, 75, 84, 59), fill=(250, 250, 246, 255), width=5)
    draw.line((84, 75, 98, 83), fill=(250, 250, 246, 255), width=4)
    draw.ellipse((81, 72, 87, 78), fill=(250, 250, 246, 255))
    return canvas


def render_instrument(background, kind):
    canvas = badge_canvas(background)
    mark = Image.new('RGBA', (S*3, S*3))
    draw = ImageDraw.Draw(mark)
    ink = (250, 250, 246, 255)
    if kind == 'pictureframe':
        draw.rounded_rectangle((155, 150, 349, 300), radius=17, outline=ink, width=12)
        draw.ellipse((273, 174, 305, 206), fill=ink)
        draw.line(((168, 266), (217, 215), (259, 260), (280, 239), (333, 283)), fill=ink, width=12, joint='curve')
    elif kind == 'hmimonitor':
        draw.rounded_rectangle((158, 150, 346, 270), radius=15, outline=ink, width=12)
        draw.line(((173, 224), (209, 224), (231, 189), (261, 237), (284, 208), (330, 208)),
                  fill=ink, width=12, joint='curve')
        draw.line((252, 270, 252, 303), fill=ink, width=12)
        draw.line((211, 303, 293, 303), fill=ink, width=12)
    elif kind == 'launchtimer':
        # Speedometer: open arc, needle swung to the right and the hub.
        draw.arc((150, 140, 354, 344), 135, 405, fill=ink, width=12)
        draw.line((252, 242, 311, 190), fill=ink, width=13, joint='curve')
        draw.ellipse((232, 222, 272, 262), fill=ink)
    else:
        draw.line(((160, 153), (160, 296), (346, 296)), fill=ink, width=11, joint='curve')
        draw.line(((181, 226), (209, 226), (234, 177), (263, 249), (284, 199), (343, 199)),
                  fill=ink, width=12, joint='curve')
        draw.line(((181, 269), (228, 269), (252, 253), (283, 271), (315, 239), (343, 239)),
                  fill=(250, 250, 246, 150), width=9, joint='curve')
    canvas.alpha_composite(mark.resize(canvas.size, Image.Resampling.LANCZOS))
    return canvas


def render_visualizer(data):
    canvas = factory_icon(data, 4225)
    mark = Image.new('RGBA', (168 * 3, 168 * 3))
    draw = ImageDraw.Draw(mark)
    for index, height in enumerate((7, 15, 23, 12)):
        x = (97 + index * 8) * 3
        draw.rounded_rectangle((x, (111 - height) * 3, x + 13, 332),
                               radius=4, fill=(250, 250, 246, 255))
    canvas.alpha_composite(mark.resize(canvas.size, Image.Resampling.LANCZOS))
    return canvas


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--images', type=Path, required=True, help='Factory skin2 images.mcf')
    parser.add_argument('--clock-only', action='store_true')
    parser.add_argument('--visualizer-only', action='store_true')
    parser.add_argument('--instruments-only', action='store_true')
    args = parser.parse_args()
    if args.instruments_only:
        for kind, badge in (('pictureframe', 'electrical'), ('hmimonitor', 'car'), ('signalscope', 'electrical'),
                            ('launchtimer', 'electrical')):
            path = HERE/(kind+'.png')
            render_instrument((HERE/'picker-source'/(badge+'-background.png')).read_bytes(), kind).save(path, optimize=True)
            print(path)
        raise SystemExit(0)
    if args.clock_only:
        path = HERE/'time.png'
        render_clock((HERE/'picker-source/electrical-background.png').read_bytes()).save(path, optimize=True)
        print(path)
        raise SystemExit(0)
    data = args.images.read_bytes()
    if args.visualizer_only:
        render_visualizer(data).save(HERE/'visualizer.png', optimize=True)
        raise SystemExit(0)
    for image_id, background, target in BADGES:
        render(data, image_id, (HERE/'picker-source'/background).read_bytes()).save(HERE/target, optimize=True)
        print(str(HERE/target)+' (Skin2 image '+str(image_id)+')')
