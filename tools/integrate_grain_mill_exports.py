"""Copy verified native GeckoLib exports, removing coplanar duplicate fill faces.

Original native exports and raw supplied projects remain unchanged. The four
zero-thickness fill surfaces keep their supplied upward grain UVs; opposing
coplanar faces cannot both enter a no-cull runtime material without depth conflict.
"""
from pathlib import Path
import base64
import copy
import hashlib
import json
import shutil

ROOT=Path(__file__).resolve().parents[1]
CONTENT=ROOT/'content/grain_mill'
ASSETS=ROOT/'src/main/resources/assets/britannia_mod'


def integrate():
    source_manifest=json.loads((CONTENT/'source-manifest.json').read_text(encoding='utf-8'))
    for name,expected in source_manifest.items():
        assert hashlib.sha256((CONTENT/'source'/name).read_bytes()).hexdigest()==expected['sha256'],name
    exports=CONTENT/'native-export'
    manifest=json.loads((exports/'manifest.json').read_text(encoding='utf-8'))
    for name,expected in manifest['nativeExport'].items():
        assert hashlib.sha256((exports/name).read_bytes()).hexdigest()==expected,name
    native=json.loads((exports/'grain_mill.geo.json').read_text(encoding='utf-8'))
    model=copy.deepcopy(native)
    bones=model['minecraft:geometry'][0]['bones']
    assert sum(len(bone.get('cubes',[])) for bone in bones)==92
    cleaned=[]
    for bone in bones:
        if bone['name'] not in {f'fill_{stage}' for stage in range(1,5)}: continue
        assert len(bone['cubes'])==1
        cube=bone['cubes'][0]
        assert cube['size'][1]==0 and isinstance(cube['uv'],dict) and 'up' in cube['uv']
        cube['uv']={'up':cube['uv']['up']}
        cleaned.append(bone['name'])
    assert len(cleaned)==4
    geometry=ASSETS/'geo/grain_mill.geo.json'
    geometry.write_text(json.dumps(model,indent=2)+'\n',encoding='utf-8')
    animation=ASSETS/'animations/grain_mill.animation.json'
    shutil.copyfile(exports/'grain_mill.animation.json',animation)
    original=json.loads((CONTENT/'source'/'flour_mill.geo - Converted_1.bbmodel').read_text(encoding='utf-8'))
    texture=ASSETS/'textures/block/grain_mill.png'
    texture.write_bytes(base64.b64decode(original['textures'][0]['source'].split(',',1)[1]))
    assert hashlib.sha256(texture.read_bytes()).hexdigest()==manifest['sourceTextureSha256']
    result={'runtime':{str(path.relative_to(ROOT)).replace('\\','/'):hashlib.sha256(path.read_bytes()).hexdigest()
                       for path in [geometry,animation,texture]},'geometryAdaptation':{'singleUpwardFillFaces':cleaned,
                       'allOtherGeometry':'unchanged native export values'},'nativeMinecraftGate':'NOT RUN'}
    (CONTENT/'runtime-manifest.json').write_text(json.dumps(result,indent=2)+'\n',encoding='utf-8')
    print(json.dumps(result,indent=2))


if __name__=='__main__': integrate()
