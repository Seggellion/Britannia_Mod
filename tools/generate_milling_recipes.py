"""The thirteen approved ten-item mill batches. Does not alter NPC manufacture or vanilla bread."""
from pathlib import Path
import json

ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'src/main/resources/data/britannia_mod/recipe/milling'
FLOURS={'barley':'barley_flour','oats':'oat_flour','rye':'rye_flour','corn':'corn_flour',
        'wheat':'flour','britannia_wheat':'britannia_wheat_flour'}

def write(name,grain,mode,item):
    OUT.mkdir(parents=True,exist_ok=True)
    data={'type':'britannia_mod:milling','input':grain,'mode':mode,'count':10,'duration':100,
          'result':{'id':'britannia_mod:'+item,'count':1}}
    (OUT/(name+'.json')).write_text(json.dumps(data,indent=2)+'\n',encoding='utf-8')

for grain,item in FLOURS.items():
    write('fine_'+grain,grain,'fine',item)
    write('cracked_'+grain,grain,'coarse','cracked_'+grain+'_bag')
write('grist','malted_barley','coarse','grist_bag')
