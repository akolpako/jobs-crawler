"""Text to SVG path data with Host Grotesk (variable, wght 300-800), shaped by HarfBuzz."""
import io
from pathlib import Path
from functools import lru_cache

import uharfbuzz as hb
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

FONT = str(Path(__file__).resolve().parents[2] / 'ui/public/host-grotesk-latin-wght-normal.woff2')
_raw = TTFont(FONT)
_buf = io.BytesIO()
_raw.flavor = None
_raw.save(_buf)
_DATA = _buf.getvalue()
UPEM = 1000


@lru_cache
def _static(weight):
    f = TTFont(io.BytesIO(_DATA))
    return instancer.instantiateVariableFont(f, {'wght': weight})


@lru_cache
def _hbfont(weight):
    face = hb.Face(_DATA)
    font = hb.Font(face)
    font.set_variations({'wght': weight})
    return font


def _shape(text, weight):
    buf = hb.Buffer()
    buf.add_str(text)
    buf.guess_segment_properties()
    hb.shape(_hbfont(weight), buf, {'kern': True, 'liga': True})
    return buf.glyph_infos, buf.glyph_positions


def width(text, size, weight=400, tracking=0.0):
    _, pos = _shape(text, weight)
    return (sum(p.x_advance for p in pos) / UPEM + tracking * len(text)) * size


def path(text, x, y, size, weight=400, anchor='start', tracking=0.0):
    """Path data of `text` with its baseline at y; anchor start, middle or end."""
    w = width(text, size, weight, tracking)
    if anchor == 'middle':
        x -= w / 2
    elif anchor == 'end':
        x -= w
    infos, pos = _shape(text, weight)
    font = _static(weight)
    gs = font.getGlyphSet()
    order = font.getGlyphOrder()
    s = size / UPEM
    pen = SVGPathPen(gs, ntos=lambda v: f'{v:.2f}'.rstrip('0').rstrip('.'))
    cx = 0.0
    for info, p in zip(infos, pos):
        name = order[info.codepoint]
        tp = TransformPen(pen, (s, 0, 0, -s, x + (cx + p.x_offset) * s, y - p.y_offset * s))
        gs[name].draw(tp)
        cx += p.x_advance + tracking * UPEM
    return pen.getCommands()
