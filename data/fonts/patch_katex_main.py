"""KaTeX_Main-Regular with the German umlauts added, for \\text{…} in the school helper's formulas.

The KaTeX fonts (SIL OFL 1.1, Reserved Font Name "KaTeX_Main") have no ä ö ü Ä Ö Ü, so words like
"Lösung" inside \\text{} would lose letters. This adds each one as a composite of the font's own base
letter and its own dieresis glyph (no new outlines) and renames the font, as the OFL requires for a
modified version with a reserved name.

Usage: python3 -I data/fonts/patch_katex_main.py <katex_main_regular.ttf> app/src/main/res/font/school_math_main.ttf
(the input comes from io.github.huarangmeng:latex-fonts-katex 1.7.0, composeResources/…/font/). Needs fontTools.
"""
import sys
from fontTools.ttLib import TTFont
from fontTools.ttLib.tables._g_l_y_f import Glyph, GlyphComponent

NAME = 'ArmyKnifeSchoolMath'
src, dst = sys.argv[1], sys.argv[2]
f = TTFont(src)
glyf, hmtx, cmap = f['glyf'], f['hmtx'], f.getBestCmap()
dier = cmap[0xA8]
dg = glyf[dier]; dg.recalcBounds(glyf)
x_height = glyf[cmap[ord('x')]]; x_height.recalcBounds(glyf)
cap = glyf[cmap[ord('H')]]; cap.recalcBounds(glyf)
lift_cap = cap.yMax - x_height.yMax  # the dieresis sits over lower case; raise it for capitals
for ch, base in zip('äöüÄÖÜ', 'aouAOU'):
    if ord(ch) in cmap: continue
    bname = cmap[ord(base)]; bg = glyf[bname]; bg.recalcBounds(glyf)
    adv = hmtx[bname][0]
    # centre the dieresis over the base letter's ink
    dx = round((bg.xMin + bg.xMax) / 2 - (dg.xMin + dg.xMax) / 2)
    dy = round(lift_cap) if base.isupper() else 0
    g = Glyph(); g.numberOfContours = -1; g.components = []
    for name, x, y in ((bname, 0, 0), (dier, dx, dy)):
        c = GlyphComponent(); c.glyphName = name; c.x, c.y = x, y; c.flags = 0x4 if name == bname else 0  # ROUND_XY_TO_GRID
        g.components.append(c)
    gname = 'uni%04X' % ord(ch)
    glyf[gname] = g
    if gname not in glyf.glyphOrder: glyf.glyphOrder.append(gname)
    hmtx[gname] = (adv, bg.xMin)
    for t in f['cmap'].tables:
        if t.isUnicode(): t.cmap[ord(ch)] = gname
f.setGlyphOrder(list(glyf.glyphOrder))
for r in f['name'].names:
    if r.nameID in (1, 3, 4, 6, 16):
        old = r.toUnicode()
        r.string = old.replace('KaTeX_Main', NAME).replace('KaTeX Main', NAME)
    if r.nameID == 5:
        r.string = r.toUnicode() + '; umlauts added by Army Knife'
f.save(dst)
chk = TTFont(dst).getBestCmap()
print(dst, all(ord(c) in chk for c in 'äöüÄÖÜ'))
