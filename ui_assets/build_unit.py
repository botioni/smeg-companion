# genereaza unit.html (dashboard stil unitate) din sabloane + imagini mici embeded
import numpy as np, base64, io, os
from PIL import Image, ImageDraw
D=os.path.dirname(os.path.abspath(__file__)); ROOT=os.path.dirname(D)
# --- fundal 800x480 fara bara (perspectiva puncte) ---
def make_bg():
    H,W=480,800; yy,xx=np.mgrid[0:H,0:W].astype(float)
    out=np.zeros((H,W,3)); b0=np.array([2,5,12.])
    g=np.exp(-(((xx-500)/380.)**2+((yy-380)/300.)**2))
    out[:]=b0+(np.array([6,22,48.])-b0)*g[:,:,None]
    y=0.0; cx=420.
    while y<H-1:
        s=max(2.2+(y-20)*0.0135,2.0); t=y/H; p=1.45*s; yi=int(round(y))
        n=int(W/p)+3
        for i in range(-n,n+1):
            x=cx+i*p; xi=int(round(x))
            if not(0<=xi<W-1): continue
            dd=((x-480)/520.)**2+((y-400)/380.)**2
            a=min(np.clip(1-dd**0.9,0,1)*(0.3+0.7*t**0.6)*1.1,0.95)
            if a<0.04: continue
            sz=2 if (s>6.6 and a>0.4) else 1
            out[yi:yi+sz,xi:xi+sz]=out[yi:yi+sz,xi:xi+sz]*(1-a)+np.array([40,150,235.])*a
        y+=s
    return Image.fromarray(np.clip(out,0,255).astype(np.uint8))
BG=''  # fundal cu puncte scos (nu se vedea); fundal solid

# --- iconite 32x32 alb, desenate x4 apoi micsorate: clopot, pin, pompa ---
S=4; N=32*S
def icon(fn):
    im=Image.new('RGBA',(N,N),(255,255,255,0)); d=ImageDraw.Draw(im); fn(d); return im.resize((32,32),Image.LANCZOS)
W_=(255,255,255,255)
def bell(d):
    d.ellipse([14*S,1*S,18*S,5*S],fill=W_)
    d.pieslice([7*S,3*S,25*S,21*S],180,360,fill=W_)
    d.polygon([(7*S,12*S),(25*S,12*S),(26*S,20*S),(30*S,24*S),(2*S,24*S),(6*S,20*S)],fill=W_)
    d.ellipse([12*S,25*S,20*S,31*S],fill=W_)
def pin(d):
    d.ellipse([7*S,2*S,25*S,20*S],fill=W_); d.polygon([(8*S,15*S),(24*S,15*S),(16*S,30*S)],fill=W_)
    d.ellipse([12*S,7*S,20*S,15*S],fill=(0,0,0,0))
def fuel(d):
    d.rectangle([5*S,4*S,19*S,28*S],fill=W_); d.rectangle([8*S,7*S,16*S,14*S],fill=(0,0,0,0))
    d.rectangle([3*S,27*S,21*S,30*S],fill=W_)
    d.line([(19*S,10*S),(25*S,10*S),(25*S,22*S),(28*S,22*S),(28*S,12*S),(25*S,8*S)],fill=W_,width=2*S)
def spd(d):
    d.arc([3*S,5*S,29*S,31*S],180,360,fill=W_,width=3*S); d.polygon([(14*S,20*S),(18*S,20*S),(24*S,9*S)],fill=W_)
def route(d):
    d.ellipse([3*S,3*S,10*S,10*S],fill=W_); d.ellipse([22*S,22*S,29*S,29*S],fill=W_)
    d.line([(7*S,10*S),(7*S,18*S),(25*S,14*S),(25*S,22*S)],fill=W_,width=2*S)
def alt(d):
    d.polygon([(2*S,28*S),(12*S,8*S),(18*S,18*S),(22*S,12*S),(30*S,28*S)],fill=W_)
sheet=Image.new('RGBA',(192,32))
for i,f in enumerate((bell,pin,fuel,spd,route,alt)): sheet.paste(icon(f),(i*32,0))
b=io.BytesIO(); sheet.save(b,'PNG',optimize=True); IC=base64.b64encode(b.getvalue()).decode()

# --- cronometre Trip 1/2: [1 albastru, 2 albastru, 1 inchis, 2 inchis] 44x44 ---
from PIL import ImageFont
import math
def _font(sz):
    for p in (r'C:/Windows/Fonts/arialbd.ttf',r'C:/Windows/Fonts/segoeuib.ttf'):
        try: return ImageFont.truetype(p,sz)
        except Exception: pass
    return ImageFont.load_default()
def stopwatch(digit,col):
    S2=8; N2=44*S2; im=Image.new('RGBA',(N2,N2),(0,0,0,0)); d=ImageDraw.Draw(im); c=col+(255,)
    cx,cy,r=22*S2,25*S2,13.5*S2
    d.ellipse([cx-r,cy-r,cx+r,cy+r],outline=c,width=int(2*S2))
    for k in range(12):
        a=math.radians(k*30); rr=10.2*S2; x=cx+rr*math.sin(a); y=cy-rr*math.cos(a); q=0.7*S2
        d.ellipse([x-q,y-q,x+q,y+q],fill=c)
    d.rectangle([19*S2,4*S2,25*S2,7*S2],fill=c); d.rectangle([21*S2,7*S2,23*S2,11*S2],fill=c)
    for sgn in (-1,1):
        a=math.radians(sgn*48); x0=cx+r*0.98*math.sin(a); y0=cy-r*0.98*math.cos(a); x1=cx+(r+3.2*S2)*math.sin(a); y1=cy-(r+3.2*S2)*math.cos(a)
        d.line([(x0,y0),(x1,y1)],fill=c,width=int(2.6*S2))
    f=_font(int(15*S2)); tb=d.textbbox((0,0),str(digit),font=f); w=tb[2]-tb[0]; h=tb[3]-tb[1]
    d.text((cx-w/2-tb[0],cy-h/2-tb[1]),str(digit),font=f,fill=c)
    return im.resize((44,44),Image.LANCZOS)
BL=(53,180,255); DK=(20,32,51)
sh2=Image.new('RGBA',(176,44))
for i,(dg,col) in enumerate(((1,BL),(2,BL),(1,DK),(2,DK))): sh2.paste(stopwatch(dg,col),(i*44,0))
b2=io.BytesIO(); sh2.save(b2,'PNG',optimize=True); IC2=base64.b64encode(b2.getvalue()).decode()
sh2.save(os.path.join(D,'trip_sprites.png'))

# --- iconite masina 56x36: [consum canistra, distanta pin+masina, medie masina+dungi, autonomie masina+sageata] ---
CR=(250,246,232)
def car_icon(kind):
    S3=8; W3,H3=56,36; im=Image.new('RGBA',(W3*S3,H3*S3),(0,0,0,0)); d=ImageDraw.Draw(im); c=CR+(255,); w=int(2.4*S3)
    def P(x,y): return (x*S3,y*S3)
    def line(pts,wd=w):
        d.line([P(*p) for p in pts],fill=c,width=wd,joint='curve')
        for p in (pts[0],pts[-1]):
            r=wd/2; x,y=P(*p); d.ellipse([x-r,y-r,x+r,y+r],fill=c)
    def ring(cx,cy,r,wd=w):
        x,y=P(cx,cy); rr=r*S3; d.ellipse([x-rr,y-rr,x+rr,y+rr],outline=c,width=wd)
    if kind=='fuel':
        ox=9
        line([(ox+5,13),(ox+25,13),(ox+27,16),(ox+27,33),(ox+5,33),(ox+5,13)])
        line([(ox+19,13),(ox+19,7),(ox+25,7),(ox+25,13)])
        line([(ox+6,13),(ox+3,8)],int(3*S3))
        line([(ox+9,18),(ox+23,29)],int(2*S3)); line([(ox+23,18),(ox+9,29)],int(2*S3))
        return im.resize((W3,H3),Image.LANCZOS)
    s=0.78 if kind!='range' else 0.70; ox=15 if kind in ('dist','avg') else 2; oy=7
    def C(x,y): return (ox+x*s*0.98, oy+y*s*0.98+2)
    body=[(3,26),(3,19),(8,16),(13,9),(33,8),(45,16),(52,18),(54,21),(54,26)]
    line([C(*p) for p in body],int(2.4*S3))
    line([C(3,26),C(9,26)],int(2.4*S3)); line([C(19,26),C(37,26)],int(2.4*S3)); line([C(47,26),C(54,26)],int(2.4*S3))
    line([C(15,17),C(19,11.5),C(32,11.2),C(40,17),C(15,17)],int(1.8*S3))
    for wx in (14,42):
        x,y=C(wx,27); ring(x,y,4.4*s,int(2.1*S3))
    if kind=='dist':
        ring(7,9,4.2,int(2.4*S3)); line([(7,13.5),(7,27)],int(2.4*S3)); line([(7,27),(11,27)],int(2.6*S3))
    if kind=='avg':
        for yy,xe in ((16,11),(21,12),(26,10)): line([(2,yy),(xe,yy)],int(2.6*S3))
    if kind=='range':
        line([(41,25),(54,25)],int(2.4*S3)); line([(49,20),(54,25),(49,30)],int(2.4*S3)); line([(54,18),(54,32)],int(2.4*S3))
    return im.resize((W3,H3),Image.LANCZOS)
sh3=Image.new('RGBA',(224,36))
for i,k in enumerate(('fuel','dist','avg','range')): sh3.paste(car_icon(k),(i*56,0))
b3=io.BytesIO(); sh3.save(b3,'PNG',optimize=True); IC3=base64.b64encode(b3.getvalue()).decode()
sh3.save(os.path.join(D,'car_sprites.png'))
bgc=Image.new('RGBA',(224*3,36*3),(30,44,66,255)); bgc.alpha_composite(sh3.resize((224*3,36*3),Image.LANCZOS)); bgc.save(os.path.join(D,'car_sprites_preview.png'))

# --- iconite TRASATE din poza (trip_rect.png): consum, distanta, medie + autonomie (masina fara dungi + sageata) ---
import numpy as _np
_PH=Image.open(os.path.join(D,'trip_rect.png')).convert('L')
def trace(box,cw,ch,pad=1):
    c=_PH.crop(box); a=_np.array(c).astype(float); thr=_np.percentile(a,5)+0.66*(_np.percentile(a,99)-_np.percentile(a,5))
    big=c.resize((c.width*8,c.height*8),Image.BICUBIC).filter(ImageFilter.GaussianBlur(2.2))
    m=Image.fromarray(((_np.array(big).astype(float)>thr)*255).astype(_np.uint8)).filter(ImageFilter.GaussianBlur(4))
    m=m.point(lambda v:255 if v>128 else 0)
    bb=m.getbbox(); m=m.crop(bb)
    sc=min((cw-2*pad)/m.width,(ch-2*pad)/m.height)
    tw,th=max(1,int(m.width*sc*4)),max(1,int(m.height*sc*4))
    m4=m.resize((tw,th),Image.LANCZOS)
    cell=Image.new('L',(cw*4,ch*4),0); cell.paste(m4,((cw*4-tw)//2,(ch*4-th)//2))
    al=cell.resize((cw,ch),Image.LANCZOS)
    out=Image.new('RGBA',(cw,ch),CR+(0,)); out.putalpha(al); return out
from PIL import ImageFilter
CW,CH=72,32
i_fuel=trace((515,210,565,258),CW,CH)
i_dist=trace((498,282,590,322),CW,CH)
i_avg=trace((498,355,590,395),CW,CH)
# autonomie: masina din 'avg' (fara dungi) + sageata cu bara
_avg=trace((498+26,355,590,395),46,CH)   # taie dungile din stanga
_rg=Image.new('RGBA',(CW,CH),CR+(0,)); _rg.alpha_composite(_avg,(0,0))
_d=ImageDraw.Draw(_rg); 
_im4=Image.new('RGBA',(CW*4,CH*4),(0,0,0,0)); _d4=ImageDraw.Draw(_im4); _c=CR+(255,); _w=10
_d4.line([(50*4,16*4),(68*4,16*4)],fill=_c,width=_w); _d4.line([(61*4,9*4),(68*4,16*4),(61*4,23*4)],fill=_c,width=_w,joint='curve'); _d4.line([(69*4,8*4),(69*4,24*4)],fill=_c,width=_w)
_rg.alpha_composite(_im4.resize((CW,CH),Image.LANCZOS))
# autonomie (firmware 1207): sageata -> pompa de combustibil cu fereastra si furtun, redesenata curat
def _range_icon():
    Sx=8; im=Image.new('RGBA',(CW*Sx,CH*Sx),(0,0,0,0)); d=ImageDraw.Draw(im); c=CR+(255,)
    def L(pts,wd):
        pp=[(x*Sx,y*Sx) for x,y in pts]; d.line(pp,fill=c,width=int(wd*Sx),joint='curve')
        for p in (pp[0],pp[-1]):
            r=wd*Sx/2; d.ellipse([p[0]-r,p[1]-r,p[0]+r,p[1]+r],fill=c)
    L([(2,16),(22,16)],2.6); L([(15,9),(23,16),(15,23)],2.6)                    # sageata
    L([(33,5),(53,5),(53,29),(33,29),(33,5)],2.5)                               # corp pompa
    L([(36,9),(50,9),(50,15),(36,15),(36,9)],1.7)                               # fereastra
    L([(30,29),(56,29)],2.6)                                                    # baza
    L([(53,12),(58,12),(58,24),(61,26),(64,23),(64,13),(60,9)],2.2)             # furtun + pistol
    bb=im.getbbox(); g=im.crop(bb); sc=min((CW-2)*Sx/g.width,(CH-2)*Sx/g.height); g=g.resize((int(g.width*sc),int(g.height*sc)),Image.LANCZOS)
    out=Image.new('RGBA',(CW*Sx,CH*Sx),(0,0,0,0)); out.alpha_composite(g,((CW*Sx-g.width)//2,(CH*Sx-g.height)//2))
    return out.resize((CW,CH),Image.LANCZOS)
_rg=_range_icon()
sh3=Image.new('RGBA',(CW*4,CH))
for i,ic in enumerate((i_fuel,i_dist,i_avg,_rg)): sh3.paste(ic,(i*CW,0))
b3=io.BytesIO(); sh3.save(b3,'PNG',optimize=True); IC3=base64.b64encode(b3.getvalue()).decode()
sh3.save(os.path.join(D,'car_sprites.png'))
bgc=Image.new('RGBA',(CW*4*3,CH*3),(30,44,66,255)); bgc.alpha_composite(sh3.resize((CW*4*3,CH*3),Image.LANCZOS)); bgc.save(os.path.join(D,'car_sprites_preview.png'))
tpl=open(os.path.join(D,'unit_template.html'),encoding='utf-8').read()
html=tpl.replace('@@BG@@',BG).replace('@@IC@@',IC).replace('@@IC2@@',IC2).replace('@@IC3@@',IC3)
open(os.path.join(ROOT,'unit.html'),'w',encoding='utf-8',newline='\n').write(html)
print('unit.html',len(html),'bytes; bg',len(BG),'ic',len(IC))
