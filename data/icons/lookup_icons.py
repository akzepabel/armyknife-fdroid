"""lookup_icons.py OUT_COMPONENT OUT_SVG_DIR: the Look up sections' pictures, in the tool pictures' style.

48 x 48, a rounded square in the section's colour (gradient, gloss on top, white rim), the object with a
soft drop shadow. Writes the canvas component (one <sc-if> per section, like ToolIcon.dc.html) and one
plain SVG per section for Inkscape (feDropShadow spelled out, which Inkscape doesn't draw).
"""
import os, re, sys

SERIF = "font-family=\"DejaVu Serif, Georgia, serif\" font-weight=\"700\""
SANS = "font-family=\"DejaVu Sans, Arial, sans-serif\" font-weight=\"700\""



def hand_uri(name='hand_dgs_b', ink=(0x45, 0x20, 0x3F)):
    """The app's own fingerspelling picture (white lines, public domain, see data/lookup/hands_sources.tsv), its lines
    redrawn in [ink], as a PNG data URI."""
    import base64, io
    from PIL import Image
    here = os.path.dirname(os.path.abspath(__file__))
    im = Image.open(os.path.join(here, '..', '..', 'app', 'src', 'main', 'res', 'drawable-nodpi', name + '.webp')).convert('RGBA')
    out = Image.new('RGBA', im.size, ink + (255,))
    out.putalpha(im.split()[3])
    b = io.BytesIO()
    out.save(b, 'PNG', optimize=True)
    return 'data:image/png;base64,' + base64.b64encode(b.getvalue()).decode()


# id: (top colour, bottom colour, extra defs, art)
ICONS = {
    'spell': ('#6A97E6', '#2F5CB4', '''
    <linearGradient id="P-tile" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFF8E6"></stop><stop offset="1" stop-color="#E9D9B4"></stop></linearGradient>''', f'''
      <g transform="rotate(-9 17 28)"><rect x="7" y="18" width="19" height="19" rx="3.5" fill="url(#P-tile)"></rect><rect x="7" y="34" width="19" height="3" rx="1.5" fill="#CDB98C"></rect>
        <text x="16.5" y="32.5" {SERIF} font-size="14" text-anchor="middle" fill="#C8372E">A</text></g>
      <g transform="rotate(8 31 22)"><rect x="22" y="11" width="19" height="19" rx="3.5" fill="url(#P-tile)"></rect><rect x="22" y="27" width="19" height="3" rx="1.5" fill="#CDB98C"></rect>
        <text x="31.5" y="25.5" {SERIF} font-size="14" text-anchor="middle" fill="#2F5CB4">B</text></g>'''),
    'alphabets': ('#47B184', '#227256', '''
    <linearGradient id="P-card" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFDF5"></stop><stop offset="1" stop-color="#EDE6D2"></stop></linearGradient>''', f'''
      <rect x="8" y="9" width="32" height="30" rx="3.5" fill="url(#P-card)"></rect>
      <path d="M12 26.5h24" stroke="#D3C9AE" stroke-width=".8"></path>
      <text x="24" y="23" {SERIF} font-size="13" text-anchor="middle" fill="#227256">Ωα</text>
      <text x="24" y="36" {SERIF} font-size="10.5" text-anchor="middle" fill="#A2402F">Жж</text>'''),
    'care': ('#3BB2C2', '#167C8C', '''
    <linearGradient id="P-label" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFFFF"></stop><stop offset="1" stop-color="#E7EEF0"></stop></linearGradient>''', f'''
      <path d="M11 9h26v30l-13 2.5L11 39z" fill="url(#P-label)"></path>
      <path d="M13.5 11.5h21v25.5" stroke="#A9C3C8" stroke-width=".6" stroke-dasharray="1.4 1.1" fill="none"></path>
      <path d="M15 18l2.6 12.2h12.8L33 18" stroke="#1D4F57" stroke-width="1.7" stroke-linejoin="round" fill="none"></path>
      <path d="M15.4 20.6c1.7-1.5 3.3 1.5 5 0s3.3 1.5 5 0 3.3 1.5 5 0 2.3.6 2.6.9" stroke="#1D4F57" stroke-width="1.4" fill="none" stroke-linecap="round"></path>
      <text x="24" y="28.6" {SANS} font-size="6" text-anchor="middle" fill="#1D4F57">30</text>'''),
    'emergency': ('#EC5248', '#B21F1F', '', f'''
      <path transform="translate(12.4 4.2) scale(1.05)" d="M6.62 10.79c1.44 2.83 3.76 5.14 6.59 6.59l2.2-2.2c.27-.27.67-.36 1.02-.24 1.12.37 2.33.57 3.57.57.55 0 1 .45 1 1V20c0 .55-.45 1-1 1-9.39 0-17-7.61-17-17 0-.55.45-1 1-1h3.5c.55 0 1 .45 1 1 0 1.25.2 2.45.57 3.57.11.35.03.74-.25 1.02l-2.2 2.2z" fill="#FFFFFF"></path>
      <text x="24" y="40" {SANS} font-size="11.5" text-anchor="middle" fill="#FFFFFF" letter-spacing=".3">112</text>'''),
    'plates': ('#6E7C8D', '#3B4552', '''
    <linearGradient id="P-plate" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFFFF"></stop><stop offset="1" stop-color="#E3E6EA"></stop></linearGradient>''', f'''
      <rect x="4" y="17" width="40" height="14" rx="2.2" fill="url(#P-plate)" stroke="#1C1E22" stroke-width=".8"></rect>
      <path d="M6.2 17.4h4.6v13.2H6.2a1.8 1.8 0 0 1-1.8-1.8v-9.6a1.8 1.8 0 0 1 1.8-1.8z" fill="#1F4FB4"></path>
      <g fill="#FFD43B">''' + ''.join(
        '<circle cx="%.2f" cy="%.2f" r=".42"></circle>' % (7.6 + 1.9 * __import__('math').cos(k * 0.5236), 21.3 + 1.9 * __import__('math').sin(k * 0.5236)) for k in range(12)) + f'''</g>
      <text x="7.6" y="29.2" {SANS} font-size="4.2" text-anchor="middle" fill="#FFFFFF">D</text>
      <text x="27.2" y="27.4" {SANS} font-size="8" text-anchor="middle" fill="#1C1E22" letter-spacing=".2">HSK 1</text>'''),
    'hazard': ('#5A6069', '#2A2D32', '', f'''
      <rect x="8.5" y="12.5" width="31" height="23" rx="1.8" fill="#F28C00" stroke="#121314" stroke-width="1.7"></rect>
      <path d="M8.5 24h31" stroke="#121314" stroke-width="1.7"></path>
      <text x="24" y="22" {SANS} font-size="8.6" text-anchor="middle" fill="#121314">33</text>
      <text x="24" y="33" {SANS} font-size="7.8" text-anchor="middle" fill="#121314">1203</text>'''),
    'unicode': ('#7B72E2', '#4136A8', '''
    <linearGradient id="P-cap" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFFFF"></stop><stop offset="1" stop-color="#E4E5EE"></stop></linearGradient>''', f'''
      <rect x="10" y="11" width="28" height="28" rx="6" fill="#B9BCCB"></rect>
      <rect x="12" y="11" width="24" height="23" rx="5" fill="url(#P-cap)"></rect>
      <text x="24" y="28.3" {SANS} font-size="15" text-anchor="middle" fill="#4136A8">€</text>'''),
    'morse': ('#C08550', '#7E4B22', '''
    <linearGradient id="P-brass" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FCE7A0"></stop><stop offset=".5" stop-color="#D9A93C"></stop><stop offset="1" stop-color="#9C7220"></stop></linearGradient>''', '''
      <rect x="6" y="32" width="36" height="7" rx="2" fill="#4A2A12"></rect>
      <rect x="6" y="32" width="36" height="2" rx="1" fill="#6B4120"></rect>
      <rect x="10.5" y="27" width="4" height="6" rx="1" fill="url(#P-brass)"></rect>
      <rect x="31" y="29.5" width="3" height="3.5" rx=".8" fill="url(#P-brass)"></rect>
      <g transform="rotate(-7 13 26)"><rect x="9" y="24.5" width="29" height="3.2" rx="1.6" fill="url(#P-brass)"></rect></g>
      <ellipse cx="36" cy="22.3" rx="5.4" ry="2.6" fill="#1D1D1F"></ellipse>
      <rect x="30.6" y="19.6" width="10.8" height="2.8" fill="#1D1D1F"></rect>
      <ellipse cx="36" cy="19.6" rx="5.4" ry="2.3" fill="#3A3A3E"></ellipse>
      <path d="M8 12h2.2 M13 12h6 M22 12h2.2 M27 12h6" stroke="#FFFFFF" stroke-width="2.2" stroke-linecap="round" opacity=".85"></path>'''),
    'flags': ('#5E8ED1', '#235397', '', '''
      <path d="M7 9v30 M24 9v30" stroke="#E9EDF2" stroke-width="1.6" stroke-linecap="round"></path>
      <path d="M8 10h14v16H8z" fill="#F8F8F3"></path>
      <path d="M15 10h7v16h-7z" fill="#164C9C"></path>
      <path d="M22 18l-4-3 4-3z" fill="#5E8ED1"></path>
      <path d="M25 10h16v16H25z" fill="#D21D2B"></path>
      <path d="M41 18l-4-3 4-3z" fill="#5E8ED1"></path>'''),
    'shipping': ('#5E8ED1', '#235397', '', '''
      <path d="M7 9v24 M24 9v24" stroke="#E9EDF2" stroke-width="1.6" stroke-linecap="round"></path>
      <path d="M8 10h14v16H8z" fill="#F8F8F3"></path>
      <path d="M15 10h7v16h-7z" fill="#164C9C"></path>
      <path d="M22 18l-4-3 4-3z" fill="#5E8ED1"></path>
      <path d="M25 10h16v16H25z" fill="#D21D2B"></path>
      <path d="M41 18l-4-3 4-3z" fill="#5E8ED1"></path>
      <path d="M4 35.5c3-2.4 6-2.4 9 0s6 2.4 9 0 6-2.4 9 0 6 2.4 9 0 3-1.2 4.5-.9 M4 41c3-2.4 6-2.4 9 0s6 2.4 9 0 6-2.4 9 0 6 2.4 9 0 3-1.2 4.5-.9" stroke="#FFFFFF" stroke-width="1.8" fill="none" stroke-linecap="round"></path>'''),
    'fingers': ('#B067AD', '#7A3A78', '''
    <linearGradient id="P-card" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFDF8"></stop><stop offset="1" stop-color="#EFE3EC"></stop></linearGradient>''', '''
      <rect x="9" y="7" width="30" height="34" rx="4" fill="url(#P-card)"></rect>
      <image x="9" y="9" width="30" height="30" href="HAND"></image>'''),
    'ciphers': ('#EDB24A', '#A8701A', '''
    <linearGradient id="P-disc" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFF9E8"></stop><stop offset="1" stop-color="#EEDDB0"></stop></linearGradient>
    <linearGradient id="P-inner" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#F6E7BE"></stop><stop offset="1" stop-color="#DCC48A"></stop></linearGradient>''', f'''
      <circle cx="24" cy="24" r="17.5" fill="url(#P-disc)"></circle>
      <circle cx="24" cy="24" r="11" fill="url(#P-inner)" stroke="#B8955A" stroke-width=".6"></circle>''' + ''.join(
        '<path d="M%.2f %.2f L%.2f %.2f" stroke="#B8955A" stroke-width=".55"></path>' % (
            24 + 11 * __import__('math').sin(k * 0.24166 + 0.1208), 24 - 11 * __import__('math').cos(k * 0.24166 + 0.1208),
            24 + 17.5 * __import__('math').sin(k * 0.24166 + 0.1208), 24 - 17.5 * __import__('math').cos(k * 0.24166 + 0.1208)) for k in range(26)) + f'''
      <text x="24" y="12.2" {SANS} font-size="5.2" text-anchor="middle" fill="#6B4410">A</text>
      <text x="30.6" y="13.6" {SANS} font-size="4.6" text-anchor="middle" fill="#6B4410" transform="rotate(14 30.6 13.6)">B</text>
      <text x="17.4" y="13.6" {SANS} font-size="4.6" text-anchor="middle" fill="#6B4410" transform="rotate(-14 17.4 13.6)">Z</text>
      <text x="24" y="19.4" {SANS} font-size="4.6" text-anchor="middle" fill="#A8312A">D</text>
      <path d="M24 21 L24 27" stroke="#6B4410" stroke-width="1.1" stroke-linecap="round"></path>
      <circle cx="24" cy="24" r="2" fill="#6B4410"></circle>'''),
    'ipa': ('#EE8A4E', '#C4581C', '''
    <linearGradient id="P-bubble" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFDF7"></stop><stop offset="1" stop-color="#F1E3CF"></stop></linearGradient>''', f'''
      <path d="M11 9h26a4 4 0 0 1 4 4v15a4 4 0 0 1-4 4H22l-7.5 6.5V32H11a4 4 0 0 1-4-4V13a4 4 0 0 1 4-4z" fill="url(#P-bubble)"></path>
      <text x="24" y="26.5" {SERIF} font-size="15" text-anchor="middle" fill="#8A3410">[ə]</text>'''),
    'beaufort': ('#62BDF0', '#2D82C2', '', '''
      <rect x="10.5" y="9" width="2.2" height="32" rx="1.1" fill="#E9EDF2"></rect>
      <circle cx="11.6" cy="9.4" r="1.6" fill="#E9EDF2"></circle>''' + ''.join(
        '<path d="M%.2f %.2f L%.2f %.2f L%.2f %.2f L%.2f %.2f Z" fill="%s"></path>' % (
            x0, 12.5 + (x0 - 13) * .13, x1, 12.5 + (x1 - 13) * .13 + (x1 - 13) * .05, x1, 24.5 - (x1 - 13) * .17 + (x1 - 13) * .05, x0, 24.5 - (x0 - 13) * .17,
            '#E8432E' if i % 2 == 0 else '#FFFFFF')
        for i, (x0, x1) in enumerate([(13, 18), (18, 23), (23, 28), (28, 33), (33, 38)])) + '''
      <path d="M38 14.3 l3 .3 M38.5 19.4 l3.2 .6" stroke="#FFFFFF" stroke-width="1" stroke-linecap="round" opacity=".7"></path>'''),
    'sizes': ('#EC7AA6', '#B43C6E', '''
    <linearGradient id="P-shirt" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFFFF"></stop><stop offset="1" stop-color="#E9E3EA"></stop></linearGradient>''', f'''
      <path d="M17 9.5l-5.5 2.4-6 6.6 4.4 4.9 3.1-2.2V39h22V21.2l3.1 2.2 4.4-4.9-6-6.6L31 9.5c-1 3-3.7 4.6-7 4.6s-6-1.6-7-4.6z" fill="url(#P-shirt)"></path>
      <path d="M17.6 10.2c1.3 2.6 3.5 3.9 6.4 3.9s5.1-1.3 6.4-3.9" stroke="#CDBFCC" stroke-width=".8" fill="none"></path>
      <rect x="25.5" y="25" width="8" height="9" rx="1.2" fill="#F4D35E"></rect>
      <circle cx="29.5" cy="26.8" r=".7" fill="#B98F12"></circle>
      <text x="29.5" y="32.8" {SANS} font-size="5.2" text-anchor="middle" fill="#6A4A00">M</text>'''),
    'paper': ('#8EA3C0', '#55698A', '''
    <linearGradient id="P-sheet" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFFFF"></stop><stop offset="1" stop-color="#E8ECF3"></stop></linearGradient>''', f'''
      <g transform="rotate(7 27 23)"><rect x="16" y="8" width="22" height="30" rx="1.4" fill="#DCE2EC"></rect></g>
      <path d="M10.5 10.5h17l6.5 6.5v23.5h-23.5z" fill="url(#P-sheet)"></path>
      <path d="M27.5 10.5V17h6.5z" fill="#CBD3E1"></path>
      <text x="22.2" y="33" {SANS} font-size="9" text-anchor="middle" fill="#55698A">A4</text>'''),
    'batteries': ('#86CB52', '#4C9124', '''
    <linearGradient id="P-body" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#57595F"></stop><stop offset=".45" stop-color="#2A2B2F"></stop><stop offset="1" stop-color="#141416"></stop></linearGradient>
    <linearGradient id="P-copper" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFD9A0"></stop><stop offset=".45" stop-color="#E08A2E"></stop><stop offset="1" stop-color="#9A5313"></stop></linearGradient>
    <linearGradient id="P-tip" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#F2F4F6"></stop><stop offset="1" stop-color="#8E959D"></stop></linearGradient>''', f'''
      <g transform="rotate(-35 24 24)">
        <rect x="8" y="17" width="30" height="14" rx="3" fill="url(#P-body)"></rect>
        <path d="M28 17h7a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3h-7z" fill="url(#P-copper)"></path>
        <rect x="38" y="21" width="2.8" height="6" rx="1" fill="url(#P-tip)"></rect>
        <path d="M31.3 24h3.6 M33.1 22.2v3.6" stroke="#FFFFFF" stroke-width="1.1" stroke-linecap="round"></path>
        <text x="17.5" y="26.6" {SANS} font-size="6.2" text-anchor="middle" fill="#FFFFFF">AA</text>
      </g>'''),
    'elements': ('#A86BCB', '#6B3592', '''
    <linearGradient id="P-el" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#F9EBA6"></stop><stop offset="1" stop-color="#E6C84E"></stop></linearGradient>''', f'''
      <rect x="10.5" y="8.5" width="27" height="31" rx="4.5" fill="url(#P-el)"></rect>
      <text x="14.5" y="15.8" {SANS} font-size="5" fill="#3E2E00">26</text>
      <text x="24" y="30" {SANS} font-size="15" text-anchor="middle" fill="#3E2E00">Fe</text>
      <text x="24" y="36" {SANS} font-size="4.2" text-anchor="middle" fill="#3E2E00">55.85</text>'''),
    'countries': ('#4FA0E3', '#1F5FA6', '''
    <radialGradient id="P-sea" cx=".35" cy=".3" r=".8"><stop offset="0" stop-color="#C6E8FF"></stop><stop offset="1" stop-color="#3B8FDB"></stop></radialGradient>''', '''
      <circle cx="22" cy="26" r="13" fill="url(#P-sea)"></circle>
      <path d="M13.2 21c2-4 7.4-5.2 9.6-2 1.4 2.4-2.4 3.4-1.6 6.2.9 3.6-2.6 5.8-5 3.4-2.2-2.2-4.6-4.6-3-7.6z M25.8 27.4c2.1-2 6-1.2 6.9 1.8 1 3.8-3.7 6.6-6.1 4.8-2-1.6-2.4-4.4-.8-6.6z M27 15.4c1.8-.6 4.4.4 5.6 2.2-1.6.6-4 .5-5.6-2.2z" fill="#6DBE6A"></path>
      <ellipse cx="22" cy="26" rx="5.6" ry="13" fill="none" stroke="#FFFFFF" stroke-opacity=".45" stroke-width=".7"></ellipse>
      <path d="M9 26h26 M11 19.5h22 M11 32.5h22" stroke="#FFFFFF" stroke-opacity=".45" stroke-width=".7"></path>
      <path d="M33.5 8v13" stroke="#2B2E33" stroke-width="1.2" stroke-linecap="round"></path>
      <path d="M33.5 8h8l-2.2 2.8 2.2 2.8h-8z" fill="#E8432E"></path>
      <circle cx="33.5" cy="21.5" r="1.4" fill="#2B2E33"></circle>'''),
    'airports': ('#64B0F2', '#2F6FC4', '''
    <linearGradient id="P-trail" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#FFFFFF" stop-opacity="0"></stop><stop offset="1" stop-color="#FFFFFF" stop-opacity=".8"></stop></linearGradient>
    <linearGradient id="P-jet" x1="0" y1="0" x2="1" y2="0"><stop offset="0" stop-color="#D9DFE7"></stop><stop offset=".5" stop-color="#FFFFFF"></stop><stop offset="1" stop-color="#C9D1DB"></stop></linearGradient>''', '''
      <g transform="rotate(45 24 24)">
        <path d="M13.6 28 V46 M34.4 28 V46" stroke="#FFFFFF" stroke-opacity=".35" stroke-width="1.2" stroke-linecap="round"></path>
        <rect x="22.2" y="7" width="3.6" height="32" rx="1.8" fill="url(#P-jet)"></rect>
        <path d="M24 17.5 L42 27 L42 30.5 L24 25.5 L6 30.5 L6 27 Z" fill="url(#P-jet)"></path>
        <path d="M24 33.5 L31 37.3 L31 39.5 L24 37.5 L17 39.5 L17 37.3 Z" fill="url(#P-jet)"></path>
        <rect x="13.2" y="23.4" width="2" height="4" rx="1" fill="#9AA6B4"></rect>
        <rect x="32.8" y="23.4" width="2" height="4" rx="1" fill="#9AA6B4"></rect>
      </g>'''),
    'banks': ('#5A93D6', '#2B63A8', '''
    <linearGradient id="P-stone" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFFFF"></stop><stop offset="1" stop-color="#DDE6F0"></stop></linearGradient>''', f'''
      <path d="M24 8.5 8 17.2v3.3h32v-3.3z" fill="url(#P-stone)"></path>
      <rect x="11.5" y="22.5" width="4.6" height="12" rx=".8" fill="url(#P-stone)"></rect><rect x="21.7" y="22.5" width="4.6" height="12" rx=".8" fill="url(#P-stone)"></rect><rect x="31.9" y="22.5" width="4.6" height="12" rx=".8" fill="url(#P-stone)"></rect>
      <rect x="8" y="36" width="32" height="3.6" rx="1" fill="url(#P-stone)"></rect>
      <circle cx="24" cy="15.8" r="2" fill="#2B63A8"></circle>'''),
    'isbn': ('#D4A632', '#A67C12', '''
    <linearGradient id="P-book" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFDF5"></stop><stop offset="1" stop-color="#EDE3C8"></stop></linearGradient>''', f'''
      <rect x="11" y="7.5" width="27" height="33" rx="2.5" fill="url(#P-book)"></rect>
      <rect x="11" y="7.5" width="5" height="33" rx="2" fill="#7E4B22"></rect>
      <g fill="#22242A"><rect x="19.5" y="20" width="1.6" height="13"></rect><rect x="22.4" y="20" width=".8" height="13"></rect><rect x="24.4" y="20" width="2.2" height="13"></rect><rect x="27.6" y="20" width=".8" height="13"></rect><rect x="29.6" y="20" width="1.6" height="13"></rect><rect x="32.2" y="20" width=".8" height="13"></rect><rect x="33.8" y="20" width="1.6" height="13"></rect></g>
      <text x="27.4" y="17" {SANS} font-size="5.2" text-anchor="middle" fill="#22242A">ISBN</text>'''),
    'enumbers': ('#E8824F', '#C9552A', '''
    <linearGradient id="P-tag" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFFFF"></stop><stop offset="1" stop-color="#F2E6DC"></stop></linearGradient>''', f'''
      <rect x="7" y="13" width="34" height="22" rx="4" fill="url(#P-tag)"></rect>
      <text x="24" y="29.4" {SANS} font-size="13" text-anchor="middle" fill="#8A3A14">E 330</text>'''),
    'postcodes': ('#3FA98D', '#22735F', '''
    <linearGradient id="P-env" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFFFFF"></stop><stop offset="1" stop-color="#E3EFEA"></stop></linearGradient>''', f'''
      <rect x="6" y="12" width="36" height="25" rx="3" fill="url(#P-env)"></rect>
      <path d="M6.8 13.2 24 25.5 41.2 13.2" fill="none" stroke="#B9D3CA" stroke-width="1.2"></path>
      <rect x="32" y="15.5" width="7" height="8" rx="1" fill="#C9552A"></rect>
      <rect x="33.2" y="16.7" width="4.6" height="5.6" rx=".6" fill="none" stroke="#FFFFFF" stroke-width=".6" stroke-dasharray="1 .6"></rect>
      <text x="22" y="33.6" {SANS} font-size="7.4" text-anchor="middle" fill="#0F4A3E">80331</text>'''),
}

NAMES = { 'postcodes': 'Postcodes', 'banks': 'Banks', 'isbn': 'ISBN', 'enumbers': 'E numbers','spell': 'Spelling', 'alphabets': 'Alphabets', 'care': 'Care symbols', 'emergency': 'Emergency', 'plates': 'Number plates',
         'hazard': 'Hazard signs', 'unicode': 'Unicode', 'morse': 'Morse', 'flags': 'Flags', 'shipping': 'Shipping', 'fingers': 'Finger alphabets', 'ciphers': 'Ciphers', 'ipa': 'IPA', 'beaufort': 'Beaufort', 'sizes': 'Sizes', 'paper': 'Paper sizes',
         'batteries': 'Batteries', 'elements': 'Elements', 'countries': 'Countries', 'airports': 'Aviation'}


def svg(i, top, bottom, defs, art, size='{{size}}'):
    p = 'lk-' + i
    defs = defs.replace('P-', p + '-')
    art = art.replace('P-', p + '-')
    return f'''<svg width="{size}" height="{size}" viewBox="0 0 48 48" role="img" aria-label="{NAMES[i]}">
  <defs>
    <linearGradient id="{p}-bg" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{top}"></stop><stop offset="1" stop-color="{bottom}"></stop></linearGradient>{defs}
    <clipPath id="{p}-clip"><rect width="48" height="48" rx="14"></rect></clipPath>
    <filter id="{p}-ds" x="-20%" y="-20%" width="140%" height="140%"><feDropShadow dx="0" dy="1.2" stdDeviation="1.1" flood-color="#000" flood-opacity=".3"></feDropShadow></filter>
  </defs>
  <g clip-path="url(#{p}-clip)">
    <rect width="48" height="48" fill="url(#{p}-bg)"></rect>
    <path d="M0 0H48V19C34 25 14 25 0 19Z" fill="#FFFFFF" opacity=".14"></path>
    <g filter="url(#{p}-ds)">{art}
    </g>
  </g>
  <rect x=".5" y=".5" width="47" height="47" rx="13.5" fill="none" stroke="#FFFFFF" stroke-opacity=".22"></rect>
</svg>'''


def plain(s):
    # Inkscape draws no feDropShadow: the same shadow from simple primitives
    def ds(m):
        dx, dy, sd, op = m.groups()
        return (f'<feGaussianBlur in="SourceAlpha" stdDeviation="{sd}"></feGaussianBlur><feOffset dx="{dx}" dy="{dy}" result="o"></feOffset>'
                f'<feFlood flood-color="#000" flood-opacity="{op}"></feFlood><feComposite in2="o" operator="in"></feComposite>'
                f'<feMerge><feMergeNode></feMergeNode><feMergeNode in="SourceGraphic"></feMergeNode></feMerge>')
    s = re.sub(r'<feDropShadow dx="([\d.]+)" dy="([\d.]+)" stdDeviation="([\d.]+)" flood-color="#000" flood-opacity="([\d.]+)"></feDropShadow>', ds, s)
    # and embedded pictures only by xlink:href
    s = s.replace(' href="data:', ' xlink:href="data:')
    return s.replace('<svg ', '<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" ', 1)


if __name__ == '__main__':
    comp, outdir = sys.argv[1:3]
    os.makedirs(outdir, exist_ok=True)
    ICONS['fingers'] = ICONS['fingers'][:3] + (ICONS['fingers'][3].replace('HAND', hand_uri()),)
    ids = list(ICONS)
    parts = []
    for i in ids:
        top, bottom, defs, art = ICONS[i]
        parts.append(f'<sc-if value="{{{{is.{i}}}}}" hint-placeholder-val="{{{{ {str(i == ids[0]).lower()} }}}}">\n' + svg(i, top, bottom, defs, art) + '\n</sc-if>')
        open(os.path.join(outdir, i + '.svg'), 'w').write(plain(svg(i, top, bottom, defs, art, size='384')))
    html = '''<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>Look up icon</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
<style>
body{margin:0}
</style>
</helmet>
<div style="width: {{px}}; height: {{px}}; display: block; line-height: 0">

''' + '\n\n'.join(parts) + '''

</div>
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{"id":{"editor":"text","default":"spell"},"size":{"editor":"number","default":96},"$preview":{"width":96,"height":96}}'>
var IDS = ''' + repr(ids).replace("'", '"') + ''';
class Component extends DCLogic {
  renderVals() {
    var id = this.props.id || "spell";
    var size = Number(this.props.size) || 96;
    var is = {};
    IDS.forEach(function (k) { is[k] = k === id; });
    return { is: is, size: size, px: size + "px" };
  }
}
</script>
</body>
</html>
'''
    open(comp, 'w').write(html)
    print(len(ids), 'icons')
