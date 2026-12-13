import json, hashlib, re, io, urllib.request, ssl, concurrent.futures as cf
from PIL import Image
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
ctx=ssl.create_default_context(cafile="/root/.ccr/ca-bundle.crt")
HUB='https://raw.githubusercontent.com/possiblelife/gtrvlst/refs/heads/main/'
ch=json.load(open('channels.json'))
slug=lambda c: hashlib.md5((c['group']+'|'+c['name']).encode()).hexdigest()[:10]
def get(u,n=4_000_000):
    with urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':UA}),timeout=15,context=ctx) as r: return r.read(n)
def work(c):
    k=slug(c); res={'key':k}
    if c['logo']:
        try:
            im=Image.open(io.BytesIO(get(c['logo'].replace('hub://',HUB)))); im.load(); im.convert('RGBA').save(f'old/{k}.png'); res['old']=True
        except Exception as e: res['old_err']=str(e)[:60]
    if c['site']:
        try:
            s=get(c['site'],600_000).decode('utf-8','ignore')
            m=re.search(r'<meta[^>]+name=["\'](?:theme-color|msapplication-TileColor)["\'][^>]*content=["\'](#[0-9a-fA-F]{3,6})',s) or re.search(r'<meta[^>]+content=["\'](#[0-9a-fA-F]{3,6})["\'][^>]*name=["\'](?:theme-color|msapplication-TileColor)',s)
            if m: res['theme']=m.group(1)
        except Exception: pass
    return res
with cf.ThreadPoolExecutor(10) as ex: out=list(ex.map(work,ch))
json.dump({r['key']:r for r in out},open('gather.json','w'),indent=0)
print('old logos:',sum(1 for r in out if r.get('old')),'/',len(ch),'| theme colors:',sum(1 for r in out if r.get('theme')))
