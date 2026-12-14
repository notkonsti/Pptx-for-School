import json,re,base64,urllib.request,urllib.parse,os,concurrent.futures as cf
UA='Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36'
L=json.load(open('channels_tested.json'))
LOGOS='/home/user/Pptx-for-School/GreeceTV/app/src/main/assets/logos/'
idx=json.load(open(LOGOS+'index.json'))
cid_cache={}
def channel_id(path):
    if path in cid_cache: return cid_cache[path]
    try:
        t=urllib.request.urlopen(urllib.request.Request('https://www.youtube.com/'+path,headers={'User-Agent':UA,'Cookie':'SOCS=CAI'}),timeout=20).read().decode('utf8','replace')
        m=re.search(r'"(?:externalId|channelId)":"(UC[\w-]{22})"',t); cid_cache[path]=m.group(1) if m else None
    except Exception: cid_cache[path]=None
    return cid_cache[path]
def yt(url):
    m=re.search(r'(?:v=|youtu\.be/|/embed/|/live/)([\w-]{11})',url)
    if m: return 'https://www.youtube.com/embed/%s?autoplay=1&rel=0'%m.group(1)
    m=re.search(r'youtube\.com/((?:@|c/|channel/|user/)?[^/?#]+)(/[a-z]+)?',url)
    if not m: return None
    path=m.group(1); tail=(m.group(2) or '')
    cid=path.split('/')[1] if path.startswith('channel/') else channel_id(urllib.parse.unquote(path))
    if not cid: return None
    if tail=='/videos': return 'https://www.youtube.com/embed/videoseries?list=UU%s&autoplay=1&rel=0'%cid[2:]
    return 'https://www.youtube.com/embed/live_stream?channel=%s&autoplay=1'%cid
yts=[s for c in L for s in c['streams'] if s['t']=='yt']
with cf.ThreadPoolExecutor(10) as ex: res=list(ex.map(lambda s: yt(s['url']),yts))
for s,r in zip(yts,res): s['embed']=r
rank={'ok':0,'yt':0}
out=[]
for c in L:
    ss=[s for s in c['streams'] if s['cors'] not in ('cors','headers') and '.flv' not in s['url'].lower() and not (s['t']=='yt' and not s.get('embed'))]
    if not ss: continue
    ss.sort(key=lambda s: rank.get(s['cors'],1))
    st=[]
    for s in ss:
        o={'u':s['embed'] if s['t']=='yt' else s['url'],'t':s['t']}
        if s.get('keys'): o['k']=s['keys']
        if s.get('src'): o['s']=s['src']
        st.append(o)
    e={'n':c['name'],'g':c['group'],'s':st}
    li=idx.get((c['group'].strip()+'|'+c['name'].strip()).lower())
    if li:
        e['l']='data:image/webp;base64,'+base64.b64encode(open(LOGOS+li['f'],'rb').read()).decode()
        if li.get('bg'): e['bg']=li['bg']
        if li.get('tint'): e['w']=1
        if li.get('dark'): e['d']=1
    elif c.get('logo') and c['logo'].startswith('http'): e['l']=c['logo']
    out.append(e)
json.dump(out,open('channels_final.json','w'),ensure_ascii=False,separators=(',',':'))
print(len(out),'channels', sum(len(c['s']) for c in out),'streams', sum(1 for c in out if c['l'].startswith('data:') if 'l' in c),'embedded logos', os.path.getsize('channels_final.json')//1024,'KB', 'yt unresolved', sum(1 for r in res if not r))
