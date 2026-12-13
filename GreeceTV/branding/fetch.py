import json, re, os, sys, hashlib, concurrent.futures as cf, urllib.parse as up
import urllib.request, ssl, html
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
ctx = ssl.create_default_context(cafile="/root/.ccr/ca-bundle.crt")
def get(url, limit=3_000_000):
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": "el,en"})
    with urllib.request.urlopen(req, timeout=15, context=ctx) as r:
        return r.geturl(), r.headers.get("Content-Type",""), r.read(limit)
def slug(c): return hashlib.md5((c['group']+'|'+c['name']).encode()).hexdigest()[:10]
def candidates(base, page):
    s = page.decode("utf-8", "ignore")
    cands = []
    # inline <svg> inside an element mentioning logo
    for m in re.finditer(r'<(a|div|span|figure|header|h1)[^>]*(?:logo|brand)[^>]*>\s*(<svg\b.*?</svg>)', s, re.I | re.S):
        cands.append(("inline", m.group(2), 100))
    for m in re.finditer(r'<img\b[^>]*>', s, re.I):
        tag = m.group(0)
        src = re.search(r'\b(?:data-src|src)=["\']([^"\']+)', tag)
        if not src: continue
        u = html.unescape(src.group(1))
        if u.startswith("data:"): continue
        score = 0
        low = (tag + u).lower()
        if "logo" in low: score += 50
        if "header" in low or "brand" in low: score += 10
        if u.lower().split("?")[0].endswith(".svg"): score += 40
        elif u.lower().split("?")[0].endswith(".png"): score += 20
        elif u.lower().split("?")[0].endswith(".webp"): score += 10
        if re.search(r'(footer|partner|sponsor|banner|ad[sv]?/|facebook|instagram|youtube|twitter|apple|google|app-?store|play)', low): score -= 60
        if score >= 50: cands.append(("url", up.urljoin(base, u), score))
    for m in re.finditer(r'<link\b[^>]*rel=["\'][^"\']*icon[^"\']*["\'][^>]*>', s, re.I):
        href = re.search(r'href=["\']([^"\']+)', m.group(0))
        if href and href.group(1).lower().split("?")[0].endswith(".svg"):
            cands.append(("url", up.urljoin(base, html.unescape(href.group(1))), 45))
    cands.sort(key=lambda x: -x[2])
    return cands[:4]
def work(c):
    out = {"key": slug(c), "name": c["name"], "group": c["group"], "site": c["site"], "files": []}
    if not c["site"]: return out
    try:
        base, ctype, page = get(c["site"])
    except Exception as e:
        out["error"] = str(e)[:80]; return out
    for i, (kind, val, score) in enumerate(candidates(base, page)):
        try:
            if kind == "inline":
                data, ext = val.encode(), "svg"
            else:
                _, ct, data = get(val, 2_000_000)
                path = val.lower().split("?")[0]
                ext = "svg" if ("svg" in ct or path.endswith(".svg")) else "png" if ("png" in ct or path.endswith(".png")) else "webp" if ("webp" in ct or path.endswith(".webp")) else None
                if not ext: continue
            fn = f"raw/{out['key']}_{i}.{ext}"
            open(fn, "wb").write(data)
            out["files"].append({"file": fn, "src": val[:200] if kind == "url" else "inline-svg", "score": score})
        except Exception:
            pass
    return out
os.makedirs("raw", exist_ok=True)
chans = json.load(open("channels.json"))
with cf.ThreadPoolExecutor(8) as ex:
    res = list(ex.map(work, chans))
json.dump(res, open("found.json", "w"), ensure_ascii=False, indent=1)
print("sites tried:", sum(1 for c in chans if c["site"]), "| with candidates:", sum(1 for r in res if r["files"]), "| errors:", sum(1 for r in res if r.get("error")))
