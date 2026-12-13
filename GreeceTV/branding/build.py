import json, hashlib, colorsys
import numpy as np
from PIL import Image
from collections import deque
ch=json.load(open('channels.json')); ga=json.load(open('gather.json')); q=json.load(open('quality.json'))
slug=lambda c: hashlib.md5((c['group']+'|'+c['name']).encode()).hexdigest()[:10]
REJECT={'73d383e72e','8027567569','2e62da2a19','58b0203697','50aa1b68d7','7a1b9f33d3','e00f22f5ea'}
KEEP_OLD={'803b8391dd','b323ee0ad5'}            # AIGAIO TV, Επιλογές: user wants the old logo (made transparent)
VOULI_NAMES={'ΒΟΥΛΗ','ΒΟΥΛΗ2','ΒΟΥΛΗ3'}
def hexc(c): return '#%02x%02x%02x'%tuple(int(round(v)) for v in c[:3])
def colorful(c):
    r,g,b=[x/255 for x in c[:3]]; h,s,v=colorsys.rgb_to_hsv(r,g,b); return s>0.35 and v>0.25
def lum(c): return 0.299*c[0]+0.587*c[1]+0.114*c[2]
def rl(c):
    v=[x/255 for x in c[:3]]; v=[x/12.92 if x<=0.03928 else ((x+0.055)/1.055)**2.4 for x in v]
    return 0.2126*v[0]+0.7152*v[1]+0.0722*v[2]
def contrast(a,b):
    la,lb=sorted((rl(a),rl(b)),reverse=True); return (la+0.05)/(lb+0.05)
def remove_bg(img):
    a=np.asarray(img.convert('RGBA')).astype(float); H,W,_=a.shape
    if H<8 or W<8: return img,None
    al=a[...,3]
    corners=[al[0,0],al[0,W-1],al[H-1,0],al[H-1,W-1]]
    if sum(1 for c in corners if c<30)>=3: return img,None          # already transparent
    rgb=a[...,:3]
    border=np.concatenate([rgb[0],rgb[-1],rgb[:,0],rgb[:,-1]])
    q=(border//24).astype(int); keys=q[:,0]*10000+q[:,1]*100+q[:,2]
    vals,cnt=np.unique(keys,return_counts=True)
    top=vals[cnt.argmax()]; share=cnt.max()/len(keys)
    if share<0.55: return img,'mixed'                                  # photo / gradient: leave as is
    bg=border[keys==top].mean(0)
    dist=np.sqrt(((rgb-bg)**2).sum(-1))
    T_IN,T_OUT=18,70
    seen=np.zeros((H,W),bool); dq=deque()
    for x in range(W):
        for y in (0,H-1):
            if dist[y,x]<T_OUT and not seen[y,x]: seen[y,x]=True; dq.append((y,x))
    for y in range(H):
        for x in (0,W-1):
            if dist[y,x]<T_OUT and not seen[y,x]: seen[y,x]=True; dq.append((y,x))
    while dq:
        y,x=dq.popleft()
        for yy,xx in ((y+1,x),(y-1,x),(y,x+1),(y,x-1)):
            if 0<=yy<H and 0<=xx<W and not seen[yy,xx] and dist[yy,xx]<T_OUT: seen[yy,xx]=True; dq.append((yy,xx))
    alpha=al/255.0
    t=np.clip((dist-T_IN)/(T_OUT-T_IN),0,1)
    alpha=np.where(seen,np.minimum(alpha,t),alpha)
    # Black or white backgrounds also fill letter counters (the holes in a, o, p ...): clear them too.
    if lum(bg)<40 or lum(bg)>225:
        hole=(~seen)&(dist<T_IN+10)
        alpha=np.where(hole,0,alpha); seen=seen|hole
    a3=alpha[...,None]
    col=np.where(seen[...,None]&(a3>0),(rgb-(1-a3)*bg)/np.maximum(a3,1e-3),rgb)
    out=np.dstack([np.clip(col,0,255),alpha*255]).astype('uint8')
    return Image.fromarray(out,'RGBA'),bg
def finish(img):
    bb=img.getchannel('A').point(lambda v:255 if v>20 else 0).getbbox()
    if bb: img=img.crop(bb)
    s=min(1,512/max(img.size)); 
    if s<1: img=img.resize((max(1,round(img.size[0]*s)),max(1,round(img.size[1]*s))),Image.LANCZOS)
    return img
def dominant(img):
    a=np.asarray(img).reshape(-1,4).astype(float); a=a[a[:,3]>160][:,:3]
    if len(a)==0: return None,0,None
    hs=[]; 
    for p in a[::max(1,len(a)//6000)]:
        h,s,v=colorsys.rgb_to_hsv(*(p/255)); hs.append((h,s,v,p))
    col=[x for x in hs if x[1]>0.35 and x[2]>0.25]
    if not col: return None,0,a.mean(0)
    bins={}
    for h,s,v,p in col: bins.setdefault(int(h*18)%18,[]).append(p)
    b=max(bins.values(),key=len)
    return np.median(np.array(b),0),len(b)/len(hs),a.mean(0)
index={}; report=[]
vouli=Image.open('vouli_logo.png').convert('RGBA')
for c in ch:
    k=slug(c); g=ga.get(k,{}); src=None; bgcol=None; note=''
    if c['name'] in VOULI_NAMES and c['group']=='ΠΑΝΕΛΛΑΔΙΚΑ':
        img=vouli; bgcol=np.array([0,57,103.]); note='parliament'
    elif k in q and q[k]['ok'] and k not in REJECT and k not in KEEP_OLD:
        img=Image.open(f'out/{k}.png').convert('RGBA'); note='official'
    elif g.get('old'):
        img=Image.open(f'old/{k}.png').convert('RGBA'); img,bgcol=remove_bg(img); note='old'
        if isinstance(bgcol,str): note+='-'+bgcol; bgcol=None
    else:
        continue
    img=finish(img)
    if img.size[0]<8 or img.size[1]<8: continue
    brand=None; src=''
    if bgcol is not None and colorful(bgcol): brand=bgcol; src='logo-bg'
    elif g.get('theme'):
        t=g['theme'].lstrip('#'); t=''.join(ch2*2 for ch2 in t) if len(t)==3 else t
        tc=np.array([int(t[i:i+2],16) for i in (0,2,4)],float)
        if colorful(tc): brand=tc; src='site-theme'
    dom,share,mean=dominant(img)
    if brand is None and dom is not None and share>=0.12: brand=dom; src='logo-colour'
    tint=None; dark=False
    a=np.asarray(img).reshape(-1,4).astype(float); a=a[a[:,3]>160][:,:3]
    if brand is not None and len(a):
        L=np.array([lum(p) for p in a[::max(1,len(a)//5000)]])
        light=(L>200).mean(); darkp=(L<40).mean()
        near=(np.sqrt(((a-brand)**2).sum(-1))<70).mean()
        med=np.median(a,0)
        if near>0.85 and light<0.05 and darkp<0.05: tint='w'            # monochrome in brand colour -> white
        elif contrast(med,brand)>=2.2: pass                              # readable on the brand tile
        elif light>=0.15 and near>=0.5: pass                              # brand plate with white lettering
        else: brand=None                                                  # not readable -> neutral tile
    if brand is None:
        dark = mean is not None and lum(mean)<95
    # Manual corrections after visual review
    OVR={'2be01eae4f':('#a20275',None),'bfa64361a5':('#6b0b1f',None),'14d015d2ec':('#6b0b1f',None),'4764a1e758':('#6b0b1f',None),
         'bc671664fb':('#6b0b1f',None),'c8581edd39':('#6b0b1f',None),'7a1b9f33d3':('#ba0c15',None),'1c8d64c2dd':(None,None)}
    if k in OVR:
        o=OVR[k]; brand=None if o[0] is None else np.array([int(o[0][i:i+2],16) for i in (1,3,5)],float); tint=o[1]
        dark = brand is None and mean is not None and lum(mean)<95
    img.save(f'final/{k}.png',optimize=True)
    index[(c['group'].strip()+'|'+c['name'].strip()).lower()]={'f':f'{k}.png','bg':hexc(brand) if brand is not None else None,'tint':tint,'dark':bool(dark)}
    report.append((c['name'],note,src,hexc(brand) if brand is not None else '-',tint or '',bool(dark)))
json.dump(index,open('final/index.json','w'),ensure_ascii=False,indent=0)
json.dump(report,open('report.json','w'),ensure_ascii=False)
import collections
print('logos:',len(index),'| with brand colour:',sum(1 for v in index.values() if v['bg']),'| white-tinted:',sum(1 for v in index.values() if v['tint']),'| dark (light tile):',sum(1 for v in index.values() if v['dark']))
print(collections.Counter(r[1] for r in report))
