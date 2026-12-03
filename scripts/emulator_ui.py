"""Reads the screen and the app's state for the emulator tests (scripts/emulator-flows.sh).

Commands (each prints its answer on one line, or nothing and exit code 1 when not found):
  find UI.XML LABEL [--contains]   centre "x y" of the visible node whose text or description is LABEL
  texts UI.XML                     every text and description on screen, one per line
  focused UI.XML LABEL [--contains]  exit code 0 when the item that has the focus (the D-pad's selection) shows LABEL
  pref PREFS.PB KEY                a string value from a Preferences DataStore file
  report RESULTS.TSV               the results as a Markdown table (README of the results branch)

UI.XML is `uiautomator dump`; PREFS.PB is a file from the app's files/datastore/ folder.
Standard library only: it runs on the GitHub Actions runner next to the emulator.
"""

import re
import sys
import xml.etree.ElementTree as ET

BOUNDS = re.compile(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]")


def nodes(xml_text):
    """Every node with its text, description, bounds (x1, y1, x2, y2) and whether it is clickable."""
    root = ET.fromstring(xml_text)
    out = []
    for n in root.iter("node"):
        m = BOUNDS.match(n.get("bounds", ""))
        if not m:
            continue
        x1, y1, x2, y2 = (int(v) for v in m.groups())
        out.append({
            "text": n.get("text", ""),
            "desc": n.get("content-desc", ""),
            "bounds": (x1, y1, x2, y2),
            "clickable": n.get("clickable") == "true",
            "focused": n.get("focused") == "true",
        })
    return out


def find(xml_text, label, contains=False):
    """The centre of the first visible node whose text or description matches [label], ignoring case."""
    want = label.casefold()
    for n in nodes(xml_text):
        x1, y1, x2, y2 = n["bounds"]
        if x2 <= x1 or y2 <= y1:
            continue
        for value in (n["text"], n["desc"]):
            v = value.casefold()
            if v == want or (contains and want in v):
                return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def focused(xml_text, label, contains=False):
    """True when the item that has the focus shows [label] (its own text or that of what is inside it).

    For apps driven with a D-pad (Android TV). The window's own view is focused too, so a focused node
    that covers the whole screen is ignored, and only the innermost focused nodes count.
    """
    want = label.casefold()
    all_nodes = nodes(xml_text)
    if not all_nodes:
        return False
    screen = max(((n["bounds"][2] - n["bounds"][0]) * (n["bounds"][3] - n["bounds"][1]) for n in all_nodes), default=0)

    def area(b):
        return (b[2] - b[0]) * (b[3] - b[1])

    def inside(inner, outer):
        return outer[0] <= inner[0] and outer[1] <= inner[1] and inner[2] <= outer[2] and inner[3] <= outer[3]

    focus = [n for n in all_nodes if n["focused"] and 0 < area(n["bounds"]) < screen]
    innermost = [
        n for n in focus
        if not any(m is not n and inside(m["bounds"], n["bounds"]) and area(m["bounds"]) < area(n["bounds"]) for m in focus)
    ]
    for f in innermost:
        for n in all_nodes:
            if not inside(n["bounds"], f["bounds"]) or area(n["bounds"]) == 0:
                continue
            for value in (n["text"], n["desc"]):
                v = value.casefold()
                if v == want or (contains and want in v):
                    return True
    return False


def texts(xml_text):
    seen = []
    for n in nodes(xml_text):
        for value in (n["text"], n["desc"]):
            if value and value not in seen:
                seen.append(value)
    return seen


def pref(data, key):
    """A string value from a Preferences DataStore file (protobuf): the first value after [key]."""
    k = key.encode()
    i = data.find(b"\n" + bytes([len(k)]) + k)
    if i < 0:
        return None
    rest = data[i + 2 + len(k):]
    # The value message: ... 0x2a (string_value, field 5) <length> <bytes>.
    m = re.search(rb"\x2a([\x00-\x7f])", rest[:16])
    if not m:
        return None
    n = m.group(1)[0]
    start = m.end()
    return rest[start:start + n].decode("utf-8", "replace")


def report(tsv_text):
    """The results (one "status<TAB>flow<TAB>step<TAB>detail<TAB>screenshot" per line) as Markdown."""
    rows = [line.split("\t") for line in tsv_text.splitlines() if line.strip()]
    failed = sum(1 for r in rows if r[0] == "FAIL")
    lines = [
        "# Emulator test results",
        "",
        f"{len(rows) - failed} of {len(rows)} checks passed." if rows else "No checks ran.",
        "",
        "| | Flow | Step | Detail | Screen |",
        "|---|---|---|---|---|",
    ]
    for r in rows:
        r = (r + [""] * 5)[:5]
        mark = "✅" if r[0] == "OK" else "❌"
        shot = f"[{r[4]}](shots/{r[4]})" if r[4] else ""
        cells = [c.replace("|", "\\|") for c in r[1:4]]
        lines.append(f"| {mark} | {cells[0]} | {cells[1]} | {cells[2]} | {shot} |")
    return "\n".join(lines) + "\n"


def main(argv):
    cmd = argv[1] if len(argv) > 1 else ""
    if cmd == "find" and len(argv) >= 4:
        with open(argv[2], encoding="utf-8") as f:
            hit = find(f.read(), argv[3], contains="--contains" in argv[4:])
        if hit is None:
            return 1
        print(f"{hit[0]} {hit[1]}")
        return 0
    if cmd == "focused" and len(argv) >= 4:
        with open(argv[2], encoding="utf-8") as f:
            return 0 if focused(f.read(), argv[3], contains="--contains" in argv[4:]) else 1
    if cmd == "texts" and len(argv) == 3:
        with open(argv[2], encoding="utf-8") as f:
            print("\n".join(texts(f.read())))
        return 0
    if cmd == "pref" and len(argv) == 4:
        with open(argv[2], "rb") as f:
            value = pref(f.read(), argv[3])
        if value is None:
            return 1
        print(value)
        return 0
    if cmd == "report" and len(argv) == 3:
        with open(argv[2], encoding="utf-8") as f:
            sys.stdout.write(report(f.read()))
        return 0
    sys.stderr.write(__doc__)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv))
