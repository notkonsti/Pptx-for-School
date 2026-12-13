# Greece TV & Radio – logo source (SVG). Original mark: play triangle (TV) + radio waves + meander band.
def meander(x0, y0, unit, count, stroke, opacity, width):
    # Classic Greek key: a base line with one squared spiral per unit (grid 6 x 6 per unit).
    g = unit / 6.0
    d = f"M{x0} {y0+6*g} H{x0+count*unit}"
    for i in range(count):
        x = x0 + i * unit
        d += (f" M{x+0.5*g} {y0+6*g} V{y0+g} H{x+5*g} V{y0+5*g} H{x+2*g} V{y0+3*g} H{x+3.5*g}")
    return f'<path d="{d}" fill="none" stroke="{stroke}" stroke-opacity="{opacity}" stroke-width="{width}" stroke-linecap="square" stroke-linejoin="miter"/>'

DEFS = '''<defs>
  <linearGradient id="bg" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0" stop-color="#2F7BFF"/><stop offset="0.55" stop-color="#1446B8"/><stop offset="1" stop-color="#0A1D57"/>
  </linearGradient>
  <radialGradient id="glow" cx="0.25" cy="0.18" r="0.75">
    <stop offset="0" stop-color="#9FD4FF" stop-opacity="0.55"/><stop offset="1" stop-color="#9FD4FF" stop-opacity="0"/>
  </radialGradient>
  <linearGradient id="wave" x1="0" y1="0" x2="1" y2="0">
    <stop offset="0" stop-color="#BFE6FF"/><stop offset="1" stop-color="#6FC3FF"/>
  </linearGradient>
</defs>'''

def mark(cx, cy, s, tri="#FFFFFF"):
    """Play triangle + two radio waves, centred around (cx, cy), scale s (1 = 512 icon)."""
    # triangle with rounded corners
    ax, ay = cx - 118*s, cy - 112*s   # top-left
    bx, by = cx - 118*s, cy + 112*s   # bottom-left
    tx, ty = cx + 62*s, cy            # tip
    r = 22*s
    tri_path = (f"M{ax} {ay+r} Q{ax} {ay} {ax+r*0.9} {ay+r*0.5} L{tx-r*0.9} {ty-r*0.5} "
                f"Q{tx} {ty} {tx-r*0.9} {ty+r*0.5} L{bx+r*0.9} {by-r*0.5} Q{bx} {by} {bx} {by-r} Z")
    out = f'<path d="{tri_path}" fill="{tri}"/>'
    # waves: arcs centred on the tip
    for rad, w, op in ((58, 22, 1.0), (104, 22, 0.85)):
        R = rad*s; import math
        a = math.radians(48)
        x1, y1 = tx + R*math.cos(a), ty - R*math.sin(a)
        x2, y2 = tx + R*math.cos(a), ty + R*math.sin(a)
        out += f'<path d="M{x1:.1f} {y1:.1f} A{R:.1f} {R:.1f} 0 0 1 {x2:.1f} {y2:.1f}" fill="none" stroke="url(#wave)" stroke-opacity="{op}" stroke-width="{w*s:.1f}" stroke-linecap="round"/>'
    return out

def icon(size=512, rounded=True):
    rx = 112 if rounded else 0
    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" viewBox="0 0 512 512">{DEFS}
<rect width="512" height="512" rx="{rx}" fill="url(#bg)"/><rect width="512" height="512" rx="{rx}" fill="url(#glow)"/>
{mark(250, 236, 1.0)}
{meander(106, 396, 50, 6, "#FFFFFF", 0.30, 7)}
</svg>'''

def banner(w=1280, h=720):
    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 1280 720">{DEFS}
<rect width="1280" height="720" fill="url(#bg)"/><rect width="1280" height="720" fill="url(#glow)"/>
{mark(300, 330, 1.25)}
<text x="560" y="340" font-family="Inter Display" font-weight="800" font-size="150" fill="#FFFFFF" letter-spacing="-3">Greece</text>
<text x="560" y="470" font-family="Inter Display" font-weight="700" font-size="104" fill="#BFE6FF" letter-spacing="-1">TV &amp; Radio</text>
{meander(-20, 600, 72, 19, "#FFFFFF", 0.22, 9)}
</svg>'''

open("icon.svg","w").write(icon())
open("icon_square.svg","w").write(icon(rounded=False))
open("banner.svg","w").write(banner())
