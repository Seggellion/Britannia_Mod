"""Deterministic four-state pile models from the accepted original C02 cannonball mesh/iron atlas."""
from pathlib import Path
import argparse, copy, hashlib, json, math
import numpy as np
from prepare_c01_fixture import ROOT

MESSAGES={
 'block.britannia_mod.cannonball_pile':'Cannonball Pile',
 'cannon.britannia_mod.pile_controls':'Hold an iron cannonball to add one. Shift-use with both hands empty to collect the pile; use an axe for removal.',
 'cannon.britannia_mod.pile_invalid':'This pile or cannonball needs inspection. Its saved contents are preserved.',
 'cannon.britannia_mod.pile_full':'This pile already holds four cannonballs. No ball was consumed.',
 'cannon.britannia_mod.pile_support':'Place cannonballs on the top of a solid supporting block.',
 'cannon.britannia_mod.pile_protected':'You cannot change this pile or place one here.',
 'cannon.britannia_mod.pile_space':'There is no clear, loaded space for this cannonball pile.',
 'cannon.britannia_mod.pile_refused':'Placement was refused. Your cannonball is preserved.',
 'cannon.britannia_mod.pile_room':'Make room for every individual cannonball before collecting this pile.',
 'cannon.britannia_mod.pile_placed':'Cannonball added to pile.',
 'cannon.britannia_mod.pile_picked_up':'Stored cannonballs collected.'}

def centers(n):
 r=1.6;s=2*r
 if n==1:return [[8,r,8]]
 if n==2:return [[8-r,r,8],[8+r,r,8]]
 result=[[8-r,r,8+s/math.sqrt(12)],[8+r,r,8+s/math.sqrt(12)],[8,r,8-s/math.sqrt(3)]]
 if n==4:result.append([8,r+s*math.sqrt(2/3),8])
 return result

def union_mesh(boxes):
 # Boolean union of the accepted voxel solids, then greedy external-face meshing.
 # Touching balls share no duplicate/internal coplanar faces, including the elevated sphere.
 coords=[sorted({round(e[k][axis],6) for e in boxes for k in ['from','to']}) for axis in range(3)]
 indices=[{v:i for i,v in enumerate(axis)} for axis in coords]
 occupied=np.zeros(tuple(len(c)-1 for c in coords),dtype=bool)
 for e in boxes:
  spans=[slice(indices[a][round(e['from'][a],6)],indices[a][round(e['to'][a],6)]) for a in range(3)]
  occupied[tuple(spans)]=True
 result=[]
 sides=[('west','east'),('down','up'),('north','south')]
 for axis in range(3):
  remaining=[a for a in range(3) if a!=axis]
  for plane in range(len(coords[axis])):
   shape=tuple(occupied.shape[a] for a in remaining)
   left=np.take(occupied,plane-1,axis=axis) if plane>0 else np.zeros(shape,dtype=bool)
   right=np.take(occupied,plane,axis=axis) if plane<occupied.shape[axis] else np.zeros(shape,dtype=bool)
   for positive,mask in [(False,right & ~left),(True,left & ~right)]:
    mask=mask.copy()
    for u in range(shape[0]):
     for v in range(shape[1]):
      if not mask[u,v]:continue
      end=v+1
      while end<shape[1] and mask[u,end]:end+=1
      top=u+1
      while top<shape[0] and mask[top:top+1,v:end].all():top+=1
      mask[u:top,v:end]=False
      lo=[0.,0.,0.];hi=[0.,0.,0.];lo[axis]=hi[axis]=coords[axis][plane]
      lo[remaining[0]]=coords[remaining[0]][u];hi[remaining[0]]=coords[remaining[0]][top]
      lo[remaining[1]]=coords[remaining[1]][v];hi[remaining[1]]=coords[remaining[1]][end]
      result.append({'name':f'iron_surface_{len(result)}','from':lo,'to':hi,'faces':{sides[axis][int(positive)]:{'uv':[0,4,4,8],'texture':'#metal'}}})
 return result

def main():
 parser=argparse.ArgumentParser();parser.add_argument('--check',action='store_true');args=parser.parse_args()
 source=ROOT/'src/main/resources/assets/britannia_mod/models/item/cannon_ball.json';ball=json.loads(source.read_text(encoding='utf-8'))
 outputs={};manifest={'source':source.relative_to(ROOT).as_posix(),'source_sha256':hashlib.sha256(source.read_bytes()).hexdigest(),'radius_model_units':1.6,'states':{}}
 for n in range(1,5):
  elements=[]
  for index,c in enumerate(centers(n)):
   for original in ball['elements']:
    e=copy.deepcopy(original);e['name']=f'ball_{index}_'+e.get('name','iron')
    for side in ['from','to']:e[side]=[round(v+c[j]-8,6) for j,v in enumerate(e[side])]
    elements.append(e)
  elements=union_mesh(elements)
  model={'credit':'Original UltimaCraft C07 pile; derived from accepted C02 cannonball and C01 iron atlas','textures':ball['textures'],'elements':elements}
  outputs[f'src/main/resources/assets/britannia_mod/models/block/cannonball_pile_{n}.json']=model
  manifest['states'][str(n)]={'centers':centers(n),'elements':len(elements)}
 outputs['src/main/resources/assets/britannia_mod/blockstates/cannonball_pile.json']={'variants':{f'count={n},facing={f}':{'model':f'britannia_mod:block/cannonball_pile_{n}','y':yaw} for n in range(1,5) for f,yaw in [('north',0),('east',90),('south',180),('west',270)]}}
 for name,data in outputs.items():
  target=ROOT/name;encoded=json.dumps(data,indent=2)+'\n'
  if args.check:assert json.loads(target.read_text(encoding='utf-8'))==data,name
  else:target.parent.mkdir(parents=True,exist_ok=True);target.write_text(encoded,encoding='utf-8',newline='\n')
 manifest['outputs']={name:hashlib.sha256((ROOT/name).read_bytes()).hexdigest() for name in outputs}
 path=ROOT/'content/cannon/piles/manifest.json'
 if args.check:assert json.loads(path.read_text(encoding='utf-8'))==manifest
 else:path.parent.mkdir(parents=True,exist_ok=True);path.write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8',newline='\n')
 lang=ROOT/'src/main/resources/assets/britannia_mod/lang/en_us.json';data=json.loads(lang.read_text(encoding='utf-8'))
 if args.check:assert all(data.get(k)==v for k,v in MESSAGES.items())
 else:
  if all(data.get(k)==v for k,v in MESSAGES.items()):print('C07 messages already current');return
  text=lang.read_text(encoding='utf-8');assert not any(k in data for k in MESSAGES)
  pos=text.rfind('}');text=text[:pos].rstrip()+',\n'+',\n'.join('  '+json.dumps(k)+': '+json.dumps(v) for k,v in MESSAGES.items())+'\n}\n';json.loads(text);lang.write_text(text,encoding='utf-8',newline='\n')
 print('C07 resources:',len(outputs),'models/blockstates;',len(MESSAGES),'messages;',sum(len(centers(n)) for n in range(1,5)),'authored ball instances')

if __name__=='__main__':main()
