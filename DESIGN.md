# Army Knife design principles

The canvas (https://claude.ai/artifact/DcT22Whjo4JbYAKzD8zNrB) shows what each screen looks like. This file sets the rules every screen follows. Each rule can be checked by measuring.

## 1. One grid, one rhythm
- Every distance is a multiple of 4 dp, usually **4 · 8 · 12 · 16 · 24 · 32**. 2 dp is allowed only for hairlines and optical nudges.
- Screen gutter: **16 dp**. Gap between tiles and between cards: **12 dp**, both across and down. Gap between items inside a card: **8 dp**.
- Padding inside a card or a tile: **16 dp**.

## 2. The same thing has the same size
- Tiles in a grid share one height (`UniformHeight`). A tile never sits alone at a different height.
- Primary buttons are **56 dp** tall. Secondary controls, icon buttons, tabs and pickers are **48 dp**. Keys are one height per keypad.
- Two buttons side by side are equally wide.

## 3. Symmetry and alignment
- Items in a row share a baseline. Tile titles in one row line up even when their status lines differ in length. Text of different sizes side by side (a number and its unit, a name and its time) aligns by baseline, never by box edge plus padding.
- The hero (a dial, a big number, a coin) is centred on the screen's axis. Pairs mirror each other around that axis.
- One control has one text size. When a label has to shrink, every label in that control shrinks with it.

## 4. A fixed frame: nothing wobbles
- Header row: 48 dp at the same height on every screen. Content starts **16 dp** below it, the same as the side gutter.
- Top controls never move or resize when values change (your rule from the Sun screen).
- Tapping changes content, never the layout: lists don't scroll, and cards fold rather than vanish (the list rules from 2026-10-24).
- Lists with an info card behave the same everywhere: picking an entry shows it in the card and opens the card to full size, without scrolling the list. A tap on the folded card opens it and brings the list back to its top, so the entry's extra panes (an airport's runways) sit right under it.

## 5. Same job, same place
- Header: back on the left, then the tool's own switcher (tabs or a picker), or the tool's name if it has no switcher; at most two actions on the right.
- The primary action sits at the bottom, in thumb reach, 56 dp tall, above the 16 dp bottom margin.
- Share sits at the top right of the card it shares. On picker screens it sits right beside the picker (the user's rule from 2026-10-22).
- A usage hint is one line of `small` muted text, directly under the thing it explains. No pill around it.

## 6. Type from the scale
- Styles come from `AppType`. A style may be resized only to a size on the ramp **10 · 11 · 12 · 13 · 14 · 15 · 16 · 18 · 21 · 24 · 28 · 34 · 40 · 48 · 56 · 64 · 72 · 84**. Numbers use tabular figures.
- Text is never cut off and never wraps in the middle of a number or date. It shrinks to fit, down to a set minimum. 10 and 11 are only for chart axes, map labels and source credits.

## 7. One family of shapes
- Corner radii: **12** (chips, badges, rows inside a card), **20** (inputs, keys, inner boxes), **28** (cards, tiles, displays), plus **pill** (half the height) for buttons, segmented controls and switches. Tiny marks (a Morse dash, a swatch) may use 4.
- A box inside a box uses a radius equal to the outer radius minus the padding.

## 8. Colour
- Neutral surfaces from `AppColors`, plus the tool's one accent. Pictures use the tool pictures' style.
- Every colour is a token and works in light and dark mode. No raw hex values on screens.

## 9. Quiet content
- Numbers plus source lines only, no invented tips. Every string exists in EN and DE, except the Formelsammlung's content (formulas, tables, solve labels), which is sourced German text and not translated.
- Screens are checked at 360 dp width, font scale 1.15 and 480 dpi.

---

## Reality check (2026-10-24, emulator 480 dpi / font 1.15, EN and DE)

Measured on main 93abe0f, then fixed in two PRs: `design-visible-fixes` (the visible breaks) and `design-grid-type` (grid, shapes and type).

| # | Principle | Found | Now |
|---|---|---|---|
| 1 | Grid | Spacing on a 2 dp grid (6, 10, 14, 18, 22 dp very common), odd values about 25 times | Every padding and gap is a multiple of 4 (466 values moved by at most 2 dp; 1–2 dp hairlines kept) |
| 2 | Rhythm | Card gaps 8, 10 or 12 dp | 12 dp (World clock, Sound meter, Spots) |
| 3 | Frame | Content started 10–22 dp below the header | 16 dp on every screen |
| 4 | Header | Five header patterns; Flashlight (no LED), Stopwatch, Compass empty | Switcher, else the tool's name |
| 5 | Symmetry | Level's tabs in three text sizes | `Segmented` gives all labels one size |
| 6 | Same place | Stopwatch buttons mid-screen (72 dp), Spots' Save at the top | Both at the bottom, 56 dp, status/hint right above |
| 7 | Same place | Share in five places | Rule now covers the picker screens; Counter (beside its name) and Decide (no card) left as they are |
| 8 | Hints | Level's hint in a pill | Plain muted text |
| 9 | Baselines | Tile titles drifted with 1- vs 2-line statuses | Statuses share one height per grid |
| 10 | Type | "Unicode characte…" cut off | Section is called "Unicode" |
| 11 | Type | 31 font sizes, 301 overrides | 18 sizes, all on the ramp; 235 overrides (49 that restated a style's own size removed) |
| 12 | Type | A date broken across two lines | Dates never break inside; the range breaks at " – " |
| 13 | Shapes | 18 corner radii | 12 · 20 · 28 · pill, plus 4/8 for tiny marks |
| 14 | Colour | Raw hex colours in 25 files | Not done yet |
| 15 | Frame | Calculator and Timer build their own frame | Not done yet (they look the same as the scaffold) |
| 16 | Baselines | No row in the app aligned by baseline; numbers and units lined up by bottom edge plus padding | Number + unit, name + time, sunrise + day length share baselines |
| 17 | Same size | Chips 40 dp, steppers' buttons off-centre, Dates' controls in four heights | Chips 48; ± buttons as far from the end as from top and bottom; Dates on one grid |
| 18 | Lists | Picking left a folded card folded; Paper sizes and Airports differed | One rule for every Look up list (see 4) |
