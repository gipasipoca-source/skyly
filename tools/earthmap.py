# Terre emerse (R) e luci delle città (G) da Natural Earth, dominio pubblico. Uso: python3 earthmap.py land.geojson places.geojson out.png
import json,sys,math,numpy as np
from PIL import Image,ImageDraw
W,H=2048,1024; S=3
im=Image.new('L',(W*S,H*S),0); d=ImageDraw.Draw(im)
P=lambda p:((p[0]+180)/360*W*S,(90-p[1])/180*H*S)
for f in json.load(open(sys.argv[1]))['features']:
    g=f['geometry']; polys=[g['coordinates']] if g['type']=='Polygon' else g['coordinates']
    for poly in polys:
        d.polygon([P(p) for p in poly[0]],fill=255)
        for hole in poly[1:]: d.polygon([P(p) for p in hole],fill=0)
land=np.asarray(im.resize((W,H),Image.BOX)).astype(float)
L=np.zeros((H,W)); rng=np.random.default_rng(7)
def spot(lon,lat,amp,sig):
    x=(lon+180)/360*W; y=(90-lat)/180*H; r=int(sig*3)+2; k=1/max(.25,math.cos(math.radians(lat)))
    for j in range(int(y)-r,int(y)+r+1):
        if 0<=j<H:
            for i in range(int(x-r*k),int(x+r*k)+1):
                L[j,i%W]+=amp*math.exp(-(((i-x)/k)**2+(j-y)**2)/(2*sig*sig))
for f in json.load(open(sys.argv[2]))['features']:
    q=f['properties']; lon,lat=f['geometry']['coordinates'][:2]; pop=max(q.get('pop_max') or 0,30000); m=math.sqrt(pop/1e6)
    rich=1.25 if (35<lat<60 and -10<lon<40) or (25<lat<50 and -125<lon<-65) or (30<lat<45 and 125<lon<146) else .8
    spot(lon,lat,min(1.1,.35+.32*m)*rich,.55+.35*min(3,m))
    for _ in range(int(min(46,8+13*m)*rich*(1.7 if rich>1 else 1))):
        a,b=lon+rng.normal()*2.1/max(.4,math.cos(math.radians(lat))),lat+rng.normal()*1.6
        i,j=int((a+180)/360*W)%W,int((90-b)/180*H)
        if 0<=j<H and land[j,i]>150: spot(a,b,rng.uniform(.12,.5)*rich,.45)
out=np.dstack([land,np.clip(L,0,1)**.9*255,np.zeros((H,W))]).astype('uint8'); Image.fromarray(out).save(sys.argv[3],optimize=True)
