import json,re,os,io,hashlib,urllib.request,concurrent.futures as cf
from PIL import Image
OUT='/home/user/Pptx-for-School/GreeceTV/pc/artifact/'
LOGOS='/home/user/Pptx-for-School/GreeceTV/app/src/main/assets/logos/'
idx=json.load(open(LOGOS+'index.json'))
L=json.load(open('channels_tested.json'))
UA='Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36'
OFFICIAL=[(r'^ΕΡΤ|^ERT','https://www.ertflix.gr/live-tv','ERTFLIX'),(r'^ANT1 HD$','https://www.antenna.gr/live','antenna.gr'),(r'^MEGA HD$','https://www.megatv.com/live/','megatv.com'),
 (r'^SKAI HD$','https://www.skai.gr/tv/live','skai.gr'),(r'^STAR HD$','https://www.star.gr/tv/live-stream','star.gr'),(r'^ALPHA HD$','https://www.alphatv.gr/live/','alphatv.gr'),
 (r'^OPEN','https://www.tvopen.gr/live','tvopen.gr'),(r'^ΒΟΥΛΗ|^Vouli','https://vouli.tv/','vouli.tv')]
def remote_logo(u):
    name=hashlib.md5(u.encode()).hexdigest()[:10]+'.webp'
    if os.path.exists(OUT+'logos/'+name): return name
    try:
        b=urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':UA}),timeout=15).read()
        im=Image.open(io.BytesIO(b)).convert('RGBA'); im.thumbnail((256,144))
        im.save(OUT+'logos/'+name,'WEBP',quality=88); return name
    except Exception: return None
rows=[]; remote=[]
for c in L:
    ss=[s for s in c['streams'] if s['cors'] not in ('cors','headers') and '.flv' not in s['url'].lower()]
    if not ss: continue
    e={'n':c['name'],'g':c['group'],'links':[]}
    for rx,u,lab in OFFICIAL:
        if re.search(rx,c['name']) and c['group']=='ΠΑΝΕΛΛΑΔΙΚΑ' or (re.search(rx,c['name']) and rx.startswith('^ΕΡΤ')):
            e['links'].append({'t':'live','u':u,'l':lab}); break
    for s in ss:
        if s['t']=='yt' and not any(x['t']=='yt' for x in e['links']): e['links'].append({'t':'yt','u':s['url'],'l':'YouTube'})
    st=[s['url'] for s in sorted(ss,key=lambda s:0 if s['cors']=='ok' else 1) if s['t']!='yt']
    if st: e['stream']=st[0]
    li=idx.get((c['group'].strip()+'|'+c['name'].strip()).lower())
    if li:
        os.system(f"cp {LOGOS}{li['f']} {OUT}logos/{li['f']}"); e['f']=li['f']
        if li.get('bg'): e['bg']=li['bg']
        if li.get('tint'): e['w']=1
        if li.get('dark'): e['d']=1
    elif c.get('logo') and c['logo'].startswith('http'): remote.append((e,c['logo']))
    rows.append(e)
with cf.ThreadPoolExecutor(16) as ex: res=list(ex.map(lambda x: remote_logo(x[1]),remote))
for (e,_),r in zip(remote,res):
    if r: e['f']=r
json.dump(rows,open(OUT+'channels.json','w'),ensure_ascii=False,separators=(',',':'))
print(len(rows),'channels; official',sum(1 for r in rows if any(l['t']=='live' for l in r['links'])),'yt',sum(1 for r in rows if any(l['t']=='yt' for l in r['links'])),'logos',sum(1 for r in rows if 'f' in r),'/',len(rows), 'remote ok',sum(1 for r in res if r),'/',len(res))
