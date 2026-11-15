"""Translated C04 controls in the existing language file; no replacement art or UI textures."""
import argparse,json
from pathlib import Path
from build_cannon_art import ROOT
TEXT={
 'cannon.britannia_mod.menu_title':'Cannon - Load and Aim',
 'cannon.britannia_mod.left':'Left 1 deg', 'cannon.britannia_mod.right':'Right 1 deg',
 'cannon.britannia_mod.up':'Raise 1 deg', 'cannon.britannia_mod.down':'Lower 1 deg',
 'cannon.britannia_mod.aim_value':'Traverse: %s  Elevation: %s',
 'cannon.britannia_mod.status_value':'Load: %s','cannon.britannia_mod.charges_value':'Reserved keg: %s charge(s)',
 'cannon.britannia_mod.stage_name_0':'Empty','cannon.britannia_mod.stage_name_1':'Powder reserved',
 'cannon.britannia_mod.stage_name_2':'Cotton reserved','cannon.britannia_mod.stage_name_3':'Loaded',
 'cannon.britannia_mod.menu_hint':'Load: powder, cotton, iron ball.',
 'cannon.britannia_mod.menu_unload_hint':'Shift-use empty hands: unload.',
 'cannon.britannia_mod.menu_limits':'Traverse +/-8; elevation 0..30.',
 'cannon.britannia_mod.need_empty':'Load a powder keg with a valid charge first.',
 'cannon.britannia_mod.need_powder':'Powder is reserved. Load one cotton next.',
 'cannon.britannia_mod.need_wadded':'Cotton is reserved. Load one iron cannonball next.',
 'cannon.britannia_mod.need_loaded':'The cannon is already loaded. Unload before adding more.',
 'cannon.britannia_mod.stage_powder':'Powder keg reserved. Load one cotton next.',
 'cannon.britannia_mod.stage_wadded':'Cotton reserved. Load one iron cannonball next.',
 'cannon.britannia_mod.stage_loaded':'Cannon loaded. Ammunition remains safely reserved.',
 'cannon.britannia_mod.shot_pending':'Cannon loaded. Firing is not available.',
 'cannon.britannia_mod.incomplete':'The cannon needs powder, cotton and an iron cannonball.',
 'cannon.britannia_mod.unload_first':'Unload the cannon before dismantling it.',
 'cannon.britannia_mod.unload_gesture':'Use empty hands and shift-right-click a loaded cannon to unload it.',
 'cannon.britannia_mod.unload_room':'Make room for all paid inputs. The cannon remains loaded.',
 'cannon.britannia_mod.unloaded':'Cannon unloaded. Paid inputs returned; free Creative inputs cleared.',
 'cannon.britannia_mod.aim_limit':'Aim limit reached: traverse +/-8, elevation 0..30.',
 'cannon.britannia_mod.aim_blocked':'The barrel cannot move through an obstruction. Move clear first.',
 'screen.britannia_mod.grabby.cannon_unload.title':'Unload Cannon',
 'screen.britannia_mod.grabby.cannon_unload.body':'Unload this cannon? Paid inputs return only if they all fit in your inventory. Free Creative inputs are cleared.',
 'screen.britannia_mod.grabby.cannon_unload.yes':'Unload',
 'screen.britannia_mod.grabby.cannon_unload.no':'Keep loaded',
}
UPDATES={
 'screen.britannia_mod.grabby.cannon.body':'Remove this cannon and return any paid deed and reserved inputs? Only its remaining members are removed; unrelated replacement blocks are preserved.',
 'screen.britannia_mod.grabby.cannon.body_infinite':'Remove this cannon? No paid items are held for return. Unrelated replacement blocks are preserved.'}
def main():
    p=argparse.ArgumentParser();p.add_argument('--check',action='store_true');args=p.parse_args()
    path=ROOT/'src/main/resources/assets/britannia_mod/lang/en_us.json';raw=path.read_text(encoding='utf-8-sig');data=json.loads(raw)
    if args.check:assert all(data.get(k)==v for k,v in (TEXT|UPDATES).items())
    else:
        for k,v in UPDATES.items():
            old=data[k];needle=json.dumps(k)+': '+json.dumps(old,ensure_ascii=False);assert raw.count(needle)==1;raw=raw.replace(needle,json.dumps(k)+': '+json.dumps(v))
        new={k:v for k,v in TEXT.items() if k not in data};assert all(data[k]==v for k,v in TEXT.items() if k in data)
        if new:
            end=raw.rfind('}');raw=raw[:end].rstrip()+',\n'+',\n'.join('  '+json.dumps(k)+': '+json.dumps(v) for k,v in new.items())+'\n'+raw[end:]
        path.write_text(raw,encoding='utf-8')
    print('C04 translations:',len(TEXT),'new,',len(UPDATES),'shared confirmation updates')
if __name__=='__main__':main()
