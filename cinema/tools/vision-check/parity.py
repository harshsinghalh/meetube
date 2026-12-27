"""Run the production shader and packed textures on headless Mesa GLES. No phone FPS claim."""
import ctypes as c
from pathlib import Path
import math
import os
import sys
import numpy as np

os.environ["EGL_PLATFORM"] = "surfaceless"
os.environ["LIBGL_ALWAYS_SOFTWARE"] = "1"
egl = c.CDLL("libEGL.so.1")
gl = c.CDLL("libGL.so.1")
p, i, f, s = c.c_void_p, c.c_int, c.c_float, c.c_char_p
d = Path(sys.argv[1])
def fn(lib, name, ret, *args):
    call = getattr(lib,name)
    call.argtypes, call.restype = args, ret
    return call
def E(name,ret,*args):
    return fn(egl,"egl"+name,ret,*args)
def G(name,ret,*args):
    return fn(gl,"gl"+name,ret,*args)
def ints(*values):
    return (i*len(values))(*values)

w,h=256,128
display=E("GetDisplay",p,p)(None)
assert E("Initialize",i,p,p,p)(display,None,None)
cfg,num=p(),i()
attributes=ints(0x3033,1,0x3040,4,0x3024,8,0x3023,8,0x3022,8,0x3021,8,0x3038)
assert E("ChooseConfig",i,p,p,p,i,p)(display,attributes,c.byref(cfg),1,c.byref(num)) and num.value
surf=E("CreatePbufferSurface",p,p,p,p)(display,cfg,ints(0x3057,w,0x3056,h,0x3038))
ctx=E("CreateContext",p,p,p,p,p)(display,cfg,None,ints(0x3098,2,0x3038))
assert E("MakeCurrent",i,p,p,p,p)(display,surf,surf,ctx)
for attr in [0x1f01,0x1f02]:
    print(G("GetString",s,i)(attr).decode())

prog=G("CreateProgram",i)()
for src,typ in [("grade.vert",0x8b31),("grade.frag",0x8b30)]:
    shader=G("CreateShader",i,i)(typ)
    code=s((d/src).read_bytes())
    G("ShaderSource",None,i,i,p,p)(shader,1,c.byref(code),None)
    G("CompileShader",None,i)(shader)
    ok=i()
    G("GetShaderiv",None,i,i,p)(shader,0x8b81,c.byref(ok))
    if not ok.value:
        info=c.create_string_buffer(4096)
        G("GetShaderInfoLog",None,i,i,p,p)(shader,4096,None,info)
        raise ValueError(info.value)
    G("AttachShader",None,i,i)(prog,shader)
G("LinkProgram",None,i)(prog)
ok=i()
G("GetProgramiv",None,i,i,p)(prog,0x8b82,c.byref(ok))
assert ok.value
G("UseProgram",None,i)(prog)
loc=G("GetAttribLocation",i,i,s)(prog,b"aPosition")
corners=(f*8)(-1,-1,1,-1,-1,1,1,1)
G("VertexAttribPointer",None,i,i,i,i,i,p)(loc,2,0x1406,0,0,corners)
G("EnableVertexAttribArray",None,i)(loc)
G("Viewport",None,i,i,i,i)(0,0,w,h)
textures=ints(0,0)
G("GenTextures",None,i,p)(2,textures)
def texture(unit, width, height, data):
    assert len(data)==width*height*4
    G("ActiveTexture",None,i)(0x84c0+unit)
    G("BindTexture",None,i,i)(3553,textures[unit])
    for key,val in [(10240,9729),(10241,9729),(10242,33071),(10243,33071)]:
        G("TexParameteri",None,i,i,i)(3553,key,val)
    G("TexImage2D",None,i,i,i,i,i,i,i,i,s)(3553,0,6408,width,height,0,6408,5121,data)
def uniform(name,*values):
    loc=G("GetUniformLocation",i,i,s)(prog,name.encode())
    assert loc>=0
    if name in ["picture","atlas"]:
        G("Uniform1i",None,i,i)(loc,*values)
    elif len(values)==1:
        G("Uniform1f",None,i,f)(loc,*values)
    else:
        G("Uniform2f",None,i,f,f)(loc,*values)
def render():
    G("DrawArrays",None,i,i,i)(5,0,4)
    result=np.empty((h,w,4),np.uint8)
    G("ReadPixels",None,i,i,i,i,i,i,p)(0,0,w,h,6408,5121,result.ctypes.data)
    assert not G("GetError",i)()
    return result
source=(d/"input").read_bytes()
pixels=np.frombuffer(source,np.uint8).reshape(h,w,4)
texture(0,w,h,source)
uniform("picture",0)
uniform("atlas",1)
uniform("detail",0)
uniform("stepSize",1/w,1/h)
for n in (17,33,65):
    cols=math.ceil(math.sqrt(n))
    tx,ty=n*cols,n*math.ceil(n/cols)
    texture(1,tx,ty,(d/f"atlas{n}").read_bytes())
    uniform("columns",cols)
    uniform("atlasSize",tx,ty)
    uniform("n",n)
    uniform("edge",0)
    uniform("enabled",0)
    assert np.array_equal(render(),pixels)
    uniform("enabled",1)
    rgba=render()
    gold=np.fromfile(d/f"gold{n}",dtype=np.uint8).reshape(h,w,4)
    err=np.abs(gold.astype(np.int16)-rgba)
    print(f"{n}³, {w*h} pixels · maximum channel error {err.max()} / 255 · mean {err[:,:,:3].mean():.4f} / 255")
    assert err.max() <= 2
    uniform("edge",.5)
    split=render()
    assert np.array_equal(split[:,:w//2],pixels[:,:w//2]) and np.array_equal(split[:,w//2:],rgba[:,w//2:])
print("Original and split comparison checks passed")

# Repeatedly switch bypass, full and half-frame grades. Read every frame, including
# transitions, so a stale uniform or a retained texture cannot pass this check.
for idx in range(1200):
    mode=idx%3
    uniform("enabled",int(mode!=0))
    uniform("edge",.5 if mode==2 else 0.)
    assert np.array_equal(render(),(pixels,rgba,split)[mode]),idx
uniform("edge",0.)
uniform("detail",.5)
assert not np.array_equal(render(),rgba)
uniform("enabled",0)
assert np.array_equal(render(),pixels)
print("1,200 bypass/full/split frame switches passed. Detail branch and bypass checked.")
