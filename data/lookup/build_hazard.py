"""build_hazard.py adr.txt hazard.tsv: the hazard identification numbers of the orange plates (ADR 5.3.2.3.2),
code, English, German.

German: the official text, from `pdftotext -layout` of the ADR's Band II (Teile 4-9, with part 5), the Swiss official translation
(ADR 2025: astra.admin.ch/dam/de/sd-web/AujDV2DflXNB/adr-2025-band-2.pdf; the 2021 edition's part 5 came from gefahrgutshop.de).
Section 5.3.2.3.2. ADR 2025 no longer has number 78 (radioactive, corrosive).
English: the ADR's own wording, written in below for the same numbers; the script stops if the two lists differ.
"""
import re, sys

text = open(sys.argv[1], encoding='utf-8').read()
block = text[text.index('5.3.2.3.2   Die in Kapitel'):text.index('5.3.3   Kennzeichen für erwärmte Stoffe')]
de, code = {}, None
for line in block.split('\n')[2:]:
    if re.match(r'^\s*(5\.3-\d+|\d\)\s+Wasser|\d+\.\d+-\d+)\s*', line) or not line.strip():
        continue
    # a number, then its text after two spaces at least ("60 °C)" at a line's start goes on the line before)
    m = re.match(r'^\s+(X?\d{2,3})\s{2,}(.*)$', line)
    if m:
        code = m.group(1)
        de[code] = m.group(2)
    elif code:
        de[code] += ' ' + line.strip()
for c, t in de.items():
    t = re.sub(r'\s*3\)', '', t)                         # the footnote: water only with an expert's consent
    t = re.sub(r'(\w)- (\w)', r'\1\2', t)                # line-break hyphens
    t = re.sub(r'\s*–\s*', ' ', t).strip().rstrip('.')   # the dashes of 30's three cases
    de[c] = re.sub(r'\s+', ' ', t).replace('einschliesslich', 'einschließlich')  # the Swiss translation writes ss

FP = 'flash-point between 23 °C and 60 °C, inclusive'
en = {
    '20': 'asphyxiant gas or gas with no subsidiary hazard',
    '22': 'refrigerated liquefied gas, asphyxiant',
    '223': 'refrigerated liquefied gas, flammable',
    '225': 'refrigerated liquefied gas, oxidizing (fire-intensifying)',
    '23': 'flammable gas',
    '238': 'flammable gas, corrosive',
    '239': 'flammable gas, which can spontaneously lead to violent reaction',
    '25': 'oxidizing (fire-intensifying) gas',
    '26': 'toxic gas',
    '263': 'toxic gas, flammable',
    '265': 'toxic gas, oxidizing (fire-intensifying)',
    '268': 'toxic gas, corrosive',
    '28': 'gas, corrosive',
    '30': f'flammable liquid ({FP}) or flammable liquid or solid in the molten state with a flash-point above 60 °C, '
          'heated to a temperature equal to or above its flash-point, or self-heating liquid',
    '323': 'flammable liquid which reacts with water, emitting flammable gases',
    'X323': 'flammable liquid which reacts dangerously with water, emitting flammable gases',
    '33': 'highly flammable liquid (flash-point below 23 °C)',
    '333': 'pyrophoric liquid',
    'X333': 'pyrophoric liquid which reacts dangerously with water',
    '336': 'highly flammable liquid, toxic',
    '338': 'highly flammable liquid, corrosive',
    'X338': 'highly flammable liquid, corrosive, which reacts dangerously with water',
    '339': 'highly flammable liquid which can spontaneously lead to violent reaction',
    '36': f'flammable liquid ({FP}), slightly toxic, or self-heating liquid, toxic',
    '362': 'flammable liquid, toxic, which reacts with water, emitting flammable gases',
    'X362': 'flammable liquid, toxic, which reacts dangerously with water, emitting flammable gases',
    '368': 'flammable liquid, toxic, corrosive',
    '38': f'flammable liquid ({FP}), slightly corrosive, or self-heating liquid, corrosive',
    '382': 'flammable liquid, corrosive, which reacts with water, emitting flammable gases',
    'X382': 'flammable liquid, corrosive, which reacts dangerously with water, emitting flammable gases',
    '39': 'flammable liquid, which can spontaneously lead to violent reaction',
    '40': 'flammable solid, or self-reactive substance, or self-heating substance, or polymerizing substance',
    '423': 'solid which reacts with water, emitting flammable gases, or flammable solid which reacts with water, emitting '
           'flammable gases, or self-heating solid which reacts with water, emitting flammable gases',
    'X423': 'solid which reacts dangerously with water, emitting flammable gases, or flammable solid which reacts dangerously '
            'with water, emitting flammable gases, or self-heating solid which reacts dangerously with water, emitting flammable gases',
    '43': 'spontaneously flammable (pyrophoric) solid',
    'X432': 'spontaneously flammable (pyrophoric) solid which reacts dangerously with water, emitting flammable gases',
    '44': 'flammable solid, in the molten state at an elevated temperature',
    '446': 'flammable solid, toxic, in the molten state, at an elevated temperature',
    '46': 'flammable or self-heating solid, toxic',
    '462': 'toxic solid which reacts with water, emitting flammable gases',
    'X462': 'solid which reacts dangerously with water, emitting toxic gases',
    '48': 'flammable or self-heating solid, corrosive',
    '482': 'corrosive solid which reacts with water, emitting flammable gases',
    'X482': 'solid which reacts dangerously with water, emitting corrosive gases',
    '50': 'oxidizing (fire-intensifying) substance',
    '539': 'flammable organic peroxide',
    '55': 'strongly oxidizing (fire-intensifying) substance',
    '556': 'strongly oxidizing (fire-intensifying) substance, toxic',
    '558': 'strongly oxidizing (fire-intensifying) substance, corrosive',
    '559': 'strongly oxidizing (fire-intensifying) substance, which can spontaneously lead to violent reaction',
    '56': 'oxidizing substance (fire-intensifying), toxic',
    '568': 'oxidizing substance (fire-intensifying), toxic, corrosive',
    '58': 'oxidizing substance (fire-intensifying), corrosive',
    '59': 'oxidizing substance (fire-intensifying) which can spontaneously lead to violent reaction',
    '60': 'toxic or slightly toxic substance',
    '606': 'infectious substance',
    '623': 'toxic liquid, which reacts with water, emitting flammable gases',
    '63': f'toxic substance, flammable ({FP})',
    '638': f'toxic substance, flammable ({FP}), corrosive',
    '639': 'toxic substance, flammable (flash-point not above 60 °C) which can spontaneously lead to violent reaction',
    '64': 'toxic solid, flammable or self-heating',
    '642': 'toxic solid, which reacts with water, emitting flammable gases',
    '65': 'toxic substance, oxidizing (fire-intensifying)',
    '66': 'highly toxic substance',
    '663': 'highly toxic substance, flammable (flash-point not above 60 °C)',
    '664': 'highly toxic solid, flammable or self-heating',
    '665': 'highly toxic substance, oxidizing (fire-intensifying)',
    '668': 'highly toxic substance, corrosive',
    'X668': 'highly toxic substance, corrosive, which reacts dangerously with water',
    '669': 'highly toxic substance which can spontaneously lead to violent reaction',
    '68': 'toxic substance, corrosive',
    '69': 'toxic or slightly toxic substance, which can spontaneously lead to violent reaction',
    '70': 'radioactive material',
    '768': 'radioactive material, toxic, corrosive',
    '80': 'corrosive or slightly corrosive substance',
    'X80': 'corrosive or slightly corrosive substance, which reacts dangerously with water',
    '823': 'corrosive liquid which reacts with water, emitting flammable gases',
    '83': f'corrosive or slightly corrosive substance, flammable ({FP})',
    'X83': f'corrosive or slightly corrosive substance, flammable ({FP}), which reacts dangerously with water',
    '836': f'corrosive or slightly corrosive substance, flammable ({FP}) and toxic',
    '839': f'corrosive or slightly corrosive substance, flammable ({FP}) which can spontaneously lead to violent reaction',
    'X839': f'corrosive or slightly corrosive substance, flammable ({FP}), which can spontaneously lead to violent reaction '
            'and which reacts dangerously with water',
    '84': 'corrosive solid, flammable or self-heating',
    '842': 'corrosive solid which reacts with water, emitting flammable gases',
    '85': 'corrosive or slightly corrosive substance, oxidizing (fire-intensifying)',
    '856': 'corrosive or slightly corrosive substance, oxidizing (fire-intensifying) and toxic',
    '86': 'corrosive or slightly corrosive substance, toxic',
    '88': 'highly corrosive substance',
    'X88': 'highly corrosive substance, which reacts dangerously with water',
    '883': f'highly corrosive substance, flammable ({FP})',
    '884': 'highly corrosive solid, flammable or self-heating',
    '885': 'highly corrosive substance, oxidizing (fire-intensifying)',
    '886': 'highly corrosive substance, toxic',
    'X886': 'highly corrosive substance, toxic, which reacts dangerously with water',
    '89': 'corrosive or slightly corrosive substance, which can spontaneously lead to violent reaction',
    '90': 'environmentally hazardous substance; miscellaneous dangerous substances',
    '99': 'miscellaneous dangerous substance carried at an elevated temperature',
}
if set(en) != set(de):
    sys.exit(f'lists differ: only German {sorted(set(de) - set(en))}, only English {sorted(set(en) - set(de))}')
with open(sys.argv[2], 'w', encoding='utf-8') as f:
    for c in de:
        f.write(f'{c}\t{en[c]}\t{de[c]}\n')
print(len(de), 'numbers')
