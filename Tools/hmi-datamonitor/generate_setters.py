"""Index setter declarations from audited supplier class files without loading/executing Java."""
import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
import struct
import zipfile

HERE=Path(__file__).resolve().parent

def declarations(data):
    pos=8
    def u2():
        nonlocal pos
        n=struct.unpack_from('>H',data,pos)[0];pos+=2;return n
    count=u2();pool=[None]*count;i=1
    while i<count:
        tag=data[pos];pos+=1
        if tag==1:
            size=u2();pool[i]=data[pos:pos+size].decode('utf-8',errors='replace');pos+=size
        elif tag in (7,8,16,19,20):pool[i]=u2()
        elif tag in (3,4,9,10,11,12,17,18):pos+=4
        elif tag in (5,6):pos+=8;i+=1
        elif tag==15:pos+=3
        else:raise ValueError('Unknown class constant tag '+str(tag))
        i+=1
    access=u2();owner=pool[pool[u2()]];u2()
    interfaces=[pool[pool[u2()]] for _ in range(u2())]
    def members():
        nonlocal pos
        out=[]
        for _ in range(u2()):
            flags=u2();name=pool[u2()];descriptor=pool[u2()]
            for _ in range(u2()):
                u2();size=struct.unpack_from('>I',data,pos)[0];pos+=4+size
            out.append((flags,name,descriptor))
        return out
    members();methods=members()
    return owner,access,interfaces,methods

def generate(dump,output):
    dump=Path(dump);rows=[];counts=Counter();hashes={}
    main=dump/'vw/hmi/jar/MIBHMI-STD-H42.325.153-bin.jar'
    for layer,path in [('ASL',main),('DSI',main),('DSI',dump/'lge/hmi/jar/MIBHMI-DSI.jar')]:
        hashes[path.name]=hashlib.sha256(path.read_bytes()).hexdigest()
        with zipfile.ZipFile(path) as jar:
            names=set(jar.namelist())
            for name in sorted(names):
                if layer=='ASL':
                    if not name.startswith('de/vw/mib/asl/clientapi/') or not name.endswith('$Requests.class'):continue
                    api=name[:-len('$Requests.class')]
                    if api+'.class' not in names:continue
                    _,_,parents,_=declarations(jar.read(api+'.class'))
                    if 'de/vw/mib/asl/clientapi/ASLClientAPI' not in parents:continue
                else:
                    if not name.startswith('org/dsi/ifc/') or not name.endswith('.class') or '$' in name:continue
                    if not name.rsplit('/',1)[-1].startswith('DSI') or name.endswith('Listener.class'):continue
                    api=name[:-6]
                owner,access,_,methods=declarations(jar.read(name))
                if not access&0x200:continue
                domain=api.split('/')[5] if layer=='ASL' else api.split('/')[3]
                if layer=='ASL' and domain=='car':domain='/'.join(api.split('/')[5:-1])
                for flags,method,descriptor in methods:
                    if not flags&1 or flags&8 or not method.startswith('set') or not descriptor.endswith('V'):continue
                    identity=layer+'|'+api.replace('/','.')+'|'+method+'|'+descriptor
                    rows.append('\t'.join([identity,layer,domain,api.replace('/','.'),method,descriptor,api+'.java']))
                    counts[layer]+=1
    output=Path(output);output.parent.mkdir(parents=True,exist_ok=True)
    output.write_text('# extended-control-setters-v1\n'+'\n'.join(rows)+'\n',encoding='utf-8')
    report=dict(counts=counts,total=len(rows),source_sha256=hashes)
    output.with_suffix('.json').write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps(report,indent=2));return report

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--dump',required=True);parser.add_argument('--output',type=Path,default=HERE/'build/setters.tsv')
    args=parser.parse_args();generate(args.dump,args.output)
