"""Losslessly unpack the supplied 168px RGBA PNGs for the module image provider."""
import struct
import zlib

def encode_rgba(width,height,pixels):
    if len(pixels)!=width*height*4:raise ValueError('Invalid RGBA raster')
    def chunk(kind,data):return struct.pack('>I',len(data))+kind+data+struct.pack('>I',zlib.crc32(kind+data)&0xffffffff)
    rows=b''.join(b'\0'+pixels[y*width*4:(y+1)*width*4] for y in range(height))
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',width,height,8,6,0,0,0))+chunk(b'IDAT',zlib.compress(rows,9))+chunk(b'IEND',b'')

def decode(png):
    if png[:8]!=b'\x89PNG\r\n\x1a\n':raise ValueError('Expected PNG')
    offset=8;compressed=bytearray();header=None
    while offset<len(png):
        size=struct.unpack_from('>I',png,offset)[0];kind=png[offset+4:offset+8]
        data=png[offset+8:offset+8+size]
        if zlib.crc32(kind+data)&0xffffffff!=struct.unpack_from('>I',png,offset+8+size)[0]:raise ValueError('PNG CRC mismatch')
        if kind==b'IHDR':header=struct.unpack('>IIBBBBB',data)
        if kind==b'IDAT':compressed.extend(data)
        offset+=size+12
        if kind==b'IEND':break
    if header is None:raise ValueError('Missing PNG header')
    width,height,depth,color,compression,filtering,interlace=header
    if depth!=8 or color not in (4,6) or (compression,filtering,interlace)!=(0,0,0) or not (0<width<=1024 and 0<height<=1024):raise ValueError('Expected non-interlaced RGBA8 or grayscale-alpha PNG')
    bpp=4 if color==6 else 2
    raw=zlib.decompress(compressed);stride=width*bpp
    if len(raw)!=height*(stride+1):raise ValueError('Invalid PNG raster length')
    result=bytearray();previous=bytearray(stride)
    for y in range(height):
        start=y*(stride+1);mode=raw[start];row=bytearray(raw[start+1:start+1+stride])
        if mode>4:raise ValueError('Unknown PNG filter')
        for x in range(stride):
            left=row[x-bpp] if x>=bpp else 0;up=previous[x];corner=previous[x-bpp] if x>=bpp else 0
            if mode==1:predict=left
            elif mode==2:predict=up
            elif mode==3:predict=(left+up)//2
            elif mode==4:
                p=left+up-corner;a=abs(p-left);b=abs(p-up);c=abs(p-corner)
                predict=left if a<=b and a<=c else up if b<=c else corner
            else:predict=0
            row[x]=(row[x]+predict)&255
        result.extend(row);previous=row
    if color==4:result=bytearray(channel for i in range(0,len(result),2) for channel in (result[i],result[i],result[i],result[i+1]))
    return width,height,bytes(result)

def rgba(png):
    width,height,pixels=decode(png)
    if (width,height)!=(168,168):raise ValueError('Expected 168x168 tile icon')
    return pixels
