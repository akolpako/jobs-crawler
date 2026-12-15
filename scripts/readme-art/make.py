"""Writes the banner and the pipeline picture of the README, light and dark, wide and narrow."""
import sys
from pathlib import Path

from txt import path, width

OUT = Path(sys.argv[1])
OUT.mkdir(parents=True, exist_ok=True)

THEMES = {
    'light': dict(accent='#5b45e0', ink='#1f2328', muted='#59636e', tile='#f4f2fe', tile_line='#cfc8f6',
                  tone='#dbd6f8', line='#b8b0ee', logo_mark='#ffffff'),
    'dark': dict(accent='#9383f7', ink='#e6edf3', muted='#9198a1', tile='#1d1b33', tile_line='#4b4390',
                 tone='#36325e', line='#5a5394', logo_mark='#14141c'),
}

SPIDER_LEGS = ('M13 15.5L9.5 12L8 7.5M12.5 17.5L8 16L5 12.5M12.5 20L8 21L5.5 25M13.5 22L11 25.5L10.5 29'
               'M19 15.5L22.5 12L24 7.5M19.5 17.5L24 16L27 12.5M19.5 20L24 21L26.5 25M18.5 22L21 25.5L21.5 29')


def spider(c, colour):
    """The spider of the favicon in its 32 by 32 box, thread included."""
    return (f'<g fill="none" stroke="{colour}" stroke-linecap="round" stroke-linejoin="round">'
            f'<path d="M16 0V11" stroke-width="1.4" stroke-linecap="butt"/>'
            f'<path d="{SPIDER_LEGS}" stroke-width="1.9"/></g>'
            f'<circle cx="16" cy="13.2" r="2.6" fill="{colour}"/>'
            f'<ellipse cx="16" cy="19.8" rx="3.9" ry="4.9" fill="{colour}"/>')


def stage_icon(key, c):
    """The 48 by 48 pictures of ui/src/app/shared/stage-picture, at rest."""
    ink, tone = c['ink'], c['tone']
    g = f'<g fill="none" stroke="{ink}" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">'
    if key == 'collect':
        return (f'<g transform="translate(0 -3.375) scale(1.5)">'
                f'<g fill="none" stroke="{ink}" stroke-linecap="round" stroke-linejoin="round">'
                f'<path d="M16 2.25V11" stroke-width="1.4" stroke-linecap="butt"/>'
                f'<path d="{SPIDER_LEGS}" stroke-width="1.9"/></g>'
                f'<ellipse cx="16" cy="19.8" rx="3.9" ry="4.9" fill="{ink}"/>'
                f'<circle cx="16" cy="13.2" r="2.6" fill="{ink}"/></g>')
    if key == 'evaluate':
        return (f'<g fill="{ink}"><circle cx="17" cy="7" r="1.8"/><circle cx="25" cy="5" r="1.8"/>'
                f'<circle cx="32" cy="8" r="1.8"/></g>'
                f'{g}<path fill="{tone}" d="M8 15H40L28 29V40L20 43V29Z"/></g>')
    if key == 'review':
        return (f'{g}<path fill="{tone}" d="M6 28L12 10H36L42 28V38A2 2 0 0 1 40 40H8A2 2 0 0 1 6 38Z"/>'
                f'<path d="M6 28H16L18 33H30L32 28H42M17 16H31M15 21.5H33"/></g>')
    if key == 'prepare':
        return (f'{g}<path fill="{tone}" d="M10 5H26L34 13V43H10Z"/>'
                f'<path d="M26 5V13H34M15 21H29M15 27H27M15 33H22"/>'
                f'<path fill="{tone}" d="M28 44L30 36.5L40.5 26L45 30.5L34.5 41Z"/></g>')
    return (f'{g}<path fill="{tone}" d="M44 6L4 22L19 28L25 43Z"/><path d="M44 6L19 28"/>'
            f'<path d="M5 36L11 33M9 43L14 39"/></g>')


STAGES = [
    ('collect', 'Collect', 'Searches your sites', None),
    ('evaluate', 'Evaluate', 'AI scores, with reasons', None),
    ('review', 'Review', 'Shortlist or reject', None),
    ('prepare', 'Prepare', 'Fit your CV', 'optional'),
    ('applied', 'Applied', 'Track the answers', None),
]


def tile(x, y, size, key, c, optional):
    dash = ' stroke-dasharray="7 6"' if optional else ''
    s = size * 0.62 / 48
    o = (size - 48 * s) / 2
    return (f'<rect x="{x + 1}" y="{y + 1}" width="{size - 2}" height="{size - 2}" rx="{size * 0.2:.1f}" '
            f'fill="{c["tile"]}" stroke="{c["tile_line"]}" stroke-width="2"{dash}/>'
            f'<g transform="translate({x + o:.2f} {y + o:.2f}) scale({s:.4f})">{stage_icon(key, c)}</g>')


def svg(w, h, body, label):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}" '
            f'role="img" aria-label="{label}"><title>{label}</title>{body}</svg>\n')


PIPE_LABEL = ('Collect searches your sites, Evaluate has the AI score each vacancy with reasons, Review is where '
              'you shortlist or reject, Prepare (optional) fits your CV, Applied tracks the answers')


def pipeline_wide(c):
    w, h, col, size = 1280, 232, 256, 104
    parts = []
    for i, (key, name, words, note) in enumerate(STAGES):
        cx = col * i + col / 2
        parts.append(tile(cx - size / 2, 12, size, key, c, note))
        parts.append(f'<path fill="{c["ink"]}" d="{path(name, cx, 166, 31, 600, "middle")}"/>')
        parts.append(f'<path fill="{c["muted"]}" d="{path(words, cx, 202, 22, 450, "middle")}"/>')
        if note:
            parts.append(f'<path fill="{c["accent"]}" d="{path(note, cx, 230, 19, 500, "middle")}"/>')
        if i < len(STAGES) - 1:
            x1, x2, y = cx + size / 2 + 22, cx + col - size / 2 - 22, 12 + size / 2
            parts.append(f'<g fill="none" stroke="{c["line"]}" stroke-width="2.5" stroke-linecap="round" '
                         f'stroke-linejoin="round"><path d="M{x1} {y}H{x2}"/>'
                         f'<path d="M{x2 - 8} {y - 8}L{x2} {y}L{x2 - 8} {y + 8}"/></g>')
    for _, _, words, _ in STAGES:
        assert width(words, 22, 450) < col - 12, words
    return svg(w, h + 6, ''.join(parts), PIPE_LABEL)


def pipeline_narrow(c):
    w, row, size = 720, 132, 96
    parts = []
    for i, (key, name, words, note) in enumerate(STAGES):
        y = 8 + row * i
        parts.append(tile(16, y, size, key, c, note))
        parts.append(f'<path fill="{c["ink"]}" d="{path(name, 148, y + 44, 40, 600)}"/>')
        if note:
            nx = 148 + width(name, 40, 600) + 18
            nw = width(note, 24, 500) + 24
            parts.append(f'<rect x="{nx}" y="{y + 12}" width="{nw:.1f}" height="38" rx="19" fill="none" '
                         f'stroke="{c["accent"]}" stroke-width="2"/>')
            parts.append(f'<path fill="{c["accent"]}" d="{path(note, nx + 12, y + 39, 24, 500)}"/>')
        parts.append(f'<path fill="{c["muted"]}" d="{path(words, 148, y + 88, 32, 450)}"/>')
        if i < len(STAGES) - 1:
            x, y1, y2 = 16 + size / 2, y + size + 8, y + row - 8
            parts.append(f'<g fill="none" stroke="{c["line"]}" stroke-width="2.5" stroke-linecap="round" '
                         f'stroke-linejoin="round"><path d="M{x} {y1}V{y2}"/>'
                         f'<path d="M{x - 6} {y2 - 6}L{x} {y2}L{x + 6} {y2 - 6}"/></g>')
    return svg(w, 8 + row * 4 + size + 8, ''.join(parts), PIPE_LABEL)


NAME = 'jobs-crawler'
SLOGAN = 'Stop wasting time on the wrong jobs'
BANNER_LABEL = f'jobs-crawler: {SLOGAN.lower()}'


def logo(x, y, size, c):
    s = size / 32
    return (f'<g transform="translate({x} {y}) scale({s:.4f})">'
            f'<rect width="32" height="32" rx="7" fill="{c["accent"]}"/>{spider(c, c["logo_mark"])}</g>')


def banner_wide(c):
    w, h, size, gap = 1280, 216, 148, 44
    name_w = width(NAME, 92, 700, -0.01)
    slogan_w = width(SLOGAN, 34, 450)
    block = size + gap + max(name_w, slogan_w)
    x0 = (w - block) / 2
    tx = x0 + size + gap
    y0 = (h - size) / 2
    body = (f'<path d="M{x0 + size / 2} 0V{y0}" stroke="{c["accent"]}" stroke-width="2.6"/>'
            + logo(x0, y0, size, c)
            + f'<path fill="{c["ink"]}" d="{path(NAME, tx - 4, y0 + 82, 92, 700, tracking=-0.01)}"/>'
            + f'<path fill="{c["muted"]}" d="{path(SLOGAN, tx, y0 + 140, 34, 450)}"/>')
    return svg(w, h, body, BANNER_LABEL)


def banner_narrow(c):
    w, h, size, gap = 720, 236, 120, 30
    name_w = width(NAME, 76, 700, -0.01)
    x0 = (w - size - gap - name_w) / 2
    tx = x0 + size + gap
    y0 = 40
    body = (f'<path d="M{x0 + size / 2} 0V{y0}" stroke="{c["accent"]}" stroke-width="2.6"/>'
            + logo(x0, y0, size, c)
            + f'<path fill="{c["ink"]}" d="{path(NAME, tx - 3, y0 + 86, 76, 700, tracking=-0.01)}"/>'
            + f'<path fill="{c["muted"]}" d="{path(SLOGAN, w / 2, y0 + size + 58, 36, 450, "middle")}"/>')
    return svg(w, y0 + size + 76, body, BANNER_LABEL)


for theme, c in THEMES.items():
    (OUT / f'banner-{theme}.svg').write_text(banner_wide(c))
    (OUT / f'banner-narrow-{theme}.svg').write_text(banner_narrow(c))
    (OUT / f'pipeline-{theme}.svg').write_text(pipeline_wide(c))
    (OUT / f'pipeline-narrow-{theme}.svg').write_text(pipeline_narrow(c))
print('written', sorted(p.name for p in OUT.glob('*.svg')))


def social():
    c = dict(THEMES['dark'], tile='#252244', tile_line='#5a5394', tone='#3d3870', line='#6c64a8')
    w, h, size = 1280, 640, 176
    text_w = max(width(NAME, 128, 700, -0.01), width(SLOGAN, 46, 450))
    gap = 48
    x0 = (w - size - gap - text_w) / 2
    tx = x0 + size + gap
    y0 = 84
    parts = [f'<rect width="{w}" height="{h}" fill="#14131f"/>',
             f'<rect y="{h - 10}" width="{w}" height="10" fill="{c["accent"]}"/>',
             f'<path d="M{x0 + size / 2} 0V{y0}" stroke="{c["accent"]}" stroke-width="3"/>',
             logo(x0, y0, size, c),
             f'<path fill="{c["ink"]}" d="{path(NAME, tx - 5, y0 + 104, 128, 700, tracking=-0.01)}"/>',
             f'<path fill="#b4bac4" d="{path(SLOGAN, tx, y0 + 178, 46, 450)}"/>']
    col, tsize, top = (w - 160) / 5, 112, 360
    for i, (key, label, _, note) in enumerate(STAGES):
        cx = 80 + col * i + col / 2
        parts.append(tile(cx - tsize / 2, top, tsize, key, c, note))
        parts.append(f'<path fill="{c["ink"]}" d="{path(label, cx, top + tsize + 58, 40, 600, "middle")}"/>')
        if i < 4:
            x1, x2, y = cx + tsize / 2 + 18, cx + col - tsize / 2 - 18, top + tsize / 2
            parts.append(f'<g fill="none" stroke="{c["line"]}" stroke-width="3" stroke-linecap="round" '
                         f'stroke-linejoin="round"><path d="M{x1} {y}H{x2}"/>'
                         f'<path d="M{x2 - 9} {y - 9}L{x2} {y}L{x2 - 9} {y + 9}"/></g>')
    label = f'jobs-crawler: {SLOGAN.lower()}. Collect, Evaluate, Review, Prepare, Applied'
    return svg(w, h, ''.join(parts), label)


(OUT / 'social-preview.svg').write_text(social())
