"""Offline module manifest/Java 8/conflict checks shared by build tools."""
import hashlib
from pathlib import Path
import re
import zipfile
import json

PATCH='de/vw/mib/appadapter/seat_cartile/services/tilegeneral/TileGeneralServiceImpl.class'
# Settings-screen hook (TilePatch): the one reviewed factory-return hook in the view handler factory; owned by tile-runtime only.
SETTINGS_PATCH='de/vw/mib/view/internal/LocalViewHandlerFactory.class'
# Background hook (TilePatch): AbstractNodeController.attachCloneFactory; also owned by tile-runtime only.
NODE_PATCH='de/vw/mib/view/internal/tree/AbstractNodeController.class'
FACTORY_TILES_PATCH='de/vw/mib/configuration/internal/ConfigurationManagerImpl.class'
STOCK_PAGE_PATCH='de/vw/mib/appadapter/seat_carcontrolstile/services/tilegeneral/TileGeneralClientApiCommunicator.class'
NAV_TILE_GUIDANCE_PATCH='de/vw/mib/appadapter/seat_navtile/services/GuidanceService.class'
DRIVING_PROFILE_OVERRIDES=(
    'de/vw/mib/asl/clientapi/car/fpa/controller/DrivingModeViewOptionsController$1.class',
    'de/vw/mib/asl/clientapi/car/fpa/controller/DrivingModeProfileChangeController.class')
TILE_RUNTIME_OVERRIDES=(PATCH,SETTINGS_PATCH,NODE_PATCH,FACTORY_TILES_PATCH,STOCK_PAGE_PATCH,NAV_TILE_GUIDANCE_PATCH)+DRIVING_PROFILE_OVERRIDES
def sha(path):return hashlib.sha256(Path(path).read_bytes()).hexdigest()

def add(archive,name,data):
    item=zipfile.ZipInfo(name,(1980,1,1,0,0,0));item.compress_type=zipfile.ZIP_DEFLATED
    archive.writestr(item,data)

def manifest(values):
    lines=[]
    for key,value in values.items():
        line=key+': '+value
        while len(line)>70:lines.append(line[:70]);line=' '+line[70:]
        lines.append(line)
    return '\r\n'.join(lines)+'\r\n\r\n'

def attributes(data):
    text=data.decode('utf-8').replace('\r\n','\n').replace('\n ','')
    return dict(line.split(': ',1) for line in text.split('\n\n',1)[0].splitlines() if ': ' in line)

def inspect(path,occupied,target):
    with zipfile.ZipFile(path) as archive:
        attrs=attributes(archive.read('META-INF/MANIFEST.MF'));identity=attrs.get('Moi3-Module-Id','')
        if not re.fullmatch('[a-z][a-z0-9-]{0,47}',identity):raise ValueError('Invalid module ID')
        if attrs.get('Moi3-Module-Api')!='1':raise ValueError('Unsupported module API')
        if attrs.get('Moi3-Target-Main-SHA256')!=target:raise ValueError('Module targets another supplier build')
        declared=set(filter(None,attrs.get('Moi3-Module-Overrides','').split(',')));found=set();classes=set()
        for name in archive.namelist():
            if not name.endswith('.class'):continue
            if name in classes or name in occupied:raise ValueError('Duplicate class across enabled modules: '+name)
            classes.add(name)
            if name.startswith(('moi3/oncar/','java/','javax/','sun/','jdk/','org/osgi/')):raise ValueError('Reserved class namespace: '+name)
            if name.startswith(('de/vw/','org/dsi/','com/lge/')):
                if name not in declared:raise ValueError('Undeclared supplier override: '+name)
                found.add(name)
            data=archive.read(name)
            if len(data)<8 or data[:4]!=b'\xca\xfe\xba\xbe' or int.from_bytes(data[6:8],'big')>52:raise ValueError('Not Java 8: '+name)
        if found!=declared:raise ValueError('Override declaration differs from module contents')
        if attrs.get('Moi3-Module-Class','').replace('.','/')+'.class' not in classes:raise ValueError('Module does not own its entry class')
        occupied.update(classes)
        return dict(id=identity,entry=attrs['Moi3-Module-Class'],sha256=sha(path),overrides=sorted(found),
                    requires=sorted(filter(None, attrs.get('Moi3-Module-Requires', '').split(','))))

def validate_release(root):
    root=Path(root);release=json.loads((root/'manifest.json').read_text())
    if sha(root/'loader.jar')!=release['loader_sha256'] or sha(root/'modules.properties')!=release['config_sha256']:
        raise ValueError('Loader/configuration differs from release manifest')
    occupied=set();ids=set()
    for module in release['modules']:
        if not re.fullmatch(r'modules/[a-z][a-z0-9-]{0,47}\.jar',module['jar']):raise ValueError('Invalid module path')
        actual=inspect(root/module['jar'],occupied,release['main_jar_sha256'])
        if any(actual[key]!=module[key] for key in ('id','entry','sha256','overrides')) or actual['id'] in ids:
            raise ValueError('Module differs from release manifest')
        ids.add(actual['id'])
    if not ids:raise ValueError('No enabled modules')
    expected=['format=1','modules='+','.join(m['id'] for m in release['modules'])]
    for module in release['modules']:expected += [module['id']+'.jar='+module['jar'],module['id']+'.sha256='+module['sha256']]
    if (root/'modules.properties').read_text()!='\n'.join(expected)+'\n':raise ValueError('Module configuration differs from release order/contents')
    return release
