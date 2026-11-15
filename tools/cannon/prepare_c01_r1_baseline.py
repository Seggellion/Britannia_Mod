"""Preserve accepted C01/C07 identities before the separately versioned geometry correction."""
from pathlib import Path
import hashlib,json,shutil,subprocess,zipfile
from build_cannon_art import ROOT

def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def read(p):return json.loads(p.read_text(encoding='utf-8'))
def main():
    assert subprocess.check_output(['git','branch','--show-current'],cwd=ROOT,text=True).strip()=='patch-19'
    head=subprocess.check_output(['git','rev-parse','HEAD'],cwd=ROOT,text=True).strip()
    assert head=='ef1f3bb0d237d84fa752c446a4afb5a4749ea281'
    build=ROOT/'build/cannon-c01-r1';build.mkdir(exist_ok=True)
    assert not (build/'start.json').exists(),'Preserve existing revision preflight'
    previous=read(ROOT/'docs/cannon/evidence-c07/verification.json')
    assert all(sha(ROOT/n)==d for n,d in previous['source_sha256'].items())
    evidence=read(ROOT/'docs/cannon/evidence-c07/evidence-manifest.json')['files']
    assert all(sha(ROOT/'docs/cannon/evidence-c07'/n)==d for n,d in evidence.items())
    art=read(ROOT/'content/cannon/art-manifest.json');assert all(sha(ROOT/n)==d for n,d in art['outputs'].items())
    archive=ROOT/'content/cannon/revisions/c01-baseline';assert not archive.exists();archive.mkdir(parents=True)
    originals=set(art['outputs'])|{'content/cannon/art-manifest.json','content/cannon/clearance-audit.json','content/cannon/export/cannon-native.geo.json','content/cannon/export/cannon-final.bbmodel','content/cannon/export/editor-roundtrip.json','content/cannon/c03-collision-audit.json','src/main/resources/data/britannia_mod/cannon/collision-source.json'}
    copies={}
    for name in sorted(originals):
        target=archive/name;target.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(ROOT/name,target);copies[name]=sha(target)
    (archive/'baseline.json').write_text(json.dumps({'revision':'c01-baseline','accepted_through':head,'original_paths_sha256':copies,'historical_art_manifest_unchanged':True},indent=2)+'\n',encoding='utf-8',newline='\n')
    packages=build/'c07-package';packages.mkdir()
    for name,row in previous['packages'].items():
        assert sha(ROOT/'build/libs'/name)==row['sha256'];shutil.copyfile(ROOT/'build/libs'/name,packages/name)
    for name in ['verification.json','delivery.json']:
        origin=ROOT/('docs/cannon/evidence-c07' if name=='verification.json' else 'build/cannon-c07')/name
        shutil.copyfile(origin,packages/name)
    tracked=subprocess.check_output(['git','ls-files','content/cannon','docs/cannon','tools/cannon','src/main/java/com/seggellion/britannia_mod/cannon','src/test/java/com/seggellion/britannia_mod/cannon'],cwd=ROOT,text=True).splitlines()
    tracked=sorted(set(tracked)|set(previous['source_sha256']))
    source=build/'c07-source.zip'
    with zipfile.ZipFile(source,'w',zipfile.ZIP_DEFLATED) as z:
        for name in tracked:z.write(ROOT/name,name)
    refs={p.name:sha(p) for p in Path('C:/projects/cannon').iterdir() if p.is_file()}
    result={'branch':'patch-19','head':head,'artifact_source_head':previous['artifact_source_head'],'version':'0.1.9','c07_source_seals':len(previous['source_sha256']),'c07_evidence_seals':len(evidence),'c07_packages':previous['packages'],'source_archive_files':len(tracked),'source_archive_sha256':sha(source),'c01_archive':copies,'reference_sha256':refs,'scope':'C01-R1 visual/geometry correction only; C07 and historical evidence preserved'}
    (build/'start.json').write_text(json.dumps(result,indent=2)+'\n',encoding='utf-8',newline='\n')
    print(json.dumps({k:v for k,v in result.items() if k not in ['c01_archive','reference_sha256']},indent=2))
if __name__=='__main__':main()
