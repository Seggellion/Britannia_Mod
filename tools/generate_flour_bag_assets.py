"""Export original editable sack sources, native item meshes and identical cached world shapes.

Canonical inputs: content/flour-bags/{geometry,palette}.json. No reference image processing.
Uses the project's existing deterministic Pillow/vanilla JSON baking-asset workflow.
"""
from pathlib import Path
import base64, hashlib, json, random, uuid
from PIL import Image, ImageDraw

ROOT=Path(__file__).resolve().parents[1]
SOURCE=ROOT/'content/flour-bags'
ASSETS=ROOT/'src/main/resources/assets/britannia_mod'
GEOMETRY=json.loads((SOURCE/'geometry.json').read_text(encoding='utf-8'))
PALETTE=json.loads((SOURCE/'palette.json').read_text(encoding='utf-8'))
UV={'cloth':[0,0,8,8],'flour':[8,0,16,8],'fold':[0,8,8,16],'lining':[8,8,16,16]}
FACES=['north','south','east','west','up','down']
DISPLAY={
    'gui':{'rotation':[25,225,0],'translation':[0,-1.8,0],'scale':[.39,.39,.39]},
    'ground':{'rotation':[0,0,0],'translation':[0,2,0],'scale':[.35,.35,.35]},
    'fixed':{'rotation':[0,0,0],'translation':[0,0,0],'scale':[1,1,1]},
    'head':{'rotation':[0,0,0],'translation':[0,13,0],'scale':[.55,.55,.55]},
    'firstperson_righthand':{'rotation':[0,-90,25],'translation':[0,1.5,0],'scale':[.45,.45,.45]},
    'firstperson_lefthand':{'rotation':[0,90,-25],'translation':[0,1.5,0],'scale':[.45,.45,.45]},
    'thirdperson_righthand':{'rotation':[65,0,0],'translation':[0,2,0],'scale':[.38,.38,.38]},
    'thirdperson_lefthand':{'rotation':[65,0,0],'translation':[0,2,0],'scale':[.38,.38,.38]}}
def write(path,data):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(data,indent=2)+'\n',encoding='utf-8')
def texture():
    rng=random.Random(19020); image=Image.new('RGB',(64,64)); draw=ImageDraw.Draw(image)
    for kind,(ox,oy) in {'cloth':(0,0),'flour':(32,0),'fold':(0,32),'lining':(32,32)}.items():
        colors=PALETTE[kind]
        for y in range(32):
            for x in range(32):
                n=rng.randrange(len(colors))
                if kind!='flour':
                    n=1+(x%4==0 and y%3==0)+(y%7==0 and x%5<2)
                    if (x*3+y)%29==0:n=0
                draw.point((x+ox,y+oy),fill=colors[min(n,len(colors)-1)])
        if kind in ('cloth','fold'):
            for start,span in [(4,13),(15,9),(25,16)]:
                points=[(ox+start+(y//4)%2,oy+y) for y in range(5,5+span)]
                draw.line(points,fill=colors[0],width=1)
                draw.line([(x+1,y) for x,y in points],fill=colors[-1],width=1)
    (SOURCE/'textures').mkdir(exist_ok=True)
    image.save(SOURCE/'textures/flour_bag.png')
    target=ASSETS/'textures/item/baking/flour_bag.png'; target.parent.mkdir(parents=True,exist_ok=True); image.save(target)
    return target.read_bytes()
def boxes(portions):
    if not portions:return GEOMETRY['closed']
    top=GEOMETRY['flour']['minimum_top']+(GEOMETRY['flour']['box'][4]-GEOMETRY['flour']['minimum_top'])*portions/20
    flour=list(GEOMETRY['flour']['box']); flour[4]=round(top,4)
    return GEOMETRY['opened']+[['paid_flour_surface',flour,'flour']]
def model(elements):
    return {'ambientocclusion':False,'textures':{'bag':'britannia_mod:item/baking/flour_bag','particle':'britannia_mod:item/baking/flour_bag'},'display':DISPLAY,
            'elements':surface_mesh(elements,elements is GEOMETRY['closed'])}
def subtract(rect, cut):
    x0,y0,x1,y1=rect; a,b,c,d=cut
    a,b,c,d=max(x0,a),max(y0,b),min(x1,c),min(y1,d)
    if a>=c or b>=d:return [rect]
    return [r for r in [(x0,y0,a,y1),(c,y0,x1,y1),(a,y0,c,b),(a,d,c,y1)] if r[2]>r[0] and r[3]>r[1]]
def surface_mesh(elements,closed=False):
    """Export only the exterior of the authored union, without coincident cloth quads.

    Single-face rectangular elements retain true depth through the surrounding closed mesh.
    Later authored folds own coincident outward surfaces; collision uses the original solids.
    """
    result=[]
    for index,(name,box,kind) in enumerate(elements):
        for face in FACES:
            axis={'west':0,'east':0,'down':1,'up':1,'north':2,'south':2}[face]
            positive=face in ('east','up','south'); plane=box[axis+3 if positive else axis]
            other=[v for v in range(3) if v!=axis]
            rectangles=[(box[other[0]],box[other[1]],box[other[0]+3],box[other[1]+3])]
            for j,(_,neighbor,_) in enumerate(elements):
                if j==index:continue
                # Material outside the face hides it. Equal outward planes use the later fold.
                outer=neighbor[axis]<plane+1e-7 and neighbor[axis+3]>plane+1e-7 if positive else neighbor[axis]<plane-1e-7 and neighbor[axis+3]>plane-1e-7
                coincident=j>index and abs(neighbor[axis+3 if positive else axis]-plane)<1e-7
                if outer or coincident:
                    cut=(neighbor[other[0]],neighbor[other[1]],neighbor[other[0]+3],neighbor[other[1]+3])
                    rectangles=[part for rect in rectangles for part in subtract(rect,cut)]
            for n,(a,b,c,d) in enumerate(rectangles):
                lo=[0,0,0];hi=[0,0,0];lo[axis]=hi[axis]=plane
                lo[other[0]],lo[other[1]],hi[other[0]],hi[other[1]]=a,b,c,d
                # Each material is an 8x8 UV quadrant. Map the full authored face proportionally.
                u,v,_,_=UV[kind]
                x0,y0,x1,y1=box[other[0]],box[other[1]],box[other[0]+3],box[other[1]+3]
                uv=[u+8*(a-x0)/(x1-x0),v+8*(b-y0)/(y1-y0),u+8*(c-x0)/(x1-x0),v+8*(d-y0)/(y1-y0)]
                # Closed cloth keeps a consistent texel density on the shallow sides and broad top.
                if closed:uv=[u+(a-x0)/4,v+(b-y0)/4,u+(c-x0)/4,v+(d-y0)/4]
                result.append({'name':f'{name}_{face}_{n}','from':lo,'to':hi,'faces':{face:{'uv':uv,'texture':'#bag'}}})
    return result
def source_model(name,elements,png):
    parts=[]
    for part in surface_mesh(elements,elements is GEOMETRY['closed']):
        label=part['name'];b=part['from']+part['to']
        parts.append({'name':label,'uuid':str(uuid.uuid5(uuid.NAMESPACE_URL,'britannia/flour/'+name+'/'+label)),
            'type':'cube','from':b[:3],'to':b[3:],'origin':[8,8,8],'box_uv':False,
            'faces':{face:{'uv':[v*4 for v in data['uv']],'texture':0} for face,data in part['faces'].items()}})
    return {'meta':{'format_version':'4.10','model_format':'java_block','box_uv':False},'name':name,
            'resolution':{'width':64,'height':64},'elements':parts,'outliner':[p['uuid'] for p in parts],
            'textures':[{'name':'flour_bag.png','id':'0','uuid':str(uuid.uuid5(uuid.NAMESPACE_URL,'britannia/flour/cloth')),
                         'path':'textures/flour_bag.png','width':64,'height':64,'source':'data:image/png;base64,'+base64.b64encode(png).decode()}],
            'display':DISPLAY}
def generate():
    png=texture()
    for portions in range(21):
        name='closed' if not portions else 'opened_'+str(portions)
        write(ASSETS/f'models/item/flour_bag/{name}.json',model(boxes(portions)))
    for state,count in [('closed',0),('opened',20)]:write(SOURCE/f'flour_bag_{state}.bbmodel',source_model('flour_bag_'+state,boxes(count),png))
    for item in ['flour','oat_flour','rye_flour','barley_flour','corn_flour','britannia_wheat_flour']:
        write(ASSETS/f'models/item/{item}.json',{'parent':'britannia_mod:item/flour_bag/closed','overrides':[
            {'predicate':{'britannia_mod:flour_open':1,'britannia_mod:flour_portions':n},'model':f'britannia_mod:item/flour_bag/opened_{n}'} for n in range(1,21)]})
    java='''package com.seggellion.britannia_mod.baking;

import com.seggellion.britannia_mod.appliance.ApplianceCorrectedGeometry;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.*;
import net.minecraft.world.item.ItemStack;
import java.util.List;

/** Generated from content/flour-bags/geometry.json; same boxes as the actual native models. */
public final class FlourBagGeometry {
    public static final double CLOSED_HEIGHT=1.0/3.0;
    private static final VoxelShape[][] SHAPES=new VoxelShape[21][4];
    private static final VoxelShape[][] CLOSED_STACKS=new VoxelShape[3][4];
    static {
'''
    for n in range(21):
        coordinates=','.join('new double[]{'+','.join(str(v) for v in b)+'}' for _,b,_ in boxes(n))
        java+=f'        build({n},new double[][]{{{coordinates}}});\n'
    java+='''    }
    private static void build(int index,double[][] boxes){
        for(var facing:new Direction[]{Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST}){
            VoxelShape shape=Shapes.empty();
            for(var b:boxes)shape=Shapes.or(shape,Shapes.create(ApplianceCorrectedGeometry.rotate(
                    Block.box(b[0],b[1],b[2],b[3],b[4],b[5]).bounds(),facing)));
            SHAPES[index][facing.get2DDataValue()]=shape.optimize();
            if(index==0){
                var stack=Shapes.empty();
                for(int n=0;n<3;n++){
                    stack=Shapes.or(stack,shape.move(0,n*CLOSED_HEIGHT,0));
                    CLOSED_STACKS[n][facing.get2DDataValue()]=stack.optimize();
                }
            }
        }
    }
    public static VoxelShape shape(BakingState state,Direction facing){
        int index=state!=null && state.opened()?state.portions():0;
        return SHAPES[index][facing.get2DDataValue()];
    }
    public static VoxelShape stackShape(List<ItemStack> bags,Direction facing){
        if(bags.size()>1)return CLOSED_STACKS[Math.min(3,bags.size())-1][facing.get2DDataValue()];
        return shape(bags.isEmpty()?null:BakingState.read(bags.getFirst()).orElse(null),facing);
    }
    private FlourBagGeometry(){}
}
'''
    target=ROOT/'src/main/java/com/seggellion/britannia_mod/baking/FlourBagGeometry.java';target.write_text(java,encoding='utf-8')
    paths=[SOURCE/'geometry.json',SOURCE/'palette.json',SOURCE/'textures/flour_bag.png',SOURCE/'flour_bag_closed.bbmodel',SOURCE/'flour_bag_opened.bbmodel',target]
    paths+=list((ASSETS/'models/item/flour_bag').glob('*.json'))
    write(SOURCE/'exports.json',{'generator':'tools/generate_flour_bag_assets.py','original_reference_pixels_used':False,
        'closed_true_height':16/3,'closed_bags_per_block':3,'closed_base_and_stack_surface':[1,4,15,12],'opened_bag_support':False,
        'hash_policy':'PNG exact bytes; text UTF-8 with LF newlines',
        'files':{p.relative_to(ROOT).as_posix():hashlib.sha256(p.read_bytes() if p.suffix=='.png' else p.read_text(encoding='utf-8').replace('\r\n','\n').encode()).hexdigest() for p in paths}})
    print('Exported closed sack, 20 hollow open/fill models, six item forms, portable Blockbench sources and identical cached collision geometry.')
if __name__=='__main__':generate()
