"""Labelled sketches for the Geometrie rows (inline SVG, currentColor so they follow the theme)."""
S = 'fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round"'
T = 'font-family="Georgia, serif" font-style="italic" font-size="15" fill="currentColor"'
D = 'fill="none" stroke="currentColor" stroke-width="1.2" stroke-dasharray="4 3"'
def svg(w, h, body, label):
    return f'<svg viewBox="0 0 {w} {h}" role="img" aria-label="{label}">{body}</svg>'
def t(x, y, s, anchor='middle'): return f'<text x="{x}" y="{y}" text-anchor="{anchor}" {T}>{s}</text>'
def ra(x, y, dx, dy, n=12):  # right-angle mark at (x,y) along +dx and +dy directions
    return f'<path d="M{x+dx*n} {y} L{x+dx*n} {y+dy*n} L{x} {y+dy*n}" fill="none" stroke="currentColor" stroke-width="1.2"/>'

FIG = {
 'rechteck': svg(260, 130, f'<rect x="40" y="20" width="180" height="80" {S}/>' + t(130, 120, 'a') + t(232, 65, 'b', 'start') + ra(40, 100, 1, -1), 'Rechteck mit Seiten a und b'),
 'vierecke': svg(520, 140,
    f'<polygon points="20,110 150,110 190,30 60,30" {S}/><line x1="60" y1="30" x2="60" y2="110" {D}/>' + t(85, 130, 'g') + t(52, 75, 'h', 'end') +
    f'<polygon points="210,110 340,110 290,30" {S}/><line x1="290" y1="30" x2="290" y2="110" {D}/>' + t(275, 130, 'g') + t(298, 75, 'h', 'start') +
    f'<polygon points="360,110 510,110 470,30 400,30" {S}/><line x1="400" y1="30" x2="400" y2="110" {D}/>' + t(435, 130, 'a') + t(435, 22, 'c') + t(392, 75, 'h', 'end'),
    'Parallelogramm, Dreieck und Trapez mit Grundseite und Höhe'),
 'kreis': svg(260, 160, f'<circle cx="130" cy="80" r="62" {S}/><circle cx="130" cy="80" r="2.5" fill="currentColor"/><line x1="130" y1="80" x2="192" y2="80" stroke="currentColor" stroke-width="2"/>' + t(161, 73, 'r') + t(200, 30, 'u', 'start'), 'Kreis mit Radius r'),
 'pythagoras': svg(260, 160, f'<polygon points="40,130 220,130 40,30" {S}/>' + ra(40, 130, 1, -1) + t(130, 150, 'a') + t(28, 84, 'b', 'end') + t(138, 72, 'c') + t(208, 124, 'α', 'end'), 'Rechtwinkliges Dreieck mit Katheten a, b und Hypotenuse c'),
 'thales': svg(260, 170, f'<circle cx="130" cy="95" r="70" {D}/><polygon points="60,95 200,95 95,34" {S}/>' + t(50, 100, 'A', 'end') + t(210, 100, 'B', 'start') + t(90, 26, 'C') + t(101, 52, 'γ', 'start'), 'Thaleskreis: Dreieck ABC mit C auf dem Kreis über AB'),
 'strahlen': svg(260, 160, f'<line x1="20" y1="130" x2="240" y2="30" {S}/><line x1="20" y1="130" x2="240" y2="130" {S}/><line x1="110" y1="89" x2="110" y2="130" stroke="currentColor" stroke-width="2"/><line x1="200" y1="48" x2="200" y2="130" stroke="currentColor" stroke-width="2"/>' + t(16, 146, 'Z') + t(110, 146, 'A') + t(200, 146, 'A′') + t(104, 80, 'B') + t(196, 40, 'B′'), 'Strahlensatzfigur mit Scheitel Z und Parallelen AB und A′B′'),
 'trig': svg(260, 160, f'<polygon points="30,130 220,130 220,30" {S}/>' + ra(220, 130, -1, -1) + t(66, 124, 'α') + t(125, 150, 'Ankathete') + t(228, 85, 'Gegen-', 'start') + t(228, 101, 'kathete', 'start') + t(108, 70, 'Hypotenuse', 'end'), 'Rechtwinkliges Dreieck mit Ankathete, Gegenkathete und Hypotenuse zu α'),
 'sinsatz': svg(260, 160, f'<polygon points="30,130 230,130 90,30" {S}/>' + t(22, 140, 'A', 'end') + t(238, 140, 'B', 'start') + t(90, 22, 'C') + t(130, 150, 'c') + t(170, 76, 'a', 'start') + t(50, 76, 'b', 'end') + t(48, 124, 'α', 'start') + t(208, 124, 'β', 'end') + t(92, 50, 'γ'), 'Allgemeines Dreieck mit Seiten a, b, c und Winkeln α, β, γ'),
 'winkel': svg(260, 140, f'<line x1="20" y1="100" x2="240" y2="100" {S}/><line x1="130" y1="100" x2="190" y2="20" {S}/><path d="M160 100 A30 30 0 0 0 148 76" {S}/><path d="M100 100 A30 30 0 0 1 148 76" {S}/>' + t(170, 92, 'β', 'start') + t(112, 86, 'α', 'end'), 'Nebenwinkel α und β an einer Geraden'),
 'innenwinkel': svg(260, 150, f'<polygon points="30,120 230,120 110,30" {S}/>' + t(52, 114, 'α') + t(206, 114, 'β') + t(110, 54, 'γ'), 'Dreieck mit Innenwinkeln α, β, γ'),
 'quader': svg(260, 160, f'<path d="M40 60 L170 60 L170 140 L40 140 Z M40 60 L80 25 L210 25 L170 60 M210 25 L210 105 L170 140" {S}/><path d="M40 140 L80 105 L210 105 M80 105 L80 25" {D}/>' + t(105, 156, 'a') + t(196, 128, 'b', 'start') + t(30, 104, 'c', 'end'), 'Quader mit Kanten a, b, c'),
 'prisma': svg(260, 170, f'<ellipse cx="130" cy="35" rx="70" ry="16" {S}/><path d="M60 35 L60 135 M200 35 L200 135" {S}/><path d="M60 135 A70 16 0 0 0 200 135" {S}/><path d="M60 135 A70 16 0 0 1 200 135" {D}/><line x1="130" y1="135" x2="200" y2="135" stroke="currentColor" stroke-width="1.5"/><line x1="215" y1="35" x2="215" y2="135" {D}/>' + t(165, 130, 'r') + t(222, 90, 'h', 'start'), 'Zylinder mit Radius r und Höhe h'),
 'pyramide': svg(260, 170, f'<path d="M60 135 L130 20 L200 135" {S}/><path d="M60 135 A70 16 0 0 0 200 135" {S}/><path d="M60 135 A70 16 0 0 1 200 135" {D}/><line x1="130" y1="20" x2="130" y2="135" {D}/><line x1="130" y1="135" x2="200" y2="135" stroke="currentColor" stroke-width="1.5"/>' + t(138, 85, 'h', 'start') + t(165, 130, 'r'), 'Kegel mit Radius r und Höhe h'),
 'kugel': svg(260, 160, f'<circle cx="130" cy="80" r="62" {S}/><ellipse cx="130" cy="80" rx="62" ry="16" {D}/><circle cx="130" cy="80" r="2.5" fill="currentColor"/><line x1="130" y1="80" x2="192" y2="80" stroke="currentColor" stroke-width="2"/>' + t(161, 72, 'r'), 'Kugel mit Radius r'),
}
