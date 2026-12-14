"""Fit authored textures to factory tile silhouettes; with a two-pixel bevel; supplier RGB is never copied."""
import struct
import zlib
from icon_assets import decode, encode_rgba

# Driving-data shape variants in the hash-gated .153 skin2 dump. Build-time only.
MASK_IDS=(4329,1119,2770,3458)
NAMES=('black','carbon-fibre','cupra')
HIGHLIGHT={'black':110,'carbon-fibre':110,'cupra':110}

def bevel(pixels,alpha,w,h,highlight=42):
    """Two-pixel directional edge light, confined to the exact factory alpha.

    Bottom/left faces catch a clear, tapered highlight; top/right faces shade.
    Interior material pixels remain untouched, including solid black.
    """
    for y in range(h):
        for x in range(w):
            i=y*w+x
            if not alpha[i]:continue
            light=shade=0.0
            for distance,weight in ((1,1.0),(2,0.45)):
                above=alpha[i-distance*w] if y>=distance else 0
                left=alpha[i-distance] if x>=distance else 0
                below=alpha[i+distance*w] if y+distance<h else 0
                right=alpha[i+distance] if x+distance<w else 0
                light=max(light,weight*max(0,alpha[i]-min(below,left))/255.0)
                shade=max(shade,weight*max(0,alpha[i]-min(above,right))/255.0)
            for c in range(3):
                value=pixels[i*4+c]
                pixels[i*4+c]=round(min(255,(value+highlight*light)*(1-0.40*shade)))
    return pixels


def assets(folder,image_data):
    offsets={struct.unpack_from('<I',image_data,56+i*16)[0]:struct.unpack_from('<I',image_data,60+i*16)[0]
             for i in range(struct.unpack_from('<I',image_data,48)[0])}
    masks=[]
    for bitmap in MASK_IDS:
        offset=offsets[bitmap]
        width,height,mode=struct.unpack_from('<hhh',image_data,offset+28)
        length=struct.unpack_from('<I',image_data,offset+12)[0]
        pixels=zlib.decompress(image_data[offset+36:offset+36+length])
        if mode!=4356 or height!=500 or len(pixels)!=width*height*4:raise ValueError('Unexpected tile silhouette')
        masks.append((width,height,pixels[3::4]))
    result={}
    for name in NAMES:
        width,height,texture=(765,500,bytes((0,0,0,255))*(765*500)) if name=='black' else decode((folder/(name+'.png')).read_bytes())
        if (width,height)!=(765,500):raise ValueError('Custom texture must be 765x500 RGBA: '+name)
        for shape,(w,h,alpha) in enumerate(masks):
            if w>width:raise ValueError('Tile silhouette exceeds texture width')
            left=(width-w)//2
            pixels=bytearray(b''.join(texture[(y*width+left)*4:(y*width+left+w)*4] for y in range(h)))
            pixels[3::4]=alpha
            result['moi3/performance/backgrounds/%s-%d.png'%(name,shape)]=encode_rgba(w,h,bevel(pixels,alpha,w,h,HIGHLIGHT[name]))
    return result
