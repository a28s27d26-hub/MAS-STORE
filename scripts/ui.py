import re
import subprocess
import sys
import time

BASE = "https://swilkkirhaaxbzckoeql.supabase.co/storage/v1/object/public/store/shots/"


def adb(*a):
    try:
        return subprocess.run(["timeout", "20", "adb"] + list(a), capture_output=True, text=True, timeout=30).stdout
    except subprocess.TimeoutExpired:
        print("adb timeout:", a)
        return ""


def dump():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    return adb("shell", "cat", "/sdcard/ui.xml")


def nodes(xml):
    out = []
    for m in re.finditer(r"<node[^>]*>", xml):
        t = m.group(0)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
        if not b:
            continue
        x1, y1, x2, y2 = map(int, b.groups())
        txt = re.search(r' text="([^"]*)"', t)
        cd = re.search(r'content-desc="([^"]*)"', t)
        cls = re.search(r'class="([^"]*)"', t)
        label = (txt.group(1) if txt else "") or (cd.group(1) if cd else "")
        out.append({
            "label": label,
            "cls": cls.group(1) if cls else "",
            "cx": (x1 + x2) // 2,
            "cy": (y1 + y2) // 2,
            "x1": x1, "y1": y1, "x2": x2, "y2": y2,
        })
    return out


def find(label, xml=None):
    ns = nodes(xml if xml is not None else dump())
    for n in ns:
        if n["label"] == label:
            return n
    for n in ns:
        if label and label in n["label"]:
            return n
    return None


def tap(n):
    adb("shell", "input", "tap", str(n["cx"]), str(n["cy"]))


def shot(name):
    with open("shots/%s.png" % name, "wb") as f:
        try:
            subprocess.run(["timeout", "30", "adb", "exec-out", "screencap", "-p"], stdout=f, timeout=40)
        except subprocess.TimeoutExpired:
            print("screencap timeout:", name)


def screen():
    o = adb("shell", "wm", "size")
    m = re.search(r"(\d+)x(\d+)", o)
    return (int(m.group(1)), int(m.group(2))) if m else (1080, 2400)


def cmd_tap(label):
    n = find(label)
    print("tap %r -> %s" % (label, n and (n["cx"], n["cy"])))
    if not n:
        return 1
    tap(n)
    time.sleep(2)
    return 0


def cmd_field(text):
    ns = nodes(dump())
    field = None
    for n in ns:
        if "EditText" in n["cls"]:
            field = n
            break
    if field is None:
        print("no EditText found")
        return 1
    print("field at", field["cx"], field["cy"])
    tap(field)
    time.sleep(1)
    adb("shell", "input", "text", text)
    time.sleep(1)
    adb("shell", "input", "keyevent", "111")
    time.sleep(1)
    return 0


def cmd_tabs(prefix):
    """Tap each distinct label in the bottom bar and screenshot the result."""
    w, h = screen()
    seen = []
    for _ in range(3):
        for n in nodes(dump()):
            if not n["label"] or n["y1"] < h * 0.88:
                continue
            if n["label"] in [s[0] for s in seen]:
                continue
            seen.append((n["label"], n["cx"], n["cy"]))
        time.sleep(1)
    print("bottom labels:", [s[0] for s in seen])
    i = 2
    for label, x, y in seen:
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(3)
        shot("%s-%d" % (prefix, i))
        i += 1
        if i > 5:
            break
    return 0


def cmd_urls(names):
    arr = ",".join('"%s%s.png"' % (BASE, n) for n in names)
    print("[%s]" % arr)
    return 0


def main():
    c = sys.argv[1]
    if c == "tap":
        return cmd_tap(sys.argv[2])
    if c == "find":
        n = find(sys.argv[2])
        print("found", sys.argv[2], "->", n and (n["cx"], n["cy"]))
        return 0 if n else 1
    if c == "field":
        return cmd_field(sys.argv[2])
    if c == "tabs":
        return cmd_tabs(sys.argv[2])
    if c == "urls":
        return cmd_urls(sys.argv[2:])
    if c == "shot":
        shot(sys.argv[2])
        return 0
    print("unknown command", c)
    return 2


if __name__ == "__main__":
    sys.exit(main())
