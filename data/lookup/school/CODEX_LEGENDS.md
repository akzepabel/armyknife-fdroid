# Task: translate formula legends to English

Input: `legends.tsv` in this folder. Each line is `id<TAB>German legend`. A legend explains the
letters in one school formula, e.g. `p: Druck (Pa = N/m²); F: Kraft (N); A: Fläche (m²)`.
`topics.tsv` (columns: subject, area, id, title, formula, keys) gives each formula for context.

Write `legends_en.tsv`: same ids, same order, one line per input line, `id<TAB>English legend`.

Rules:
- Translate only the words. Keep every symbol, subscript, unit, number and separator exactly as it is
  (`;`, `:`, brackets, `≈`, `·`, `⁻¹`, `₀` …). Units stay SI (Pa, N, m², J, mol/L, …).
- Decimal commas in numbers become decimal points (`9,81` → `9.81`, `6,022 · 10²³` → `6.022 · 10²³`);
  thousands separators stay as they are.
- Use the usual English school terms: Kathete → leg, Hypotenuse → hypotenuse, Ortsfaktor →
  gravitational field strength, Stoffmenge → amount of substance, Stoffmengenkonzentration → molar
  concentration, Zehnerlogarithmus → common logarithm (log base 10), Gegenkathete → opposite side,
  Ankathete → adjacent side, Normalenvektor → normal vector, Fallbeschleunigung → acceleration due to
  gravity, Wirkungsgrad → efficiency, Bestrahlungsstärke → irradiance, Hauptquantenzahl → principal
  quantum number, Äquivalentdosis → equivalent dose, Energiedosis → absorbed dose.
- German abbreviations become English ones where English uses different symbols only in words:
  `ggT` → GCF, `kgV` → LCM, `Lj` → ly. Do not rename formula symbols (keep `ggT`/`kgV` if they are the
  symbol in the formula column; mention the English name in the text, e.g. `ggT (GCF): greatest common factor`).
- Plain, short English. No added explanations.

Do not change any other file. Print the number of lines written at the end.
