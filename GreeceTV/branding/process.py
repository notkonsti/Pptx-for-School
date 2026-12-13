import json, collections, urllib.request, ssl, io, os, re
from PIL import Image
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
ctx = ssl.create_default_context(cafile="/root/.ccr/ca-bundle.crt")
r = json.load(open('rendered.json')); ch = json.load(open('channels.json'))
host = lambda s: s.split('/')[2] if s.count('/') >= 2 else s
shared = {h for h, n in collections.Counter(host(c['site']) for c in ch if c['site']).items() if n > 1}
todo_svg = []; report = {}
for key, v in r.items():
    if not v['found']: report[key] = 'no logo element'; continue
    if host(v['site']) in shared: report[key] = 'shared site'; continue
    it = v['found'][0]
    try:
        if it['kind'] == 'svg':
            svg = it['svg']
            if 'xmlns=' not in svg: svg = svg.replace('<svg', '<svg xmlns="http://www.w3.org/2000/svg"', 1)
            open(f'svg/{key}.svg', 'w').write(svg); todo_svg.append(key); report[key] = 'inline svg'; continue
        req = urllib.request.Request(it['src'], headers={'User-Agent': UA, 'Referer': v['site']})
        with urllib.request.urlopen(req, timeout=15, context=ctx) as resp:
            data = resp.read(3_000_000); ct = resp.headers.get('Content-Type', '')
        if 'svg' in ct or it['src'].lower().split('?')[0].endswith('.svg') or data.lstrip()[:5] in (b'<svg ', b'<?xml'):
            open(f'svg/{key}.svg', 'wb').write(data); todo_svg.append(key); report[key] = 'svg file'; continue
        im = Image.open(io.BytesIO(data)); im.load(); im = im.convert('RGBA')
        im.save(f'dl/{key}.png'); report[key] = f'raster {im.size[0]}x{im.size[1]}'
    except Exception as e:
        report[key] = 'download failed: ' + str(e)[:50]
json.dump({'svg': todo_svg, 'report': report}, open('stage1.json', 'w'), ensure_ascii=False, indent=1)
print(collections.Counter(v.split(' ')[0] for v in report.values()))
