"""Bind the native development runtime to the real clean HEAD-bound 0.1.9 bundled jar."""
from pathlib import Path
import argparse,fnmatch,hashlib,json,re,subprocess,zipfile
from functools import cache

ROOT=Path(__file__).resolve().parents[1]
def digest(data):return hashlib.sha256(data).hexdigest()
def canonical(name,data):
    if name.endswith('.json'):
        try:return json.dumps(json.loads(data.decode('utf-8-sig')),sort_keys=True,separators=(',',':'),ensure_ascii=False).encode()
        except (ValueError,UnicodeError):return data.replace(b'\r\n',b'\n')
    if name.endswith(('.toml','.properties','.mcmeta','.txt','.cfg','.yml','.xml')):
        return data.replace(b'\r\n',b'\n')
    return data
@cache
def exclusions():return re.findall(r"exclude '([^']+)'",(ROOT/'build.gradle').read_text(encoding='utf-8'))
def excluded(name):return any(fnmatch.fnmatchcase(name,pattern) for pattern in exclusions())
def snapshot():
    classes={p.relative_to(ROOT/'build/classes/java/main').as_posix():digest(p.read_bytes()) for p in (ROOT/'build/classes/java/main').rglob('*.class') if '/gametest/' not in p.as_posix()}
    resources={}
    for p in (ROOT/'build/resources/main').rglob('*'):
        if not p.is_file():continue
        name=p.relative_to(ROOT/'build/resources/main').as_posix()
        if name=='britannia_mod_build.properties' or excluded(name):continue
        resources[name]=digest(canonical(name,p.read_bytes()))
    return {'scope':'Frozen native development runtime; every production class byte and shipped resource. JSON canonical content; text LF; images/binary exact. QA excluded. No retail-launcher claim.','classes':dict(sorted(classes.items())),'resources':dict(sorted(resources.items()))}
def git(*args):return subprocess.check_output(['git',*args],cwd=ROOT,text=True).strip()
def package(manifest):
    jar=ROOT/'build/libs/britannia_mod-0.1.9-all.jar';expected=json.loads(manifest.read_text(encoding='utf-8'));assert jar.is_file()
    with zipfile.ZipFile(jar) as z:
        names=set(z.namelist());info=dict(line.split('=',1) for line in z.read('britannia_mod_build.properties').decode().splitlines() if '=' in line and not line.startswith('#'))
        assert info['mod.version']=='0.1.9' and info['git.head']==git('rev-parse','HEAD') and info['git.branch']==git('branch','--show-current') and info['git.dirty']=='false',info
        assert not git('status','--porcelain','--untracked-files=no'),'Tracked/index changes remain'
        classes={name:digest(z.read(name)) for name in names if name.startswith('com/seggellion/britannia_mod/') and name.endswith('.class')}
        assert classes==expected['classes'],'Production class bytes differ from the native runtime'
        for name,sha in expected['resources'].items():assert name in names and digest(canonical(name,z.read(name)))==sha,'Native resource differs: '+name
        assert not any(excluded(name) for name in names),'Development fixtures leaked into jar'
        metadata=json.loads(z.read('META-INF/jarjar/metadata.json'));bundled=[r['path'] for r in metadata['jars']]
        assert any('geckolib' in name for name in bundled) and any('nanohttpd' in name for name in bundled),bundled
        for name in bundled:assert name in names and len(z.read(name))>1000,name
    return {'status':'PASS','branch':info['git.branch'],'commit':info['git.head'],'artifact':str(jar),'bytes':jar.stat().st_size,'sha256':digest(jar.read_bytes()),'provenance':info,'productionClasses':len(classes),'nativeResources':len(expected['resources']),'nativeClassManifestExact':True,'nativeResourcesExactUnderDeclaredPolicy':True,'developmentFixturesExcluded':True,'bundled':bundled}
def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('action',choices=['snapshot','package']);p.add_argument('--manifest',type=Path);p.add_argument('--out',type=Path,required=True);a=p.parse_args()
    data=snapshot() if a.action=='snapshot' else package(a.manifest);a.out.parent.mkdir(parents=True,exist_ok=True);a.out.write_text(json.dumps(data,indent=2)+'\n',encoding='utf-8');print(json.dumps({k:v for k,v in data.items() if k not in ['classes','resources']},indent=2))
if __name__=='__main__':main()
