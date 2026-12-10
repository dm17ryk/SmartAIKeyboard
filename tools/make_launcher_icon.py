"""Builds the Typegrain launcher icon: brand SVGs, the adaptive-icon vectors and the PNGs.

The icon is a key cluster on the dark brand background: two light keys stacked on the left,
the space bar under them, and a big ISO-like Enter key on the right with a big "Tg" on its upper
face and a small return arrow in its lower stem. The legend is drawn as paths, so no font is needed.

All shapes use the 108 x 108 adaptive-icon grid. The brand SVGs draw the cluster as designed;
the app foreground draws the same cluster scaled by APP_SCALE around the centre, so it stays
inside the 66 dp safe zone of the adaptive-icon masks.

Usage:
  python tools/make_launcher_icon.py          # write the SVGs and the vector drawables
  python tools/make_launcher_icon.py --png    # also render the PNGs (needs Pillow and Chrome or Edge)
"""
import math
import os
import shutil
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LOGOS = os.path.join(ROOT, 'docs', 'brand', 'logos')

DEPTH = 3.5          # how far a key's face sits above its bottom edge
APP_SCALE = 0.775    # cluster scale in the app foreground (fits the 66 dp safe zone)
SAFE_RADIUS = 33.0   # radius of the adaptive-icon safe zone

BG_START, BG_END = '#10191A', '#0A1013'
LIGHT_FACE, LIGHT_SIDE = '#F1F4EB', '#B4BCB3'
MARK_FACE, MARK_SIDE = '#2F3E41', '#172124'    # light keys of the mark, for light surfaces
ENTER_FACE, ENTER_SIDE, ENTER_LEGEND = '#38BDF8', '#0369A1', '#062033'    # Sky

LIGHT_KEYS = [(23, 24, 19, 18, 4), (23, 46, 19, 18, 4), (23, 69, 33, 16, 4)]
ENTER_X0, ENTER_X1, ENTER_X2 = 46, 60, 85
ENTER_Y0, ENTER_Y1, ENTER_YB, ENTER_R = 24, 64, 85, 5


def fmt(v):
    s = f'{v:.3f}'.rstrip('0').rstrip('.')
    return '0' if s in ('-0', '') else s


def path(*parts):
    """Joins commands and numbers into path data with compact numbers."""
    return ' '.join(fmt(p) if isinstance(p, (int, float)) else p for p in parts)


def rr(x, y, w, h, r):
    """Rounded rectangle with quadratic corners."""
    x2, y2 = x + w, y + h
    return path('M', x + r, y, 'H', x2 - r, 'Q', x2, y, x2, y + r, 'V', y2 - r,
                'Q', x2, y2, x2 - r, y2, 'H', x + r, 'Q', x, y2, x, y2 - r,
                'V', y + r, 'Q', x, y, x + r, y, 'Z')


def enter(yb):
    """ISO-like Enter: wide upper part, narrower lower part on the right."""
    x0, x1, x2, y0, y1, r = ENTER_X0, ENTER_X1, ENTER_X2, ENTER_Y0, ENTER_Y1, ENTER_R
    return path('M', x0 + r, y0, 'H', x2 - r, 'Q', x2, y0, x2, y0 + r, 'V', yb - r,
                'Q', x2, yb, x2 - r, yb, 'H', x1 + r, 'Q', x1, yb, x1, yb - r,
                'V', y1 + r, 'Q', x1, y1, x1 - r, y1, 'H', x0 + r, 'Q', x0, y1, x0, y1 - r,
                'V', y0 + r, 'Q', x0, y0, x0 + r, y0, 'Z')


# "Tg" is drawn on a design grid (cap height 12.4, centred at (65.5, 38)) and placed on the
# Enter's upper face scaled by TG_SCALE around TG_CENTER: cap height about 19, x 51.9..79.1,
# y 31.3..55.7, so at least 5.8 units from the face edges and 8 units above the step at y=64.
TG_SCALE = 1.53
TG_CENTER = (65.5, 43.5)


def tg_x(x):
    return TG_CENTER[0] + TG_SCALE * (x - 65.5)


def tg_y(y):
    return TG_CENTER[1] + TG_SCALE * (y - 38)


def letter_t():
    """Bold geometric T, on the design grid: top at y=30, baseline at y=42.4."""
    x0, top, width, bar, stem, base = 56.6, 30, 10, 2.4, 2.7, 42.4
    sl = x0 + (width - stem) / 2
    return path('M', tg_x(x0), tg_y(top), 'H', tg_x(x0 + width), 'V', tg_y(top + bar),
                'H', tg_x(sl + stem), 'V', tg_y(base), 'H', tg_x(sl), 'V', tg_y(top + bar),
                'H', tg_x(x0), 'Z')


def letter_g():
    """Bold single-storey g: an oval bowl on a right stem that ends in a hook to the left.

    Two contours: the outline and the counter. They do not overlap, so the glyph works with
    the even-odd rule both as ink and as a cut-out.
    """
    right, stem, top, bottom = 74.4, 2.7, 33.4, 42.5
    stem_left = right - stem
    cy = (top + bottom) / 2
    orx, ory = 6.3, (bottom - top) / 2          # outer bowl, centred on the stem's left edge
    irx, iry = orx - 2.5, ory - 2.1             # counter
    desc, hook, tail = 46.0, 2.1, 67.0          # descender bottom, hook thickness, tail end
    k = TG_SCALE
    outline = path('M', tg_x(right), tg_y(top), 'V', tg_y(42.6),
                   'Q', tg_x(right), tg_y(desc), tg_x(right - 3.4), tg_y(desc),
                   'H', tg_x(tail), 'V', tg_y(desc - hook), 'H', tg_x(stem_left - 1.1),
                   'Q', tg_x(stem_left), tg_y(desc - hook), tg_x(stem_left), tg_y(desc - hook - 1.1),
                   'V', tg_y(bottom), 'A', orx * k, ory * k, 0, 0, 1, tg_x(stem_left), tg_y(top), 'Z')
    counter = path('M', tg_x(stem_left), tg_y(cy + iry),
                   'A', irx * k, iry * k, 0, 0, 1, tg_x(stem_left), tg_y(cy - iry), 'Z')
    return outline + ' ' + counter


def return_arrow(ax=72.5, ay=72.5, s=5.2, sw=1.5):
    """Outline of a stroked return arrow with round caps and joins, in the Enter's lower stem.

    The stroke goes down on the right (x=ax+s, y from ay-0.45s to ay+0.25s), then left to
    x=ax-s, where a head of two 0.42s strokes at 45 degrees opens to the right.
    """
    h = sw / 2
    k = h / math.sqrt(2)
    d = 0.42 * s / math.sqrt(2)
    xr, xl, yt, yh = ax + s, ax - s, ay - 0.45 * s, ay + 0.25 * s
    xj = xl + h * (1 + math.sqrt(2))     # where the head meets the bar's edges
    arc = ('A', h, h, 0, 0, 1)
    return path('M', xr - h, yt, *arc, xr + h, yt, 'V', yh, *arc, xr, yh + h,
                'H', xj, 'L', xl + d + k, yh + d - k, *arc, xl + d - k, yh + d + k,
                'L', xl - k, yh + k, *arc, xl - k, yh - k,
                'L', xl + d - k, yh - d - k, *arc, xl + d + k, yh - d + k,
                'L', xj, yh - h, 'H', xr - h, 'Z')


LEGEND = ' '.join((letter_t(), letter_g(), return_arrow()))


def key_layers(face, side):
    """(fill, path data, even-odd) for every layer of the cluster, back to front."""
    layers = []
    for x, y, w, h, r in LIGHT_KEYS:
        layers.append((side, rr(x, y, w, h, r), False))
        layers.append((face, rr(x, y, w, h - DEPTH, r), False))
    layers.append((ENTER_SIDE, enter(ENTER_YB), False))
    layers.append((ENTER_FACE, enter(ENTER_YB - DEPTH), False))
    layers.append((ENTER_LEGEND, LEGEND, True))
    return layers


def mono_layers():
    """Silhouette of the cluster in one color, with the Enter legend cut out."""
    keys = ' '.join(rr(*k) for k in LIGHT_KEYS)
    return [('#FFFFFFFF', keys, False), ('#FFFFFFFF', enter(ENTER_YB) + ' ' + LEGEND, True)]


def max_radius():
    """Farthest point of the cluster from the centre (54, 54), from the shapes' corners."""
    best = 0.0
    boxes = [(x, y, x + w, y + h, r) for x, y, w, h, r in LIGHT_KEYS]
    boxes.append((ENTER_X0, ENTER_Y0, ENTER_X2, ENTER_Y1, ENTER_R))
    boxes.append((ENTER_X1, ENTER_Y0, ENTER_X2, ENTER_YB, ENTER_R))
    for x0, y0, x1, y1, r in boxes:
        for (cx, cy), (sx, sy) in (((x0, y0), (1, 1)), ((x1, y0), (-1, 1)),
                                   ((x0, y1), (1, -1)), ((x1, y1), (-1, -1))):
            for i in range(21):     # quadratic corner from (cx+sx*r, cy) to (cx, cy+sy*r)
                t = i / 20
                px = (1 - t) ** 2 * (cx + sx * r) + 2 * (1 - t) * t * cx + t * t * cx
                py = (1 - t) ** 2 * cy + 2 * (1 - t) * t * cy + t * t * (cy + sy * r)
                best = max(best, math.hypot(px - 54, py - 54))
    return best


# ---- SVG ----

def svg_paths(layers, indent=''):
    out = []
    for fill, d, evenodd in layers:
        rule = ' fill-rule="evenodd"' if evenodd else ''
        out.append(f'{indent}<path fill="{fill}"{rule} d="{d}"/>')
    return '\n'.join(out)


def svg(title, body, defs=''):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="108" height="108" viewBox="0 0 108 108" '
            f'role="img" aria-label="{title}">\n<title>{title}</title>\n{defs}{body}\n</svg>\n')


GRADIENT = (f'<defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1">'
            f'<stop offset="0" stop-color="{BG_START}"/><stop offset="1" stop-color="{BG_END}"/>'
            f'</linearGradient></defs>\n')


def launcher_svg(title, background):
    return svg(title, background + '\n' + svg_paths(key_layers(LIGHT_FACE, LIGHT_SIDE)), GRADIENT)


SQUARE_BG = '<rect x="1" y="1" width="106" height="106" rx="25" fill="url(#bg)"/>'
ROUND_BG = '<circle cx="54" cy="54" r="53" fill="url(#bg)"/>'
FULL_BG = '<rect width="108" height="108" fill="url(#bg)"/>'


# ---- Vector drawables ----

def vector(body, extra_ns=''):
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"' + extra_ns + '\n'
            '    android:width="108dp"\n    android:height="108dp"\n'
            '    android:viewportWidth="108"\n    android:viewportHeight="108">\n'
            + body + '</vector>\n')


def vector_group(layers):
    lines = [f'    <group android:pivotX="54" android:pivotY="54"'
             f' android:scaleX="{fmt(APP_SCALE)}" android:scaleY="{fmt(APP_SCALE)}">']
    for fill, d, evenodd in layers:
        rule = ' android:fillType="evenOdd"' if evenodd else ''
        lines.append(f'        <path android:fillColor="{fill}"{rule}\n'
                     f'            android:pathData="{d}" />')
    lines.append('    </group>')
    return '\n'.join(lines) + '\n'


BACKGROUND_XML = vector(
    '    <path android:pathData="M0 0H108V108H0Z">\n'
    '        <aapt:attr name="android:fillColor">\n'
    '            <gradient android:type="linear"\n'
    '                android:startX="0" android:startY="0" android:endX="108" android:endY="108"\n'
    f'                android:startColor="{BG_START}" android:endColor="{BG_END}" />\n'
    '        </aapt:attr>\n'
    '    </path>\n',
    '\n    xmlns:aapt="http://schemas.android.com/aapt"')


def write(rel_path, text):
    full = os.path.join(ROOT, rel_path)
    with open(full, 'w', encoding='utf-8', newline='\n') as f:
        f.write(text)
    print('wrote', rel_path)


# ---- PNG rendering (Chrome or Edge headless, then Pillow) ----

BROWSERS = [r'C:\Program Files\Google\Chrome\Application\chrome.exe',
            r'C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe',
            'google-chrome', 'chromium', 'chrome', 'msedge']


def find_browser():
    for b in BROWSERS:
        if os.path.isfile(b) or shutil.which(b):
            return b
    sys.exit('No Chrome or Edge found for --png')


def render(svg_text, size, browser, tmp):
    """Renders the SVG at 4x the size, then scales it down with Lanczos."""
    from PIL import Image
    big = size * 4
    svg_file = os.path.join(tmp, 'icon.svg')
    html_file = os.path.join(tmp, 'icon.html')
    png_file = os.path.join(tmp, 'icon.png')
    with open(svg_file, 'w', encoding='utf-8') as f:
        f.write(svg_text)
    with open(html_file, 'w', encoding='utf-8') as f:
        f.write(f'<html><body style="margin:0;background:transparent">'
                f'<img src="icon.svg" width="{big}" height="{big}" style="display:block"></body></html>')
    if os.path.exists(png_file):
        os.remove(png_file)
    subprocess.run([browser, '--headless=new', '--disable-gpu', '--hide-scrollbars',
                    '--force-device-scale-factor=1', '--default-background-color=00000000',
                    f'--user-data-dir={os.path.join(tmp, "profile")}',
                    f'--window-size={big},{big}', f'--screenshot={png_file}',
                    'file:///' + html_file.replace('\\', '/')],
                   check=True, capture_output=True, timeout=120)
    img = Image.open(png_file).convert('RGBA').crop((0, 0, big, big))
    return img.resize((size, size), Image.LANCZOS)


DENSITIES = {'mdpi': 48, 'hdpi': 72, 'xhdpi': 96, 'xxhdpi': 144, 'xxxhdpi': 192}


def render_pngs(square, round_, full):
    browser = find_browser()
    with tempfile.TemporaryDirectory() as tmp:
        for density, size in DENSITIES.items():
            for name, text in (('ic_launcher', square), ('ic_launcher_round', round_)):
                rel = os.path.join('app', 'src', 'main', 'res', f'mipmap-{density}', name + '.webp')
                render(text, size, browser, tmp).save(os.path.join(ROOT, rel), 'WEBP', lossless=True)
                print('wrote', rel)
        for name, text in (('google-play-icon-512.png', full), ('typegrain-avatar-512.png', square)):
            render(text, 512, browser, tmp).save(os.path.join(LOGOS, name), optimize=True)
            print('wrote', os.path.join('docs', 'brand', 'logos', name))


def main():
    radius = max_radius()
    print(f'cluster radius {radius:.2f}, in the app {radius * APP_SCALE:.2f} (safe zone {SAFE_RADIUS})')
    if radius * APP_SCALE > SAFE_RADIUS:
        sys.exit('APP_SCALE too large for the safe zone')

    square = launcher_svg('Typegrain launcher', SQUARE_BG)
    round_ = launcher_svg('Typegrain round launcher', ROUND_BG)
    full = launcher_svg('Typegrain store icon', FULL_BG)
    mark = svg('Typegrain logo', svg_paths(key_layers(MARK_FACE, MARK_SIDE)))

    write('docs/brand/logos/launcher-square.svg', square)
    write('docs/brand/logos/launcher-round.svg', round_)
    write('docs/brand/logos/typegrain-mark.svg', mark)
    write('app/src/main/res/drawable/ic_launcher_background.xml', BACKGROUND_XML)
    write('app/src/main/res/drawable/ic_launcher_foreground.xml',
          vector(vector_group(key_layers(LIGHT_FACE, LIGHT_SIDE))))
    write('app/src/main/res/drawable/ic_launcher_monochrome.xml', vector(vector_group(mono_layers())))
    if '--png' in sys.argv:
        render_pngs(square, round_, full)


if __name__ == '__main__':
    main()
