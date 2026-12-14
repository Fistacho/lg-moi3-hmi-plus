"""Extract the supplied H40 skin2 dial pixels; never change supplier resources."""
from pathlib import Path
import hashlib
import json
import struct
import zlib

def _png(width,height,raw):
    def chunk(kind,data):return struct.pack('>I',len(data))+kind+data+struct.pack('>I',zlib.crc32(kind+data)&0xffffffff)
    rows=b''.join(b'\0'+raw[y*width*4:(y+1)*width*4] for y in range(height))
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',width,height,8,6,0,0,0))+chunk(b'IDAT',zlib.compress(rows,9))+chunk(b'IEND',b'')

ASSETS = (1722, 1723, 1724, 1725, 1726, 1727, 1728, 1729, 1730, 1731, 1732, 1733, 1734, 2009)
EXPECTED_IMAGES='2faeb126c31c51cc55c6eb0429010246b7ec48356883549e9f4dc46bd2ca3c60'
EXPECTED_BACKGROUND_IMAGES='7c54eaff5e908b02f0a6841d95127d0d5c3438d1b50511b863615160cca91cf0'


def extract(resources, destination):
    source = Path(resources) / 'skin2/images.mcf'
    data = source.read_bytes()
    if hashlib.sha256(data).hexdigest()!=EXPECTED_IMAGES:
        raise ValueError('Expected the verified H40.272.284 skin2 images.mcf')
    entries = {}
    for i in range(struct.unpack_from('<I', data, 48)[0]):
        tag, identity, offset, size = struct.unpack_from('<4sIII', data, 52 + i * 16)
        entries[identity] = offset
    destination = Path(destination)
    destination.mkdir(parents=True, exist_ok=True)
    for old in list(destination.glob('*.rgba'))+list(destination.glob('*.png')):old.unlink()
    records = []
    for identity in ASSETS:
        offset = entries[identity]
        width, height, mode = struct.unpack_from('<hhh', data, offset + 28)
        packed = struct.unpack_from('<I', data, offset + 12)[0]
        raw = zlib.decompress(data[offset + 36:offset + 36 + packed])
        if mode != 4356 or len(raw) != width * height * 4:
            raise ValueError('Unexpected donor RGBA image: ' + str(identity))
        (destination / (str(identity) + '.png')).write_bytes(_png(width,height,raw))
        records.append(dict(id=identity, width=width, height=height, pixels_sha256=hashlib.sha256(raw).hexdigest()))
    manifest = dict(firmware='H40.272.284', skin=2, source_sha256=hashlib.sha256(data).hexdigest(), images=records)
    (destination / 'provenance.json').write_text(json.dumps(manifest, indent=2))
    return destination


def extract_background(resources, destination):
    """Bundle the verified .153 skin2 full-screen art under the module namespace."""
    source=Path(resources)/'skin2/images.mcf'
    data=source.read_bytes()
    if hashlib.sha256(data).hexdigest()!=EXPECTED_BACKGROUND_IMAGES:
        raise ValueError('Expected the verified .153 skin2 images.mcf')
    entries={struct.unpack_from('<4sIII',data,52+i*16)[1]:struct.unpack_from('<4sIII',data,52+i*16)[2]
             for i in range(struct.unpack_from('<I',data,48)[0])}
    offset=entries[2139]
    width,height,mode=struct.unpack_from('<hhh',data,offset+28)
    packed=struct.unpack_from('<I',data,offset+12)[0]
    raw=zlib.decompress(data[offset+36:offset+36+packed])
    if (width,height,mode)!=(1560,700,4356) or len(raw)!=width*height*4:
        raise ValueError('Unexpected .153 monitor background')
    (Path(destination)/'2139.png').write_bytes(_png(width,height,raw))
