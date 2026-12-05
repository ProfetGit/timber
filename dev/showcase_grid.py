from PIL import Image, ImageSequence
import sys
D="/home/emppu/Projects/Minecraft Datapacks/mods/Timber/docs/showcase/"
files=["timber_oak_chops","POOF","timber_cherry","timber_spruce"]
POOF="/home/emppu/Projects/Minecraft Datapacks/media/Showcase/out/timber227_poof/timber227_poof-plain.webp"
BOX=(13,13,298,172)
U=3            # pixel-art unit
DARK=(30,17,8,255); MID=(135,84,33,255); LIGHT=(213,180,157,255); SHADE=(79,45,16,255)
B=4*U
GAP=12
TW=(836-GAP)//2
W=TW-2*B
H=round(W*159/285)          # border thickness: dark, mid, light, shade
TH=H+2*B
clips=[]
for f in files:
    if f=="POOF":
        fr=[x.convert("RGBA").resize((W,H),Image.LANCZOS) if x.size!=(W,H) else x.convert("RGBA") for x in ImageSequence.Iterator(Image.open(POOF))]
    else:
        im=Image.open(D+f+".webp"); fr=[x.convert("RGBA").crop(BOX).resize((W,H),Image.LANCZOS) for x in ImageSequence.Iterator(im)]
    clips.append(fr)
N=max(len(c) for c in clips)
def retime(cl):
    if len(cl)==N: return cl
    r=[]
    for i in range(N):
        p=i*(len(cl)-1)/(N-1); a=int(p); b=min(a+1,len(cl)-1); w=p-a
        r.append(cl[a] if w<1e-6 else Image.blend(cl[a],cl[b],w))
    return r
clips=[retime(c) for c in clips]
def frame_mask():
    t=Image.new("RGBA",(TW,TH),(0,0,0,0)); p=t.load()
    layers=[DARK,MID,LIGHT,SHADE]
    for y in range(TH):
        for x in range(TW):
            d=min(x,y,TW-1-x,TH-1-y)
            k=d//U
            if k>=4: continue
            p[x,y]=layers[k]
    # notch corners: cut outer unit cell, and soften next
    cu=U
    for (cx,cy) in [(0,0),(TW-cu*2,0),(0,TH-cu*2),(TW-cu*2,TH-cu*2)]:
        for dy in range(cu*2):
            for dx in range(cu*2):
                x,y=cx+dx,cy+dy
                ex=dx if cx==0 else cu*2-1-dx
                ey=dy if cy==0 else cu*2-1-dy
                if ex<cu and ey<cu: p[x,y]=(0,0,0,0)
    # corner studs: light pixel in each corner's mid ring
    return t
fm=frame_mask()
CW,CH=836,TH*2+GAP
out=[]
for i in range(N):
    c=Image.new("RGBA",(CW,CH),(0,0,0,0))
    for k,cl in enumerate(clips):
        t=fm.copy()
        t.alpha_composite(cl[min(i,len(cl)-1)],(B,B))
        # re-apply frame on top edges not needed; content sits inside border
        ox=(k%2)*(TW+GAP); oy=(k//2)*(TH+GAP)
        c.alpha_composite(t,(ox,oy))
    out.append(c)
out[0].save("showcase.webp",save_all=True,append_images=out[1:],duration=16,loop=0,lossless=False,quality=78,method=4,minimize_size=False)
out[60].save("still.png")
print(N,CW,CH)
