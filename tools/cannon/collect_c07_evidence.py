"""Seal C07 tests, original native frames, normal restart, and both clean 0.1.9 packages."""
from pathlib import Path
import argparse, hashlib, json, shutil, subprocess, tomllib, zipfile
import xml.etree.ElementTree as ET
from prepare_c01_fixture import ROOT, SOURCE

def sha(p):
    return hashlib.sha256(p.read_bytes()).hexdigest()

def read(p):
    return json.loads(p.read_text(encoding='utf-8'))

def write(p, value):
    p.write_text(json.dumps(value, indent=2, ensure_ascii=False)+'\n', encoding='utf-8', newline='\n')

def git(*args):
    return subprocess.check_output(['git', *args], cwd=ROOT, text=True).strip()

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--run-name',default='appliance-dedicated-cannon-c07-v2')
    parser.add_argument('--server-log',default='final-tests.log')
    a=parser.parse_args()
    assert Path(a.run_name).name==a.run_name and a.run_name.startswith('appliance-dedicated-cannon-c07')
    out=ROOT/'docs/cannon/evidence-c07';out.mkdir(exist_ok=True)
    native=out/'native';native.mkdir(exist_ok=True)
    world=ROOT/'run'/a.run_name/'Appliance Dedicated Acceptance'
    state=read(world/'cannon-c07-state.json');reload=read(world/'cannon-c07-reload.json')
    assert state['status']=='PASS' and len(state['results'])==20
    rows=state['results'];assert [r['count'] for r in rows]==[1,2,3,4,4,0,1,2,3,4,0,1,2,3,4,4,4,0,1,2]
    assert rows[5]['inventory_balls']==rows[10]['inventory_balls']==4
    assert rows[15]['inventory_balls']==rows[16]['inventory_balls']==0
    assert rows[17]['owed']==4 and rows[17]['cancelled_drop_admissions']>0
    assert reload['status']=='PASS' and reload['normal_restart'] and reload['pending_before']==4 and reload['pending_after']==0
    assert reload['standing_count']==2 and len(reload['drops'])==4
    for name in ['cannon-c07-state.json','cannon-c07-reload.json','cannon-c07-fixture.json']:
        shutil.copyfile(world/name,native/name)
    failed_world=ROOT/'run/appliance-dedicated-cannon-c07/Appliance Dedicated Acceptance'
    failed=read(failed_world/'cannon-c07-state.json')
    assert failed['status']=='FAILED' and failed['id']==5 and len(failed['results'])==5
    attempt=out/'attempt-1';attempt.mkdir(exist_ok=True);shutil.copyfile(failed_world/'cannon-c07-state.json',attempt/'state.json')
    for role in ['dev','guest']:
        origin=ROOT/('run/appliance-dedicated-cannon-c07-'+role);r=read(origin/'cannon-c07-native.json')
        assert r['status']=='FAILED';dest=attempt/role;dest.mkdir(exist_ok=True);shutil.copyfile(origin/'cannon-c07-native.json',dest/'report.json')
        for frame in r['events']:
            if frame.get('kind')=='NATIVE_FRAMEBUFFER':
                p=origin/frame['png'];assert sha(p)==frame['sha256'];shutil.copyfile(p,dest/p.name)
    write(out/'attempts.json',{'focused_units_first':{'result':'5 failures / 104','cause':'Asset tests used test working directory instead of britannia.projectDir; corrected paths.'},'server_first':{'result':'90 / 91 required passed','cause':'Assertion inspected detached input object after inventory replacement; corrected to inspect live hand.'},'resources_first':{'result':'0 errors / 14 warnings','cause':'Internal touching voxel faces overlapped; corrected with external union mesh.'},'native_first':{'stage':5,'result':'FAILED','cause':'Driver toggled Shift only at use, without allowing crouch pose/aim to settle; corrected to hold production key mapping before use. No gameplay change.'}})
    frames=[]
    for role,count in [('dev',21),('guest',20)]:
        client=ROOT/'run'/(a.run_name+'-'+role);report=read(client/'cannon-c07-native.json')
        assert report['status']=='ACQUIRED_PENDING_PIXEL_REVIEW',report.get('reason')
        dest=native/role;dest.mkdir(exist_ok=True);shutil.copyfile(client/'cannon-c07-native.json',dest/'report.json')
        images=[r for r in report['events'] if r.get('kind')=='NATIVE_FRAMEBUFFER'];assert len(images)==count
        for f in images:
            p=(client/f['png']).resolve();assert p.is_relative_to(client.resolve()) and sha(p)==f['sha256']
            shutil.copyfile(p,dest/p.name);frames.append({'role':role,'file':(dest/p.name).relative_to(ROOT).as_posix(),'sha256':sha(p),'label':f['label']})
    tests=[];junit=out/'junit';junit.mkdir(exist_ok=True)
    skipped_cases=[]
    for p in sorted((ROOT/'build/test-results/test').glob('TEST-*.xml')):
        root=ET.parse(p).getroot();attrs=root.attrib;assert attrs['failures']==attrs['errors']=='0'
        tests.append({k:attrs[k] for k in ['name','tests','skipped']});shutil.copyfile(p,junit/p.name)
        skipped_cases.extend((root.attrib['name'],c.attrib['name']) for c in root.findall('testcase') if c.find('skipped') is not None)
    total=sum(int(r['tests']) for r in tests);skipped=sum(int(r['skipped']) for r in tests)
    assert (total,skipped,len(tests))==(4791,23,604),(total,skipped,len(tests))
    old_skips=[]
    for p in (ROOT/'docs/cannon/evidence-c06/junit').glob('TEST-*.xml'):
        root=ET.parse(p).getroot();old_skips.extend((root.attrib['name'],c.attrib['name']) for c in root.findall('testcase') if c.find('skipped') is not None)
    assert sorted(skipped_cases)==sorted(old_skips)
    write(out/'skip-regression.json',{'status':'UNCHANGED','count':len(skipped_cases),'cases':sorted(skipped_cases)})
    logs={}
    for p in sorted((ROOT/'build/cannon-c07').glob('*.log')):
        content=p.read_text(encoding='utf-8',errors='replace')
        logs[p.name]={'sha256':sha(p),'receipts':[s[:1500] for s in content.splitlines() if any(v in s for v in ['BUILD SUCCESSFUL','BUILD FAILED','required tests','CANNON_C07_','verifyDeployableJar:','error(s)','failed at'])]}
    server=(ROOT/'build/cannon-c07'/a.server_log).read_text(encoding='utf-8',errors='replace')
    assert 'BUILD SUCCESSFUL' in server and 'All 96 required tests passed' in server
    assert '0 error(s), 0 warning(s)' in (ROOT/'build/cannon-c07/resources-final.log').read_text(encoding='utf-8')
    baseline=read(ROOT/'build/cannon-c07/start.json')
    for name,record in baseline['c06_package'].items():
        assert sha(ROOT/'build/cannon-c07/c06-package'/name)==record['sha256']
    assert sha(ROOT/'build/cannon-c07/c06-source.zip')==baseline['source_archive_sha256']
    prior=read(ROOT/'docs/cannon/evidence-c06/verification.json')
    for name,digest in read(ROOT/'docs/cannon/evidence-c06/evidence-manifest.json')['files'].items():
        # C06 manifest paths are relative to its evidence directory.
        assert sha(ROOT/'docs/cannon/evidence-c06'/name)==digest
    marker=read(world/'cannon-c07-fixture.json');assert sha(SOURCE/'level.dat')==marker['source_level_dat_sha256']
    art=read(ROOT/'content/cannon/art-manifest.json');assert all(sha(ROOT/n)==digest for n,digest in art['outputs'].items())
    assert git('branch','--show-current')=='patch-19' and not git('status','--porcelain','--untracked-files=no')
    identity=git('rev-parse','HEAD');changed=git('diff','--name-only',baseline['head'],'HEAD').splitlines()
    unchanged={n:d for n,d in prior['source_sha256'].items() if n not in changed}
    assert all(sha(ROOT/n)==d for n,d in unchanged.items())
    resources=['assets/britannia_mod/geo/cannon.geo.json','assets/britannia_mod/textures/block/cannon.png','assets/britannia_mod/animations/cannon.animation.json','assets/britannia_mod/models/item/cannon_ball.json','assets/britannia_mod/lang/en_us.json','data/britannia_mod/recipe/powder_keg.json','assets/britannia_mod/blockstates/cannonball_pile.json']
    resources += ['assets/britannia_mod/models/block/cannonball_pile_'+str(n)+'.json' for n in range(1,5)]
    packages={};compiled_root=ROOT/'build/classes/java/main'
    for name in ['britannia_mod-0.1.9-all.jar','britannia_mod-0.1.9-thin.jar']:
        p=ROOT/'build/libs'/name
        with zipfile.ZipFile(p) as jar:
            assert not any('/gametest/' in n or 'cannon_art_preview' in n or 'britannia_cannon_c07/' in n for n in jar.namelist())
            info=jar.read('britannia_mod_build.properties').decode();assert all(s in info for s in ['mod.version=0.1.9','git.branch=patch-19','git.dirty=false',identity])
            assert any(m['modId']=='britannia_mod' and m['version']=='0.1.9' for m in tomllib.loads(jar.read('META-INF/neoforge.mods.toml').decode())['mods'])
            for source in changed:
                if source.startswith('src/main/java/') and source.endswith('.java') and '/gametest/' not in source:
                    relative=Path(source).relative_to('src/main/java');matches=list((compiled_root/relative.parent).glob(relative.stem+'*.class'));assert matches
                    for c in matches:assert jar.read(c.relative_to(compiled_root).as_posix())==c.read_bytes()
            for c in (compiled_root/'com/seggellion/britannia_mod/cannon').rglob('*.class'):
                assert jar.read(c.relative_to(compiled_root).as_posix())==c.read_bytes()
            for resource in resources:assert jar.read(resource)==(ROOT/'src/main/resources'/resource).read_bytes()
            if name.endswith('-all.jar'):
                assert jar.getinfo('META-INF/jarjar/geckolib-neoforge-1.21.1-4.6.6.jar').file_size>0
                assert jar.getinfo('META-INF/jarjar/nanohttpd-2.2.0.jar').file_size>0
        packages[name]={'bytes':p.stat().st_size,'sha256':sha(p)}
    review=ROOT/'docs/cannon/C07_PIXEL_REVIEW.md';review_text=review.read_text(encoding='utf-8') if review.exists() else ''
    reviewed='**PASS**' in review_text and all(Path(f['file']).name in review_text for f in frames)
    sources={n:sha(ROOT/n) for n in changed if n.startswith(('src/','tools/','content/')) or n=='build.gradle'}
    result={'status':'PASS' if reviewed else 'VERIFIED_PENDING_PIXEL_REVIEW','branch':'patch-19','version':'0.1.9','artifact_source_head':identity,'packages':packages,'unit_tests':{'total':total,'passed':total-skipped,'skipped':skipped,'classes':len(tests)},'server_required':96,'native_stages':rows,'normal_restart':reload,'frames':frames,'logs':logs,'source_sha256':sources,'unchanged_sources':unchanged,'art_sha256':art['outputs'],'source_world_sha256':marker['source_level_dat_sha256'],'baseline':baseline,'scope':'Local C07 development-class native review and clean matching JAR; C08 retail qualification and hard-crash atomicity remain separate.'}
    write(out/'verification.json',result)
    print(json.dumps({'status':result['status'],'units':result['unit_tests'],'server':96,'frames':len(frames),'packages':packages},indent=2))

if __name__=='__main__':main()
