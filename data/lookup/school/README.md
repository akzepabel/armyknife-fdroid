# Schulhelfer data (school.json)

`app/src/main/assets/lookup/school.json` holds the 158 topics of the Formelsammlung's Mathe, Physik and Chemie tabs:
title and area (German and English), the rule-box formula (TeX), German quoted blocks, English blocks, legends,
sketch and Selbst-rechnen ids. Nothing in it is written by hand; the rules (user, 2026-11-06):

- German quotes are cut word for word, by script, from pinned revisions of school-level Wikibooks books
  (`school_pages.tsv`) and two ZUM Unterrichten pages. A passage with any error is skipped and marked "[…]";
  the credit then says "gekürzt". Pictures get their own credit.
- English text is OpenStax (CC BY 4.0), from its CNXML repos at pinned commits. Where no clean German quote exists,
  an OpenStax passage is translated into German (`tr_*.json`), marked "Übersetzt aus", with the English original
  shown; translations add nothing. `tools/check_tr.py` checks every English excerpt against the source.
- Legends with units (`legends.tsv`, English `legends_en.tsv`, translated by Codex from `CODEX_LEGENDS.md` and
  reviewed) are shown only where a topic has no text in that language.

## Files
- `topics.tsv`: subject, area, id, title, formula, search keys; the order is the app's order.
- `picks_final.tsv`, `glm/norm_*.tsv`: which paragraphs of which page/section to cut ("page § section ¶ paragraphs";
  final picks override GLM's first pass). Reasons for skipped passages are in the `skipped` column.
- `tr_mathe.json`, `tr_physik.json`, `tr_chemie.json`, `tr_ersatz.json`: German translations of OpenStax items
  (`mode` replace/add in tr_ersatz). `en_auto.json`: English items for topics with a German quote.
- `en_titles.tsv`: English titles. `figures.py`: the 14 Geometrie sketches (the app draws them in `SchoolSketch.kt`).
- `tools/`: `index_books.py`, `index_zum.py`, `index_openstax.py` fetch and index the sources into a working folder
  (MediaWiki API with a cache; OpenStax repos shallow-cloned at the commits in `data/sources.tsv`); `build_topics.py`
  cuts the quotes; `build_overview.py` joins everything into `overview.json` and the review page; `build_school.py`
  writes the app's `school.json`; `build_canvas.py` the design canvas boards.

## Rebuild
The caches (`books.json`, `zum.json`, `openstax.json`, the OpenStax clones, ~4 GB) live outside the repo, in
`~/lab/schulhelfer-sources`. Copy these files there, then from that folder:

    python3 -I tools/build_topics.py && python3 -I tools/build_overview.py
    python3 -I tools/check_tr.py
    python3 -I tools/build_school.py <repo>/app/src/main/assets/lookup

`python3 -I data/check_sources.py --only school-wikibooks` reports newer revisions of the quoted pages.
