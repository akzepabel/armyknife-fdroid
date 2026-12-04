"""Make a flag SVG plain enough for Android's SVG → vector converter.

python3 data/lookup/plain_svg.py in.svg out.svg

- Every <use> becomes a copy of what it points to, in a <g> carrying its transform and x/y:
  the converter loses copies that are offset or nested (Uzbekistan's and Grenada's stars).
- Marker-mid paths become copies of the marker on each middle vertex: flag-icons draws the
  US stars this way. Handled for markers without refX/refY/orient, on M/L/H/V/Z paths.
- "1pt" lengths become user units (1pt = 1.25), "1px" plain numbers.
- <style> rules (class and element selectors only) and style="…" become attributes.
- A viewBox stretched to another shape (preserveAspectRatio="none", Qatar) gets the stretch as a
  transform, since the converter would keep the viewBox's shape.
- Transform numbers are spelt out with spaces: the converter can't read "rotate(0-27.6)" or "0,0"; so is the viewBox.
"""
from __future__ import annotations

import copy
import re
import sys
import xml.etree.ElementTree as ET

SVG = "http://www.w3.org/2000/svg"
XLINK = "http://www.w3.org/1999/xlink"
ET.register_namespace("", SVG)
ET.register_namespace("xlink", XLINK)


def tag(name: str) -> str:
    return f"{{{SVG}}}{name}"


def vertices(d: str) -> list[tuple[float, float]]:
    tokens = re.findall(r"[MmLlHhVvZz]|-?\d*\.?\d+(?:e-?\d+)?", d)
    points, x, y, cmd, start, i = [], 0.0, 0.0, None, (0.0, 0.0), 0
    while i < len(tokens):
        t = tokens[i]
        if t.isalpha():
            cmd = t
            i += 1
            if cmd in "Zz":
                x, y = start
                points.append((x, y))
            continue
        if cmd in "Mm":
            nx, ny = float(tokens[i]), float(tokens[i + 1])
            x, y = (x + nx, y + ny) if cmd == "m" else (nx, ny)
            start = (x, y)
            i += 2
            cmd = "l" if cmd == "m" else "L"  # further pairs are line-tos
        elif cmd in "Ll":
            nx, ny = float(tokens[i]), float(tokens[i + 1])
            x, y = (x + nx, y + ny) if cmd == "l" else (nx, ny)
            i += 2
        elif cmd in "Hh":
            x = x + float(tokens[i]) if cmd == "h" else float(tokens[i])
            i += 1
        elif cmd in "Vv":
            y = y + float(tokens[i]) if cmd == "v" else float(tokens[i])
            i += 1
        else:
            raise ValueError(f"unsupported path command {cmd!r}")
        points.append((x, y))
    return points


def strip_ids(element: ET.Element) -> ET.Element:
    for e in element.iter():
        e.attrib.pop("id", None)
    return element


def expand_uses(root: ET.Element) -> bool:
    """One pass over the tree; True when a <use> was replaced (copies may hold more)."""
    by_id = {e.get("id"): e for e in root.iter() if e.get("id")}
    changed = False
    for parent in list(root.iter()):
        for index, child in enumerate(list(parent)):
            if child.tag != tag("use"):
                continue
            ref = (child.get(f"{{{XLINK}}}href") or child.get("href") or "").removeprefix("#")
            target = by_id[ref]
            transform = " ".join(filter(None, [
                child.get("transform"),
                f"translate({child.get('x', '0')} {child.get('y', '0')})" if child.get("x") or child.get("y") else None,
            ]))
            attrs = {k: v for k, v in child.attrib.items()
                     if k not in {"x", "y", "width", "height", "transform", "href", f"{{{XLINK}}}href"}}
            if parent.tag == tag("clipPath"):
                # a clip path holds shapes only, no groups: the copy takes the transform itself
                shape = strip_ids(copy.deepcopy(target))
                shape.attrib.update(attrs)
                if transform:
                    shape.set("transform", " ".join(filter(None, [transform, target.get("transform")])))
                replacement = shape
            else:
                if transform:
                    attrs["transform"] = transform
                replacement = ET.Element(tag("g"), attrs)
                replacement.append(strip_ids(copy.deepcopy(target)))
            parent.remove(child)
            parent.insert(index, replacement)
            changed = True
    return changed


def expand_markers(root: ET.Element) -> None:
    markers = {m.get("id"): m for m in root.iter(tag("marker"))}
    for parent in list(root.iter()):
        for child in list(parent):
            if child.tag == tag("marker"):
                parent.remove(child)
                continue
            ref = child.get("marker-mid")
            if not ref:
                continue
            marker = markers[re.fullmatch(r"url\(#(.+)\)", ref).group(1)]
            assert not {"refX", "refY", "orient", "viewBox"} & set(marker.keys()), "marker form not handled"
            index = list(parent).index(child)
            parent.remove(child)
            for n, (x, y) in enumerate(vertices(child.get("d"))[1:-1]):
                g = ET.Element(tag("g"), {"transform": f"translate({x:g} {y:g})"})
                for shape in marker:
                    g.append(copy.deepcopy(shape))
                parent.insert(index + n, g)


NUMBER = re.compile(r"[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?")


def spell_transforms(root: ET.Element) -> None:
    for e in root.iter():
        if t := e.get("transform"):
            e.set("transform", re.sub(r"\(([^)]*)\)", lambda m: "(" + " ".join(NUMBER.findall(m.group(1))) + ")", t))
        if v := e.get("viewBox"):
            e.set("viewBox", " ".join(NUMBER.findall(v)))


def unstretch(root: ET.Element) -> None:
    if root.get("preserveAspectRatio") != "none" or not root.get("viewBox"):
        return
    w, h = (float(re.sub(r"px$", "", root.get(a))) for a in ("width", "height"))
    vx, vy, vw, vh = (float(n) for n in NUMBER.findall(root.get("viewBox")))
    g = ET.Element(tag("g"), {"transform": f"scale({w / vw:g} {h / vh:g}) translate({-vx:g} {-vy:g})"})
    for child in list(root):
        if child.tag not in (tag("defs"), tag("title"), tag("metadata")):
            root.remove(child)
            g.append(child)
    root.append(g)
    root.set("viewBox", f"0 0 {w:g} {h:g}")
    del root.attrib["preserveAspectRatio"]


def declarations(text: str) -> dict[str, str]:
    """"fill:#fff; stroke-width:1pt" → {"fill": "#fff", "stroke-width": "1.25"}."""
    props = {}
    for part in text.split(";"):
        if ":" in part:
            key, value = (x.strip() for x in part.split(":", 1))
            if not re.fullmatch(r"[a-z][a-z-]*", key):
                continue  # editor-only properties such as -inkscape-stroke
            props[key] = re.sub(r"^(-?[\d.]+)(px|pt)$", lambda m: f"{float(m.group(1)) * (1.25 if m.group(2) == 'pt' else 1):g}", value)
    return props


def inline_styles(root: ET.Element) -> None:
    """<style> class and element rules, then style="…", written onto each element as attributes."""
    rules: list[tuple[int, str, dict[str, str]]] = []
    for parent in list(root.iter()):
        for style in [c for c in parent if c.tag == tag("style")]:
            css = re.sub(r"/\*.*?\*/", "", style.text or "", flags=re.S)
            for selectors, body in re.findall(r"([^{}]+)\{([^}]*)\}", css):
                for selector in (x.strip() for x in selectors.split(",")):
                    assert re.fullmatch(r"\.?[\w-]+", selector), f"CSS selector not handled: {selector}"
                    rules.append((1 if selector.startswith(".") else 0, selector, declarations(body)))
            parent.remove(style)
    rules.sort(key=lambda r: r[0])  # element rules first, class rules win (stable within each)
    for e in root.iter():
        name = e.tag.rsplit("}", 1)[-1]
        classes = set((e.get("class") or "").split())
        props: dict[str, str] = {}
        for _, selector, decl in rules:
            if selector == name or (selector.startswith(".") and selector[1:] in classes):
                props.update(decl)
        props.update(declarations(e.attrib.pop("style", "")))
        for key, value in props.items():
            e.set(key, value)
        e.attrib.pop("class", None)
        for key, value in e.attrib.items():
            if re.fullmatch(r"-?[\d.]+px", value):
                e.set(key, value[:-2])


def main(src: str, dst: str) -> None:
    text = open(src, encoding="utf-8").read()
    text = re.sub(r'="(\d*\.?\d+)pt"', lambda m: f'="{float(m.group(1)) * 1.25:g}"', text)
    root = ET.fromstring(text)
    for _ in range(10):
        if not expand_uses(root):
            break
    else:
        raise ValueError("<use> nested too deep")
    inline_styles(root)
    expand_markers(root)
    spell_transforms(root)
    unstretch(root)
    ET.ElementTree(root).write(dst, xml_declaration=False, encoding="unicode")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
