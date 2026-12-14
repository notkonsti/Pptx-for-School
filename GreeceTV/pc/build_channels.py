import re,json,urllib.request,sys
sys.path.insert(0,'.')
from glkeys import keys
UA='Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36'
pl=urllib.request.urlopen('https://raw.githubusercontent.com/possiblelife/gtrvlst/refs/heads/main/tst/gv2').read().decode('utf-8','replace')
ALT=re.compile(r'\s*(?:\((?:\d+|vip|εναλλακτικο|εναλλακτικό|alt|backup|b)\)|[-–]\s*(?:εναλλακτικο|εναλλακτικό))\s*$',re.I)
ATTR=re.compile(r'([A-Za-z0-9_-]+)="([^"]*)"')
def parse_stream(line,hdr,kk):
    line=line.strip()
    if line.lower().startswith('sec:') or line.lower()=='blank:': return None
    url=line.split('|')[0].strip()
    if not re.match(r'https?://',url,re.I): return None
    opts=line.split('|',1)[1].strip() if '|' in line else ''
    host=url.split('://')[1].split('/')[0].lower()
    if host.endswith('youtube.com') or host=='youtu.be': return {'url':url,'t':'yt'}
    if opts.lower().startswith('web'): return None   # needs the app's web view
    h=dict(hdr); k=dict(kk)
    for part in re.split(r'&(?![^{]*})',opts):
        if '=' not in part: continue
        a,b=part.split('=',1); a=a.strip().lower()
        if a=='license_key':
            for p in b.split(','):
                if ':' in p: k[p.split(':')[0].strip().lower()]=p.split(':')[1].strip().lower()
        elif a in('license_type',): pass
        elif a=='stream_headers': h['x']=b
        elif a: h[a]=b
    s={'url':url,'t':'dash' if '.mpd' in url.lower() else 'hls' if '.m3u8' in url.lower() else 'file'}
    if k: s['keys']=k
    if h: s['hdr']=1
    return s
chans={}; order=[]
info=None; hdr={}; kk={}
for raw in pl.splitlines():
    l=raw.strip().lstrip('﻿')
    if not l: continue
    if l.upper().startswith('#EXTINF'): info=l; hdr={}; kk={}; continue
    if l.upper().startswith('#EXTVLCOPT:'):
        k,_,v=l.split(':',1)[1].partition('=')
        if k.lower() in('http-referrer','http-referer','http-user-agent','http-origin'): hdr[k]=v
        continue
    if l.upper().startswith('#KODIPROP:'):
        k,_,v=l.split(':',1)[1].partition('=')
        if k.lower()=='inputstream.adaptive.license_key':
            for p in v.split(','):
                if ':' in p: kk[p.split(':')[0].strip().lower()]=p.split(':')[1].strip().lower()
        continue
    if l.startswith('#') or not info: continue
    a=dict((x.lower(),y.strip()) for x,y in ATTR.findall(info))
    name=ALT.sub('',ATTR.sub('',info).split(',',1)[-1].strip() or a.get('tvg-name','')).strip()
    info_=info; info=None
    if not name or name.startswith('===='): continue
    group=a.get('group-title','').strip() or 'ΑΛΛΑ'
    if group.upper()=='ΤΗΛΕΟΠΤΙΚΑ ΠΡΟΓΡΑΜΜΑΤΑ': continue
    s=parse_stream(l,hdr,kk)
    tvg=a.get('tvg-name','').lower().strip(); base=name.lower()
    nxt=base[len(tvg)] if tvg and base.startswith(tvg) and len(base)>len(tvg) else None
    mk=group+'|'+(base if (not tvg or (nxt and nxt.isdigit())) else tvg)
    if mk not in chans:
        chans[mk]={'name':name,'group':group,'logo':a.get('tvg-logo') or None,'tvg':a.get('tvg-name'),'streams':[]}; order.append(mk)
    if s and s['url'] not in [x['url'] for x in chans[mk]['streams']]: chans[mk]['streams'].append(s)
lst=[chans[k] for k in order]
# AliveGR: extra streams for known channels + channels of their own
al=json.load(open('alive.json'))['channels']
bl=["ddns.net","gotdns.com","ath.cx","dyndns.org","no-ip.org","bozztv.com","smart-tv-data.com","aftermind.xyz","anacon.org"]
GM={"Panhellenic":"ΠΑΝΕΛΛΑΔΙΚΑ","Regional":"ΠΕΡΙΦΕΡΕΙΑΚΑ","Web TV":"ΔΙΑΔΙΚΤΥΑΚΑ","Cinema":"ΤΑΙΝΙΕΣ","Kids":"ΠΑΙΔΙΚΑ","Music":"ΜΟΥΣΙΚΗ","Sports":"ΑΘΛΗΤΙΚΑ","International":"ΔΙΕΘΝΗ ΔΙΚΤΥΑ","Pancypriot":"ΠΑΓΚΥΠΡΙΑ"}
def ok(s):
    u=(s.get('url') or '').strip()
    if not u.startswith('http'): return None
    h=u.split('://')[1].split('/')[0].split(':')[0].lower()
    if re.fullmatch(r'[\d.]+',h) or any(h==b or h.endswith('.'+b) for b in bl): return None
    if any(k.lower().startswith('x-roku') for k in (s.get('headers') or {})): return None
    d=s.get('drm')
    if d and d[0]!='org.w3.clearkey': return None
    if h.endswith('youtube.com'): return {'url':u,'t':'yt','src':'alivegr'}
    if h.endswith('twitch.tv') or h.endswith('kick.com'): return None
    o={'url':u,'t':'dash' if '.mpd' in u.lower() else 'hls' if '.m3u8' in u.lower() else 'file','src':'alivegr'}
    if d: o['keys']={k.lower():v.lower() for k,v in d[1].items()}
    if s.get('headers'): o['hdr']=1
    return o
known={}
for c in lst:
    for k in keys(c['name'])|(keys(c['tvg']) if c['tvg'] else set()): known.setdefault(k,[]).append(c)
added={}
for e in al:
    ss=[x for x in (ok(s) for s in e['streams']) if x]
    if not ss: continue
    ks=keys(e['name'])
    hit=[c for k in ks for c in known.get(k,[])]
    if hit:
        for c in {id(c):c for c in hit}.values():
            for x in ss:
                if x['url'] not in [y['url'] for y in c['streams']]: c['streams'].append(x)
    elif e.get('group') in GM:
        k=min(ks)
        if k in added: added[k]['streams']+= [x for x in ss if x['url'] not in [y['url'] for y in added[k]['streams']]]
        else: added[k]={'name':e['name'],'group':GM[e['group']],'logo':e.get('logo'),'tvg':None,'streams':ss}
for c in added.values():
    idx=max([i for i,x in enumerate(lst) if x['group']==c['group']],default=len(lst)-1)
    lst.insert(idx+1,c)
lst=[c for c in lst if c['streams']]
ORD=["ΠΑΝΕΛΛΑΔΙΚΑ","ΠΕΡΙΦΕΡΕΙΑΚΑ","ΔΙΑΔΙΚΤΥΑΚΑ","ΤΑΙΝΙΕΣ"]
lst.sort(key=lambda c: ORD.index(c['group'].upper()) if c['group'].upper() in ORD else len(ORD))
json.dump(lst,open('channels_raw.json','w'),ensure_ascii=False)
print('channels',len(lst),'streams',sum(len(c['streams']) for c in lst))
