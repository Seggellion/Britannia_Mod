"""C03 renderer anchor states and translated controls; no changes to accepted cannon art."""
from pathlib import Path
import argparse,json
ROOT=Path(__file__).resolve().parents[2]
ASSETS=ROOT/'src/main/resources/assets/britannia_mod'
TEXT={
 'block.britannia_mod.cannon':'Cannon',
 'cannon.britannia_mod.target':'Use a cannon deed on the top of the rear-left foundation block, within reach.',
 'cannon.britannia_mod.owner':'The complete cannon and its clearance must lie within a house or plot you own.',
 'cannon.britannia_mod.quarantine':'Cannon saved data needs administrator inspection. Nothing was consumed.',
 'cannon.britannia_mod.space':'The cannon needs clear air for its body and aiming space, without another installation.',
 'cannon.britannia_mod.loaded':'The cannon, foundation and nearby cells must be within world limits and loaded chunks.',
 'cannon.britannia_mod.floor':'All ten base cells need a flat, sturdy foundation without block entities.',
 'cannon.britannia_mod.entity':'Move players, creatures and loose items out of the cannon clearance first.',
 'cannon.britannia_mod.refused':'Cannon placement was refused. Your deed was not consumed.',
 'cannon.britannia_mod.installed':'Cannon placed. The muzzle faces away from you. Use an axe to request dismantling.',
 'cannon.britannia_mod.inspect':'Cannon: empty. Use an axe to request dismantling.',
 'cannon.britannia_mod.unavailable':'Only the current owner or an administrator may do this. Load the whole installation and check the target and axe.',
 'cannon.britannia_mod.recovery':'This cannon has a protected recovery claim. Hold an axe and use /cannon recover nearby.',
 'cannon.britannia_mod.protocol':'Your client does not support the cannon confirmation. Update it before dismantling.',
 'cannon.britannia_mod.inventory':'Make room for the paid cannon deed. Its recovery claim remains saved.',
 'cannon.britannia_mod.waiting':'Removal is waiting for loaded neighboring chunks. The recovery claim remains saved.',
 'cannon.britannia_mod.returned':'Cannon removed. Any paid deed was returned exactly once.',
 'cannon.britannia_mod.axe':'Cannon members and foundation are reserved. Right-click with an axe for confirmed dismantling.',
 'cannon.britannia_mod.claim':'Recovery claim %s at %s. Stand near its anchor with an axe and use /cannon recover <id>.',
 'cannon.britannia_mod.no_claim':'No accessible cannon recovery claim was found nearby.',
 'cannon.britannia_mod.damaged':'Cannon damage recorded at %2$s. Its paid deed remains protected. Recovery id: %1$s',
 'screen.britannia_mod.grabby.cannon.title':'Dismantle / Recover Cannon',
 'screen.britannia_mod.grabby.cannon.body':'Remove this cannon and return its paid deed? Only its remaining members are removed; unrelated replacement blocks are preserved.',
 'screen.britannia_mod.grabby.cannon.body_infinite':'Remove this cannon? No paid deed is held for return. Unrelated replacement blocks are preserved.',
 'screen.britannia_mod.grabby.cannon.yes':'Dismantle / Recover',
 'screen.britannia_mod.grabby.cannon.no':'Keep it',
}
def encoded(v):return (json.dumps(v,indent=2,ensure_ascii=False)+'\n').encode()
def main():
 p=argparse.ArgumentParser();p.add_argument('--check',action='store_true');args=p.parse_args()
 files={ASSETS/'blockstates/cannon.json':encoded({'variants':{f'facing={facing},part={part}':{'model':'britannia_mod:block/cannon_anchor'} for facing in ['north','east','south','west'] for part in range(36)}}),
        ASSETS/'models/block/cannon_anchor.json':encoded({'textures':{'particle':'britannia_mod:block/cannon'},'elements':[]})}
 for path,data in files.items():
  if args.check:assert path.read_bytes()==data,path
  else:path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes(data)
 lang=ASSETS/'lang/en_us.json';text=lang.read_text(encoding='utf-8-sig');loaded=json.loads(text)
 if args.check:assert all(loaded.get(k)==v for k,v in TEXT.items())
 else:
  missing={k:v for k,v in TEXT.items() if k not in loaded};assert all(loaded[k]==v for k,v in TEXT.items() if k in loaded),'Review existing cannon translations before replacing'
  if missing:
   close=text.rfind('}');prefix=text[:close].rstrip();assert prefix[-1]!=','
   text=prefix+',\n'+',\n'.join('  '+json.dumps(k)+': '+json.dumps(v,ensure_ascii=False) for k,v in missing.items())+'\n'+text[close:]
   lang.write_text(text,encoding='utf-8')
 print('C03 resources: 144 variants, empty renderer anchor, '+str(len(TEXT))+' translations')
if __name__=='__main__':main()
