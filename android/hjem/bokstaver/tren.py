import collections
import multiprocessing as mp
import pathlib

import numpy as np
from sklearn.neural_network import MLPClassifier

HER = pathlib.Path(__file__).parent


def punkter(st,N=40):
    P=[];L=sum(np.hypot(*np.diff(s[:,:2],axis=0).T).sum() if len(s)>1 else 0 for s in st) or 1.
    P=[];R=[]
    for s in st:
        s=s[:,:2]
        if len(s)<2: P.append(s[:1]);R.append(np.zeros((1,2)));continue
        d=np.hypot(*np.diff(s,axis=0).T);c=np.r_[0,np.cumsum(d)];n=max(2,int(round(N*c[-1]/L)))
        t=np.linspace(0,c[-1],n);p=np.c_[np.interp(t,c,s[:,0]),np.interp(t,c,s[:,1])]
        g=np.gradient(p,axis=0) if n>1 else np.zeros((n,2));g/=np.hypot(*g.T)[:,None]+1e-9
        P.append(p);R.append(g)
    return np.concatenate(P),np.concatenate(R)

def feat(st,G=6,N=64,mn=.3):
    p,g=punkter(st,N);a=p.min(0);w,h=np.ptp(p,axis=0);m=max(w,h,1e-6)
    W=max(w,mn*m);H=max(h,mn*m)
    x=(p[:,0]-a[0]-w/2)/W+.5;y=(p[:,1]-a[1]-h/2)/H+.5
    f=np.zeros((4,G,G));th=np.arctan2(g[:,1],g[:,0])%np.pi/(np.pi/4)
    ok=np.hypot(*g.T)>.5
    gx=np.clip(x*(G-1),0,G-1.001);gy=np.clip(y*(G-1),0,G-1.001)
    ix,iy=gx.astype(int),gy.astype(int);fx,fy=gx-ix,gy-iy;k=th.astype(int)%4;fk=th-np.floor(th)
    for dx,wx in((0,1-fx),(1,fx)):
        for dy,wy in((0,1-fy),(1,fy)):
            for dk,wk in((0,1-fk),(1,fk)): np.add.at(f,((k+dk)%4,iy+dy,ix+dx),wx*wy*wk*ok)
    f=np.sqrt(f/len(p)*G).ravel()
    ends=np.zeros((2,3,3))
    for s in st:
        for e,q in((0,s[0]),(0,s[-1])):
            u=np.clip(((q[0]-a[0]-w/2)/W+.5)*2,0,1.999);v=np.clip(((q[1]-a[1]-h/2)/H+.5)*2,0,1.999)
            for dx,wx in((0,1-u%1),(1,u%1)):
                for dy,wy in((0,1-v%1),(1,v%1)): ends[e,int(v)+dy,int(u)+dx]+=wx*wy*.3
    return np.r_[f,ends[0].ravel(),[np.log(max(w,.1*m)/max(h,.1*m))*.4]]

def kurve(o):
    ut=[];jevn=False
    seg=[];cur=[]
    for t in o.split():
        if t[0]=='~': jevn=True;t=t[1:]
        cur.append([float(v) for v in t.split(',')])
    p=np.array(cur)
    if not jevn or len(p)<3: return p
    q=np.r_[[2*p[0]-p[1]],p,[2*p[-1]-p[-2]]] ; r=[p[0]]
    for i in range(1,len(q)-2):
        a,b,c,d=q[i-1:i+3]
        for u in np.linspace(0,1,7)[1:]: r.append(.5*(2*b+(c-a)*u+(2*a-5*b+4*c-d)*u*u+(3*b-a-3*c+d)*u**3))
    return np.array(r)

RAW=[(l[0],l[2:].strip().split(' / ')) for l in open(HER / 'former.txt') if l.strip()]
RAW=[(b,s) for b,s in RAW if b.isascii() and b.isalpha()]
def lag(a):
    seed,n=a;r=np.random.default_rng(seed);X=[];Y=[]
    ant=collections.Counter(b for b,_ in RAW)
    w=np.array([1/ant[b]**.6 for b,_ in RAW]);w/=w.sum()
    for i in r.choice(len(RAW),n,p=w):
        b,ss=RAW[i];sig=r.uniform(.2,1.0);A=np.array([[r.uniform(.65,1.45),-r.uniform(-.25,.55)],[r.normal(0,.09),1]])
        lave=r.normal(0,1,(2,3));st=[]
        for s in ss:
            t=s.split();rund='~' in s and True;q=np.array([[float(v) for v in x.strip('~').split(',')] for x in t])
            q=q+r.normal(0,sig,q.shape)
            if len(ss)>1: q=q+r.normal(0,.45,2); c=q.mean(0); q=c+(q-c)*r.uniform(.8,1.2)
            if not rund and len(q)>2 and r.random()<.5: rund=True; q=np.concatenate([q[:1]]+[[ (q[k]*2+q[k-1])/3,q[k],(q[k]*2+q[k+1])/3] for k in range(1,len(q)-1)]+[q[-1:]])
            if not rund and len(q)==2: 
                d=q[1]-q[0];q=np.array([q[0],q.mean(0)+np.array([-d[1],d[0]])*r.normal(0,.07),q[1]]);rund=True
            p=kurve(('~' if rund else '')+' '.join('%f,%f'%tuple(v) for v in q))
            if r.random()<.25:
                e=p[-1]+r.normal(0,.9,2);p=np.r_[p,[e]]
            if r.random()<.15: p=np.r_[[p[0]+r.normal(0,.9,2)],p]
            u=p/10
            p=p+np.c_[lave[0,0]*np.sin(2.5*u[:,1]+lave[0,1]*3),lave[1,0]*np.sin(2.5*u[:,0]+lave[1,1]*3)]*.5
            st.append(p@A.T)
        if len(st)>1 and r.random()<.15:
            k=r.integers(len(st)-1);st[k:k+2]=[np.r_[st[k],st[k+1]]]
        X.append(feat(st));Y.append(b)
    return X,Y
def syn(n,seed=0):
    with mp.Pool(4) as P: R=P.map(lag,[(seed+i,n//16) for i in range(16)])
    return np.array(sum((a for a,_ in R),[])),np.array(sum((b for _,b in R),[]))

def strok(r,b=None):
    while True:
        i=r.integers(len(RAW))
        if b is None or RAW[i][0]==b: break
    bb,ss=RAW[i];A=np.array([[r.uniform(.6,1.3),-r.uniform(-.2,.4)],[0,1]])*r.uniform(.6,1.1);st=[]
    for s in ss:
        q=np.array([[float(v) for v in x.strip('~').split(',')] for x in s.split()]);q=q+r.normal(0,.5,q.shape)
        st.append(kurve(('~' if '~' in s else '')+' '.join('%f,%f'%tuple(v) for v in q))@A.T)
    return st
def skrot(a):
    seed,n=a;r=np.random.default_rng(seed+999);X=[]
    while len(X)<n:
        A,B=strok(r),strok(r);x=np.concatenate(A);y=np.concatenate(B)
        if r.random()<.7: off=np.array([x[:,0].max()-y[:,0].min()+r.uniform(-.5,4),r.normal(0,1)])
        else: off=r.normal(0,1.2,2)
        B=[b+off for b in B]
        g=r.random()
        if g<.6: st=A+B
        elif g<.8: st=A[-1:]+B
        else: st=A+B[:1]
        if r.random()<.2: st=st+[b+off+np.array([np.ptp(y[:,0])+2,0]) for b in strok(r)]
        X.append(feat(st))
    return X
def tren(n=64000,h=64,seed=1):
    XS,YS=syn(n,seed*100)
    with mp.Pool(4) as P: J=np.array(sum(P.map(skrot,[(i+seed*100,n//5//16) for i in range(16)]),[]))
    m=MLPClassifier((h,),alpha=2e-3,max_iter=14,batch_size=256,learning_rate_init=2e-3,random_state=seed).fit(np.r_[XS,J],np.r_[YS,['~']*len(J)])
    return m


if __name__ == '__main__':
    m = tren(n=112000)
    ut = [np.array([len(m.coefs_[0]), len(m.intercepts_[0]), len(m.classes_)], '<i4').tobytes(), ''.join(m.classes_).encode()]
    for a in (m.coefs_[0], m.intercepts_[0], m.coefs_[1], m.intercepts_[1]):
        s = np.abs(a).max() / 32767
        ut += [np.array([s], '<f4').tobytes(), np.round(a / s).astype('<i2').tobytes()]
    (HER.parent / 'src/main/res/raw/bokstaver.bin').write_bytes(b''.join(ut))
