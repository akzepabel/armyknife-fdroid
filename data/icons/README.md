# Look up pictures

`app/src/main/res/drawable-nodpi/lookup_*.webp` are drawn by `lookup_icons.py`, in the style of the tool pictures
(`tool_*.webp`, from the design canvas's ToolIcon component): a rounded square in the section's colour with a gloss on
top, the object with a soft shadow, a white rim. The tiles on Look up's start take their colours from the same
gradient (`LookupSection.palette`).

    python3 lookup_icons.py LookupIcon.dc.html svg/
    cd svg && for f in *.svg; do inkscape "$f" --export-type=png --export-filename="${f%.svg}.png" -w 384 -h 384; \
      cwebp -q 92 -alpha_q 100 -m 6 "${f%.svg}.png" -o ../../../app/src/main/res/drawable-nodpi/lookup_${f%.svg}.webp; done

`LookupIcon.dc.html` is the canvas component (one picture per section); the SVGs are the same pictures with the drop
shadow spelled out, which Inkscape doesn't draw from feDropShadow. Letters use DejaVu Serif and DejaVu Sans.
`fingers` embeds the app's own DGS "B" hand (`hand_dgs_b.webp`, public domain) with its lines inked; the script
reads it with Pillow.

`tool_travel`, `tool_language`, `tool_household` and `tool_codes` come from `tool_icons.py`, the same way:

    python3 tool_icons.py svg/
    cd svg && for n in travel language household codes; do inkscape "$n.svg" --export-type=png --export-filename="$n.png" -w 384 -h 384; \
      cwebp -q 92 -alpha_q 100 -m 6 "$n.png" -o ../../../app/src/main/res/drawable-nodpi/tool_$n.webp; done
