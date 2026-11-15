"""Scoped C05 translations; preserve all unrelated language entries and accepted models."""
import argparse,json,re
from prepare_c01_fixture import ROOT
VALUES={
 'cannon.britannia_mod.shot_room':'Make room for the remaining powder keg before firing.',
 'cannon.britannia_mod.shot_blocked':'The muzzle or initial firing path is blocked or unavailable. Load preserved.',
 'cannon.britannia_mod.shot_failed':'Projectile could not be committed. Load preserved.',
 'cannon.britannia_mod.fired':'Cannon fired. Reload powder, cotton, then an iron cannonball.',
 'entity.britannia_mod.cannonball_projectile':'Iron Cannonball',
 'cannon.britannia_mod.menu_fire_hint':'Use flint and steel to fire.',
 'cannon.britannia_mod.stage_loaded':'Cannon loaded. Use flint and steel to fire.'}
def main():
 p=argparse.ArgumentParser();p.add_argument('--check',action='store_true');a=p.parse_args();path=ROOT/'src/main/resources/assets/britannia_mod/lang/en_us.json';text=path.read_text();data=json.loads(text)
 if a.check:
  assert all(data.get(k)==v for k,v in VALUES.items());print('C05 translations: 7 checked');return
 for k,v in VALUES.items():
  if k in data:
   text,n=re.subn(re.escape(json.dumps(k))+r'\s*:\s*"(?:[^"\\]|\\.)*"',lambda _:json.dumps(k)+': '+json.dumps(v),text);assert n==1
  else:
   pos=text.rfind('}');text=text[:pos].rstrip()+',\n  '+json.dumps(k)+': '+json.dumps(v)+'\n}\n'
  data[k]=v
 json.loads(text);path.write_text(text);print('C05 translations: 7 prepared')
if __name__=='__main__':main()
