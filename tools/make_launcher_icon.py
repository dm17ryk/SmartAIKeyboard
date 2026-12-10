"""Builds the Typegrain brand companions: flat vector SVGs and the avatar.

The colour icon is Dmitry's raster artwork. Its master is docs/brand/logos/typegrain-icon-master.png
(1254 x 1254, the Sky tone): a key cluster on a dark navy background, with two light keys stacked on
the left, the space bar under them and a big ISO Enter on the right that carries "Tg" on its upper
face and a return arrow in its lower stem. Never redraw it.

The app's launcher resources and the Play icon come from Dmitry's seven-tone icon set in
docs/brand/icons/ (the app uses Sky). This script does NOT write anything under app/ and does not
touch the Play icon or the icon set. It writes:

- logos/launcher-square.svg, logos/launcher-round.svg and logos/typegrain-mark.svg: flat vector
  versions of the cluster, with shapes measured from the master (in master pixels below);
- logos/typegrain-avatar-512.png: a full-bleed crop of the master around the art.

Usage (needs Pillow):
  python tools/make_launcher_icon.py
"""
import html
import math
import os
import sys

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LOGOS = os.path.join(ROOT, 'docs', 'brand', 'logos')
MASTER = os.path.join(LOGOS, 'typegrain-icon-master.png')

MASTER_SIZE = 1254
UNIT = 108 / MASTER_SIZE     # master pixels to the 108 x 108 adaptive-icon grid
ART_LUMA = 60                # brighter than this is art (keys, key sides, Enter); the background is darker
AVATAR_FILL = 0.65           # the avatar is often cut to a circle, so the art keeps room around it

BG_CENTER = '#16242C'        # the vignette near the art, for the flat SVGs
BG_CORNER = '#0C151C'
KEY_FACE, KEY_SIDE = '#E2E2D8', '#7D8681'
MARK_FACE, MARK_SIDE = '#2F3E41', '#172124'    # light keys of the mark, for light surfaces
ENTER_FACE, ENTER_SIDE, ENTER_LEGEND = '#23CAFC', '#0163A3', '#0D1920'

# ---- Geometry measured from the master, in master pixels (edges, not pixel centres) ----

KEY_R = 48
LIGHT_KEYS = [(251, 265, 488, 492), (251, 526, 488, 756), (251, 790, 666, 994)]   # x0, y0, x1, y1
KEY_DEPTH = 33               # the key's side under its face

# Enter: upper part x0..x2, y0..y1; stem x1..x2 down to yb.
ENTER_X0, ENTER_X1, ENTER_X2 = 524, 691, 1003
ENTER_Y0, ENTER_Y1, ENTER_YB = 266, 757, 995
ENTER_R_TOP, ENTER_R_STEP, ENTER_R_BOTTOM, ENTER_R_FILLET = 64, 65, 52, 55
ENTER_STEP_DEPTH, ENTER_DEPTH = 16, 34

T_BAR = (589, 391, 770, 430)         # x0, y0, x1, y1
T_STEM = (657, 702, 618)             # x0, x1, bottom
G_STEM = (885.5, 928, 454)           # x0, x1, top
G_BOWL = (829, 532.5, 74, 83.5)      # outer bowl: cx, cy, rx, ry (it meets the stem below its top)
G_COUNTER = (841, 532, 44, 47)
G_HOOK = (784, 645, 682, 60, 12)     # tail x, top, bottom, outer corner radius, inner corner radius
ARROW = (913.5, 787.25, 820.25, 861, 25.75, 16.5)   # right x, tip x, top y, bar y, head arm, stroke


def u(px):
    return px * UNIT


def fmt(v):
    s = f'{v:.3f}'.rstrip('0').rstrip('.')
    return '0' if s in ('-0', '') else s


def path(*parts):
    """Joins commands and numbers into path data; numbers are master pixels, written in grid units."""
    return ' '.join(fmt(u(p)) if isinstance(p, (int, float)) else p for p in parts)


def arc(rx, ry, large, sweep, x, y):
    return f'A {fmt(u(rx))} {fmt(u(ry))} 0 {large} {sweep} {fmt(u(x))} {fmt(u(y))}'


def corner(r, x, y, convex=True):
    """Circular corner to (x, y) on a clockwise contour; concave corners turn the other way."""
    return arc(r, r, 0, 1 if convex else 0, x, y)


def rr(x0, y0, x1, y1, r):
    """Rounded rectangle with circular corners."""
    return ' '.join((path('M', x0 + r, y0, 'H', x1 - r), corner(r, x1, y0 + r), path('V', y1 - r),
                     corner(r, x1 - r, y1), path('H', x0 + r), corner(r, x0, y1 - r),
                     path('V', y0 + r), corner(r, x0 + r, y0), 'Z'))


def enter(y1, yb):
    """ISO Enter: wide upper part, narrower stem on the right, a concave fillet at the step."""
    x0, x1, x2, y0 = ENTER_X0, ENTER_X1, ENTER_X2, ENTER_Y0
    rt, rs, rb, rf = ENTER_R_TOP, ENTER_R_STEP, ENTER_R_BOTTOM, ENTER_R_FILLET
    return ' '.join((path('M', x0 + rt, y0, 'H', x2 - rt), corner(rt, x2, y0 + rt), path('V', yb - rb),
                     corner(rb, x2 - rb, yb), path('H', x1 + rb), corner(rb, x1, yb - rb),
                     path('V', y1 + rf), corner(rf, x1 - rf, y1, convex=False), path('H', x0 + rs),
                     corner(rs, x0, y1 - rs), path('V', y0 + rt), corner(rt, x0 + rt, y0), 'Z'))


def letter_t():
    """Geometric T: a bar and a stem."""
    bx0, by0, bx1, by1 = T_BAR
    sx0, sx1, bottom = T_STEM
    return path('M', bx0, by0, 'H', bx1, 'V', by1, 'H', sx1, 'V', bottom, 'H', sx0, 'V', by1,
                'H', bx0, 'Z')


def letter_g():
    """Single-storey g: a round bowl on a right stem whose open descender hooks to the left.

    Two contours that do not overlap (the outline and the counter), so the glyph works with the
    even-odd rule both as ink and as a cut-out.
    """
    sx0, sx1, top = G_STEM
    cx, cy, rx, ry = G_BOWL
    ccx, ccy, crx, cry = G_COUNTER
    tail, hook_top, hook_bottom, ro, ri = G_HOOK
    dy = ry * math.sqrt(1 - ((sx0 - cx) / rx) ** 2)   # where the bowl meets the stem's left edge
    outline = ' '.join((path('M', sx1, top, 'V', hook_bottom - ro), corner(ro, sx1 - ro, hook_bottom),
                        path('H', tail, 'V', hook_top, 'H', sx0 - ri),
                        corner(ri, sx0, hook_top - ri, convex=False), path('V', cy + dy),
                        arc(rx, ry, 1, 1, sx0, cy - dy), path('V', top, 'Z')))
    counter = path('M', ccx, ccy + cry) + ' ' + arc(crx, cry, 0, 1, ccx, ccy - cry) + ' ' + \
        arc(crx, cry, 0, 1, ccx, ccy + cry) + ' Z'
    return outline + ' ' + counter


def return_arrow():
    """Outline of a stroked return arrow with round caps and joins, in the Enter's stem.

    The stroke goes down on the right (x=xr, from yt to yh), then left to the tip at xl, where a
    head of two strokes at 45 degrees opens to the right, each reaching d along both axes.
    """
    xr, xl, yt, yh, d, sw = ARROW
    h = sw / 2
    k = h / math.sqrt(2)
    xj = xl + h * (1 + math.sqrt(2))     # where the head meets the bar's edges

    def a(x, y):
        return arc(h, h, 0, 1, x, y)

    return ' '.join((path('M', xr - h, yt), a(xr + h, yt), path('V', yh), a(xr, yh + h),
                     path('H', xj, 'L', xl + d + k, yh + d - k), a(xl + d - k, yh + d + k),
                     path('L', xl - k, yh + k), a(xl - k, yh - k),
                     path('L', xl + d - k, yh - d - k), a(xl + d + k, yh - d + k),
                     path('L', xj, yh - h, 'H', xr - h, 'Z')))


LEGEND = ' '.join((letter_t(), letter_g(), return_arrow()))


def key_layers(face, side):
    """(fill, path data, even-odd) for every layer of the flat cluster, back to front."""
    layers = []
    for x0, y0, x1, y1 in LIGHT_KEYS:
        layers.append((side, rr(x0, y0, x1, y1, KEY_R), False))
        layers.append((face, rr(x0, y0, x1, y1 - KEY_DEPTH, KEY_R), False))
    layers.append((ENTER_SIDE, enter(ENTER_Y1, ENTER_YB), False))
    layers.append((ENTER_FACE, enter(ENTER_Y1 - ENTER_STEP_DEPTH, ENTER_YB - ENTER_DEPTH), False))
    layers.append((ENTER_LEGEND, LEGEND, True))
    return layers


# ---- Text outputs ----

def svg(title, body, defs=''):
    title = html.escape(title, quote=True)
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="108" height="108" viewBox="0 0 108 108" '
            f'role="img" aria-label="{title}">\n<title>{title}</title>\n{defs}{body}\n</svg>\n')


def svg_paths(layers):
    out = []
    for fill, d, evenodd in layers:
        rule = ' fill-rule="evenodd"' if evenodd else ''
        out.append(f'<path fill="{fill}"{rule} d="{d}"/>')
    return '\n'.join(out)


GRADIENT = (f'<defs><radialGradient id="bg" cx="0.5" cy="0.5" r="0.71">'
            f'<stop offset="0" stop-color="{BG_CENTER}"/><stop offset="1" stop-color="{BG_CORNER}"/>'
            f'</radialGradient></defs>\n')
SQUARE_BG = '<rect x="1" y="1" width="106" height="106" rx="25" fill="url(#bg)"/>'
ROUND_BG = '<circle cx="54" cy="54" r="53" fill="url(#bg)"/>'


def launcher_svg(title, background):
    return svg(title, background + '\n' + svg_paths(key_layers(KEY_FACE, KEY_SIDE)), GRADIENT)


def rel(full):
    return os.path.relpath(full, ROOT).replace('\\', '/')


def write(rel_path, text):
    full = os.path.join(ROOT, rel_path)
    with open(full, 'w', encoding='utf-8', newline='\n') as f:
        f.write(text)
    print('wrote', rel_path)


# ---- Rasters from the master ----

def art_mask(master):
    return master.convert('L').point(lambda v: 255 if v > ART_LUMA else 0)


def art_radius(mask):
    """Distance in grid units from the centre to the farthest corner of any art pixel.

    Every row's outermost art pixels are checked at their outer edges, so this is an upper bound.
    """
    c = MASTER_SIZE / 2
    best = 0.0
    w = mask.width
    for y in range(mask.height):
        box = mask.crop((0, y, w, y + 1)).getbbox()
        if box:
            dy = max(abs(y - c), abs(y + 1 - c))
            best = max(best, math.hypot(box[0] - c, dy), math.hypot(box[2] - c, dy))
    return best * UNIT


def write_store_icon(master, bbox, fill, name):
    """Full-bleed square crop around the art, the art spanning `fill` of the side."""
    cx, cy = (bbox[0] + bbox[2]) / 2, (bbox[1] + bbox[3]) / 2
    half = max(bbox[2] - bbox[0], bbox[3] - bbox[1]) / fill / 2
    box = (cx - half, cy - half, cx + half, cy + half)
    if box[0] < 0 or box[1] < 0 or box[2] > MASTER_SIZE or box[3] > MASTER_SIZE:
        sys.exit(f'{name}: the crop {box} leaves the master')
    master.resize((512, 512), Image.LANCZOS, box=box).save(os.path.join(LOGOS, name), optimize=True)
    print('wrote', rel(os.path.join(LOGOS, name)))


def main():
    master = Image.open(MASTER).convert('RGB')
    if master.size != (MASTER_SIZE, MASTER_SIZE):
        sys.exit(f'the master is {master.size}, expected {MASTER_SIZE} square')
    mask = art_mask(master)
    bbox = mask.getbbox()
    print(f'art box {bbox} px, grid {tuple(round(u(v), 2) for v in bbox)}, '
          f'farthest art pixel {art_radius(mask):.2f} from the centre')

    write_store_icon(master, bbox, AVATAR_FILL, 'typegrain-avatar-512.png')
    write('docs/brand/logos/launcher-square.svg', launcher_svg('Typegrain launcher', SQUARE_BG))
    write('docs/brand/logos/launcher-round.svg', launcher_svg('Typegrain round launcher', ROUND_BG))
    write('docs/brand/logos/typegrain-mark.svg', svg('Typegrain logo', svg_paths(key_layers(MARK_FACE, MARK_SIDE))))


if __name__ == '__main__':
    main()
