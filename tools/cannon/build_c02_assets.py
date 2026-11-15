"""C02 original editable item geometry and resources; preserves all C01 assets."""
from pathlib import Path
import argparse,base64,hashlib,json,math,random,uuid
from PIL import Image,ImageDraw
ROOT=Path(__file__).resolve().parents[2]
ASSETS=ROOT/'src/main/resources/assets/britannia_mod'
OUT=ROOT/'content/cannon/ammunition'
FACES=('north','east','south','west','up','down')
def encoded(value):return (json.dumps(value,indent=2,allow_nan=False)+'\n').encode()
def uid(name):return str(uuid.uuid5(uuid.NAMESPACE_URL,'britannia_mod:cannon/c02/'+name))

def ball():
    elements=[];n=12;step=3.2/n
    for x in range(n):
        for z in range(n):
            ys=[y for y in range(n) if sum((k+.5-n/2)**2 for k in (x,y,z))<=(n/2)**2]
            if not ys:continue
            lo=[round(6.4+x*step,6),round(6.4+min(ys)*step,6),round(6.4+z*step,6)]
            hi=[round(6.4+(x+1)*step,6),round(6.4+(max(ys)+1)*step,6),round(6.4+(z+1)*step,6)]
            elements.append({'name':f'iron_{x}_{z}','from':lo,'to':hi,
                             'faces':{f:{'uv':[0,4,4,8],'texture':'#metal'} for f in FACES}})
    return {'credit':'Original UltimaCraft C02 geometry; existing original C01 iron atlas',
            'textures':{'metal':'britannia_mod:block/cannon','particle':'britannia_mod:block/cannon'},
            'gui_light':'front','elements':elements,
            'display':{'gui':{'rotation':[25,225,0],'translation':[0,0,0],'scale':[3.5,3.5,3.5]},
                       'ground':{'translation':[0,0,0],'scale':[1,1,1]},
                       'fixed':{'scale':[3,3,3]},
                       'head':{'scale':[2,2,2]},
                       'firstperson_righthand':{'translation':[0,0,0],'scale':[2,2,2]},
                       'firstperson_lefthand':{'translation':[0,0,0],'scale':[2,2,2]},
                       'thirdperson_righthand':{'translation':[0,2,0],'scale':[1.5,1.5,1.5]},
                       'thirdperson_lefthand':{'translation':[0,2,0],'scale':[1.5,1.5,1.5]}}}

def source(model,name):
    elements=[]
    for i,c in enumerate(model['elements']):
        elements.append({'name':c.get('name',f'{name}_{i}'),'uuid':uid(name+str(i)),'type':'cube',
                         'from':c['from'],'to':c['to'],'origin':[8,8,8],'rotation':[0,0,0],
                         'box_uv':False,'export':True,'visibility':True,
                         'faces':{f:{'uv':[v*16 for v in data['uv']],'texture':0} for f,data in c['faces'].items()}})
    return {'meta':{'format_version':'4.10','model_format':'java_block','box_uv':False},'name':name,
            'resolution':{'width':256,'height':256},'elements':elements,
            'outliner':[{'name':name,'uuid':uid(name),'origin':[8,8,8],'children':[e['uuid'] for e in elements]}],
            'textures':[{'name':'cannon.png','id':'0','uuid':uid('iron_atlas'),'namespace':'britannia_mod',
                         'folder':'block','source':'data:image/png;base64,'+base64.b64encode((ASSETS/'textures/block/cannon.png').read_bytes()).decode()}],
            'display':model['display']}

def main():
    parser=argparse.ArgumentParser();parser.add_argument('--check',action='store_true');args=parser.parse_args()
    OUT.mkdir(parents=True,exist_ok=True);outputs={}
    model=ball();r=max(math.sqrt(sum((v-8)**2 for v in p)) for c in model['elements'] for p in
        [[x,y,z] for x in [c['from'][0],c['to'][0]] for y in [c['from'][1],c['to'][1]] for z in [c['from'][2],c['to'][2]]])
    assert r<1.8 and len(model['elements'])<128
    outputs[ASSETS/'models/item/cannon_ball.json']=encoded(model)
    outputs[OUT/'cannon_ball.bbmodel']=encoded(source(model,'cannon_ball'))
    outputs[OUT/'cannon_ball.model.json']=encoded(model)
    # The established metal-keg ID gets a dark iron vessel, using the original atlas.
    keg={'textures':{'metal':'britannia_mod:block/cannon','particle':'britannia_mod:block/cannon'},
         'elements':[],'display':{'gui':{'rotation':[30,225,0],'scale':[.85,.85,.85]},
                                'ground':{'translation':[0,2,0],'scale':[.5,.5,.5]},
                                'fixed':{'scale':[.7,.7,.7]},'head':{'scale':[.7,.7,.7]},
                                'firstperson_righthand':{'scale':[.6,.6,.6]},'firstperson_lefthand':{'scale':[.6,.6,.6]},
                                'thirdperson_righthand':{'scale':[.5,.5,.5]},'thirdperson_lefthand':{'scale':[.5,.5,.5]}}}
    for label,radius,low,high,uv in [('base',5.2,2.5,3,[0,4,4,8]),('lower_band',5.8,3,4,[4,4,8,8]),
                                  ('body',5.2,4,12,[0,4,4,8]),('upper_band',5.8,12,13,[4,4,8,8]),('top',5.2,13,13.5,[0,4,4,8])]:
        for i in range(12):
            x0=-radius+i*radius/6;x1=-radius+(i+1)*radius/6
            depth=math.sqrt(max(0,radius**2-((x0+x1)/2)**2))
            keg['elements'].append({'name':f'{label}_{i}','from':[round(8+x0,6),low,round(8-depth,6)],
                                   'to':[round(8+x1,6),high,round(8+depth,6)],
                                   'faces':{f:{'uv':uv,'texture':'#metal'} for f in FACES}})
    outputs[ASSETS/'models/item/metal_keg.json']=encoded(keg)
    outputs[ASSETS/'models/item/powder_keg.json']=encoded({'parent':'britannia_mod:item/metal_keg'})
    outputs[OUT/'metal_keg.bbmodel']=encoded(source(keg,'metal_keg'))
    outputs[ASSETS/'models/item/cannon_deed.json']=encoded({'parent':'minecraft:item/generated','textures':{'layer0':'minecraft:item/paper'}})
    outputs[ASSETS/'models/item/saltpeter.json']=encoded({'parent':'minecraft:item/generated','textures':{'layer0':'britannia_mod:item/saltpeter'}})
    # A new procedural crystal icon, not an edit of an existing bitmap.
    image=Image.new('RGBA',(32,32));draw=ImageDraw.Draw(image);rng=random.Random(1902)
    for cx,cy,size in [(9,21,6),(17,17,9),(23,23,6),(10,13,5)]:
        draw.polygon([(cx-size,cy),(cx-2,cy-size),(cx+size,cy-2),(cx+size-1,cy+4),(cx-2,cy+6)],fill=(163,164,145,255))
        draw.polygon([(cx-size+1,cy),(cx-2,cy-size+1),(cx,cy+2)],fill=(232,229,201,255))
        draw.line([(cx-2,cy-size+1),(cx,cy+2),(cx+size-2,cy-2)],fill=(255,249,221,255),width=1)
    import io
    data=io.BytesIO();image.save(data,format='PNG');outputs[ASSETS/'textures/item/saltpeter.png']=data.getvalue()
    wall={'render_type':'minecraft:cutout','textures':{'salt':'britannia_mod:item/saltpeter','particle':'britannia_mod:item/saltpeter'},
          'elements':[{'from':[2,2,15],'to':[14,13,16],
                       'faces':{f:{'uv':[0,0,16,16],'texture':'#salt'} for f in FACES}}]}
    outputs[ASSETS/'models/block/saltpeter_patch.json']=encoded(wall)
    outputs[ASSETS/'blockstates/saltpeter_patch.json']=encoded({'variants':{f'facing={name}':{'model':'britannia_mod:block/saltpeter_patch','y':y}
        for name,y in [('north',0),('east',90),('south',180),('west',270)]}})
    outputs[ROOT/'src/main/resources/data/britannia_mod/loot_table/blocks/saltpeter_patch.json']=encoded({
        'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':'britannia_mod:saltpeter'}],
                                        'conditions':[{'condition':'minecraft:survives_explosion'}]}]})
    manifest={'units_per_block':16,'ball_diameter_units':3.2,'maximum_ball_corner_radius_units':r,'cubes':len(model['elements']),
              'max_quads':len(model['elements'])*6,'texture':'Unmodified C01 iron tile; 256x256 atlas',
              'c01_texture_sha256':hashlib.sha256((ASSETS/'textures/block/cannon.png').read_bytes()).hexdigest(),
              'outputs':{str(p.relative_to(ROOT)).replace('\\','/'):hashlib.sha256(b).hexdigest() for p,b in outputs.items()}}
    outputs[OUT/'manifest.json']=encoded(manifest)
    for p,b in outputs.items():
        if args.check:assert p.read_bytes()==b,str(p)
        else:p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(b)
    print(json.dumps({'check':args.check,'files':len(outputs),'ball_cubes':len(model['elements']),'corner_radius':r}))
if __name__=='__main__':main()
