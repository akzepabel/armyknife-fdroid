"""build_vhf.py VVSB_PDF vhf.tsv: the maritime VHF channels, from the Bundesnetzagentur's Verwaltungsvorschriften für
Frequenzzuteilungen im See- und Binnenschifffahrtsfunk (VVSB, Stand 31.08.2023; official work):

  www.bundesnetzagentur.de/DE/Fachthemen/Telekommunikation/Frequenzen/Grundlagen/Verwaltungsvorschriften/_DL/VVSB.pdf

Its two tables of analogue voice channels (1.4.1 Seefunk, 2.1.1 Binnenschifffahrtsfunk) give per channel the ship's
transmit and receive frequency and the conditions of use. vhf.tsv, one row per channel in the table's order:

  channel  transmit MHz  receive MHz  conditions at sea  conditions inland

A condition that runs over two lines in the PDF (channel 16) is joined; the inland table's channel 16 is printed ending
in a comma, which is dropped. Needs pdftotext.
"""
import re, subprocess, sys

PDF, OUT = sys.argv[1:3]
from pathlib import Path as _P; sys.path.insert(0, str(_P(__file__).resolve().parents[1])); import provenance  # data/provenance.py
provenance.record('bnetza-vvsb', PDF)
raw = subprocess.run(['pdftotext', '-raw', PDF, '-'], capture_output=True, text=True, check=True).stdout
ROW = re.compile(r'^(\d{3},\d{3}) (\d{3},\d{3}) (\d{2,4}) ?(.*)$')


def table(start, end):
    """The rows between section headings start and end: channel → (transmit, receive, conditions)."""
    # each heading is in the contents too: the body's is the last one
    t = raw[raw.rindex(start):]
    t = t[:t.index(end)]
    rows, last = {}, None
    for line in t.split('\n'):
        line = line.strip()
        m = ROW.match(line)
        if m:
            last = m.group(3)
            rows[last] = [m.group(1), m.group(2), m.group(4).strip()]
        elif last and line and not line.startswith(('Bundesnetzagentur', 'Seite', 'Sendefrequenz', 'Empfangsfrequenz',
                                                    'MHz', '(MHz)', 'Kanal', 'Nutzungsbedingungen')):
            text = rows[last][2]
            rows[last][2] = text[:-1] + line if text.endswith('-') and line[:1].islower() else (text + ' ' + line).strip()
    for r in rows.values():
        r[2] = r[2].rstrip(',').strip()
    return rows


sea = table('1.4.1.)', '1.4.2.)')
inland = table('2.1.1.)', '2.1.2.)')
with open(OUT, 'w', encoding='utf-8') as f:
    for ch in sea:
        tx, rx, use = sea[ch]
        i = inland.get(ch)
        if i and (i[0], i[1]) != (tx, rx):
            sys.exit(f'channel {ch}: sea and inland frequencies differ')
        f.write('\t'.join([ch, tx, rx, use, i[2] if i else '']) + '\n')
    for ch in inland:
        if ch not in sea:
            sys.exit(f'channel {ch} only inland')
print(len(sea), 'channels at sea,', len(inland), 'inland')
