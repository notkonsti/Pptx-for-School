import json,urllib.request,concurrent.futures as cf,collections,ssl
UA='Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36'
lst=json.load(open('channels_raw.json'))
def test(s):
    if s['t']=='yt': return 'yt'
    if s.get('hdr'): return 'headers'
    try:
        r=urllib.request.urlopen(urllib.request.Request(s['url'],headers={'User-Agent':UA,'Origin':'null'}),timeout=12)
        ac=r.headers.get('Access-Control-Allow-Origin'); r.read(64)
        return 'ok' if ac in ('*','null') else 'cors'
    except urllib.error.HTTPError as e:
        ac=e.headers.get('Access-Control-Allow-Origin') if e.headers else None
        return f'http{e.code}' + ('+acao' if ac else '')
    except Exception as e: return 'down'
streams=[s for c in lst for s in c['streams']]
with cf.ThreadPoolExecutor(40) as ex: res=list(ex.map(test,streams))
for s,r in zip(streams,res): s['cors']=r
json.dump(lst,open('channels_tested.json','w'),ensure_ascii=False)
print('streams',collections.Counter(res).most_common())
def best(c):
    rs=[s['cors'] for s in c['streams']]
    for k in ('ok','yt'):
        if k in rs: return k
    if any(r.startswith('http4') and r.endswith('acao') for r in rs): return 'geo?'
    if any(r.startswith('http') for r in rs): return 'err'
    return rs[0] if len(set(rs))==1 else 'cors/down'
cc=collections.Counter(best(c) for c in lst); print('channels',cc.most_common())
g=collections.defaultdict(lambda:[0,0])
for c in lst: g[c['group']][1]+=1; g[c['group']][0]+= best(c) in('ok','yt')
print({k:f'{a}/{b}' for k,(a,b) in g.items()})
