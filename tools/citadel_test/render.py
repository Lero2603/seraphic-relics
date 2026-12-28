"""render.py dumpdir client.jar out.png camera y0 y1 margin tile [x0 x1 z0 z1]: the last four cut out a part"""
import sys,json,zipfile,re,io
import numpy as np
from PIL import Image
d,jar,out,cam,ya,yb,crop,W=sys.argv[1],sys.argv[2],sys.argv[3],*map(int,sys.argv[4:9])
*n,h=map(int,open(d+'/dump.txt').read().split())
A=np.fromfile(d+'/dump.bin','>u2').reshape(h,n[-1],n[0])   # y z x
pal=open(d+'/palette.txt',encoding='utf8').read().split('\n')
z=zipfile.ZipFile(jar); names=set(z.namelist())
J=lambda p: json.loads(z.read('assets/minecraft/'+p+'.json'))
strip=lambda s:s.split(':')[-1]
def model(m):
    tex={};el=None
    while m:
        q=J('models/'+strip(m)); tex={**q.get('textures',{}),**tex}
        if el is None: el=q.get('elements')
        m=q.get('parent')
        if m and 'builtin' in m: break
    return tex,el or []
tc={}
def texture(t):
    if t not in tc:
        try: im=Image.open(io.BytesIO(z.read('assets/minecraft/textures/'+strip(t)+'.png'))).convert('RGBA').crop((0,0,16,16))
        except KeyError: im=Image.new('RGBA',(16,16),(200,0,200,255))
        a=np.array(im)
        if any(k in t for k in('grass_block_top','leaves','short_grass','tall_grass','fern','vine')): a[...,:3]=(a[...,:3]*np.array([.5,.75,.35])).astype('uint8')
        tc[t]=a
    return tc[t]
def rot(b,x,y):
    f,t=np.array(b[0],float)-8,np.array(b[1],float)-8
    for _ in range(x//90%4): f,t=[np.array([v[0],v[2],-v[1]]) for v in(f,t)]
    for _ in range(y//90%4): f,t=[np.array([-v[2],v[1],v[0]]) for v in(f,t)]
    return np.minimum(f,t)+8,np.maximum(f,t)+8
H=W*1.18; SW,SH=2*W+2,int(W+H)+4
def P(x,y,zz): return ((x-zz)/16*W+W+1,(x+zz)/16*W/2-y/16*H+H+1)
def face(cv,o,u,v,img,shade):
    # image spanned by corner o and edges u,v
    M=np.array([[u[0],v[0]],[u[1],v[1]]]); 
    if abs(np.linalg.det(M))<1e-6: return
    Mi=np.linalg.inv(M); yy,xx=np.mgrid[0:SH,0:SW]; q=np.stack([xx+.5-o[0],yy+.5-o[1]]); a=Mi[0,0]*q[0]+Mi[0,1]*q[1]; b=Mi[1,0]*q[0]+Mi[1,1]*q[1]
    e=.02; m=(a>=-e)&(a<1+e)&(b>=-e)&(b<1+e); hh,ww=img.shape[:2]
    c=img[np.clip((b*hh).astype(int),0,hh-1),np.clip((a*ww).astype(int),0,ww-1)].astype(float); c[...,:3]*=shade
    al=np.where(m,c[...,3]/255,0)[...,None]; cv[...,:3]=cv[...,:3]*(1-al)+c[...,:3]*al; cv[...,3:]=np.maximum(cv[...,3:],al*255)
def sprite(s):
    nm=re.match(r'Block\{minecraft:(\w+)\}',s).group(1); pr=dict(p.split('=') for p in re.findall(r'\w+=\w+',s.split('}')[1]))
    if nm in('air','cave_air','void_air','trial_x'): return None
    parts=[]
    fake=None
    if 'chest' in nm: fake=((1,0,1),(15,14,15),(190,130,45))
    elif 'banner' in nm: 
        f=pr.get('facing','north'); fake={'north':((1,-10,14),(15,15,16)),'south':((1,-10,0),(15,15,2)),'east':((0,-10,1),(2,15,15)),'west':((14,-10,1),(16,15,15))}[f]+((120,30,170) if 'purple' in nm else (30,30,35),)
    elif 'skull' in nm: fake=((4,0,4),(12,8,12),(60,60,60) if 'wither' in nm else (200,200,190))
    elif nm in('water','lava'): fake=((0,0,0),(16,14,16),(60,90,200) if nm=='water' else (235,110,20))
    if fake: parts.append(([dict(b=rot(fake[:2],0,cam*90),c=fake[2])]))
    else:
        bs=J('blockstates/'+nm); L=[]
        ok=lambda c: all(str(pr.get(k)) in str(v).lower().split('|') for k,v in c.items())
        if 'variants' in bs:
            for k,v in bs['variants'].items():
                if ok(dict(p.split('=') for p in k.split(',') if p)): L.append(v[0] if isinstance(v,list) else v); break
        else:
            for p in bs['multipart']:
                w=p.get('when',{})
                if ('OR' in w and any(map(ok,w['OR']))) or ('AND' in w and all(map(ok,w['AND']))) or ('OR' not in w and 'AND' not in w and ok(w)): L.append(p['apply'][0] if isinstance(p['apply'],list) else p['apply'])
        for v in L:
            tex,els=model(v['model'])
            def T(r,dep=0):
                r=r if isinstance(r,str) else r.get('sprite','') 
                while r.startswith('#'): r=tex.get(r[1:],'missing'); r=r if isinstance(r,str) else r.get('sprite','')
                return texture(r)
            for e in els: parts.append([dict(b=rot((e['from'],e['to']),v.get('x',0),(v.get('y',0)+cam*90)),e=e,T=T,v=v)])
    cv=np.zeros((SH,SW,4))
    boxes=sorted((p[0] for p in parts),key=lambda q:q['b'][0].sum()+q['b'][1].sum())
    for q in boxes:
        f,t=q['b']; dx,dy,dz=t-f
        def im(side,du,dv):
            if 'c' in q: return np.full((2,2,4),[*q['c'],255],'uint8')
            F=q['e']['faces']; c=F.get(side) or F.get({'up':'up','south':'north','east':'south'}[side]) or next(iter(F.values()))
            a=q['T'](c['texture']); uv=c.get('uv'); 
            if uv is None: uv=[0,16-max(1,dv),max(1,du),16] if side!='up' else [f[0],f[2],t[0],t[2]]
            x0,x1=sorted((int(uv[0]),int(np.ceil(uv[2])))); y0,y1=sorted((int(uv[1]),int(np.ceil(uv[3])))); return a[min(y0,15):max(y1,y0+1),min(x0,15):max(x1,x0+1)]
        e=lambda a,b:(b[0]-a[0],b[1]-a[1])
        if dx>0 and dy>0:
            o=P(f[0],t[1],t[2]); face(cv,o,e(o,P(t[0],t[1],t[2])),e(o,P(f[0],f[1],t[2])),im('south',dx,dy),.78)
        if dz>0 and dy>0:
            o=P(t[0],t[1],t[2]); face(cv,o,e(o,P(t[0],t[1],f[2])),e(o,P(t[0],f[1],t[2])),im('east',dz,dy),.6)
        if dx>0 and dz>0:
            o=P(f[0],t[1],f[2]); face(cv,o,e(o,P(t[0],t[1],f[2])),e(o,P(f[0],t[1],t[2])),im('up',dx,dz),1)
    r=cv.clip(0,255).astype('uint8'); return Image.fromarray(r,'RGBA')
# rotate the world with the camera: (x,z)->(-z,x) per step
B=A[ya:yb,crop:n[-1]-crop,crop:n[0]-crop]
if len(sys.argv)>9: x0,x1,z0,z1=map(int,sys.argv[9:13]); B=B[:,z0:z1,x0:x1]
for _ in range(cam): B=np.rot90(B,-1,axes=(1,2))
hh,mz,m=B.shape
sp=[None]*len(pal); solid=np.zeros(len(pal),bool)
for i in np.unique(B):
    try: sp[i]=sprite(pal[i])
    except Exception as ex: print('skip',pal[i],repr(ex)[:80])
    if sp[i]: a=np.array(sp[i])[...,3]; solid[i]=(a>250).sum()>0.72*SW*SH and not 'glass' in pal[i]
S=solid[B]; hid=np.zeros_like(S); hid[:-1,:-1,:-1]=S[1:,:-1,:-1]&S[:-1,1:,:-1]&S[:-1,:-1,1:]
img=Image.new('RGBA',((m+mz)*W+40,int(W*(m+mz)/2+H*hh)+40),(150,190,235,255))
ys,zs,xs=np.nonzero(~hid&np.array([s is not None for s in sp])[B])
for i in np.argsort(ys+zs+xs,kind='stable'):
    y,q,x=ys[i],zs[i],xs[i]; s=sp[B[y,q,x]]; img.paste(s,(int((x-q)*W+W*mz-W+20),int((x+q)*W/2+(hh-1-y)*H+10)),s)
if max(img.size)>1900: img.thumbnail((1900,1900),Image.LANCZOS)
img.convert('RGB').save(out)
