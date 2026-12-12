"""Generate the mature Queen Sago stipe and retained leaf bases."""
from argparse import ArgumentParser
from dataclasses import dataclass
from math import cos, pi, sin
from pathlib import Path
from random import Random

from PIL import Image

from generate_palm_tier1_b1_assets import ASSETS, FACING, PREFIX, color, emit, foliage_model, write_mesh
from generate_palm_tier1_b4_assets import trunk_ring
from generate_palm_tier1_b6_assets import SAGO
from generate_palm_tier1_habit_assets import CrownMesh

SHAFT_RADIUS = .175
COLLAR_RADIUS = .235
COLLAR_FLARE_START = .55
# Section name, complete stipe height in blocks, and section's course above the soil.
SECTIONS = (
    ("short_base", 2, 0),
    ("tall_base", 3, 0),
    ("middle", 3, 1),
    ("short_collar", 2, 1),
    ("tall_collar", 3, 2),
)


@dataclass(frozen=True)
class Scar:
    azimuth: float
    height: float
    width: float
    length: float
    tilt: float
    wear: float
    tone: int
    chip: float


def stem_scars(height):
    """Put scar centers on irregular ascending tracks around the same continuous stem."""
    rng = Random(70531)
    for track in range(13):
        u = (track + rng.uniform(-.34,.34))/13
        y = rng.uniform(-.15,.03)
        while y < height+.14:
            length = rng.uniform(.064,.151)
            wear = rng.uniform(.24,1)
            yield Scar(u+rng.uniform(-.030,.030),y,rng.uniform(.024,.071),length,
                       rng.uniform(-.022,.022),wear,rng.randrange(-18,21),rng.uniform(-.30,.30))
            y += rng.uniform(.079,.185)


def worn_bark(height):
    image = Image.new("RGB",(64,height*64))
    marks = list(stem_scars(height))
    rng = Random(95431)
    for py in range(image.height):
        y = height*(1-py/(image.height-1))
        nearby = [scar for scar in marks if abs(y-scar.height) <= .60*scar.length]
        junction = max(0,y-height+.67)/.67
        for px in range(63):
            u = px/63
            grain = rng.randint(-6,6)
            field = 5*cos(2*pi*(3*u+.56*sin(y*3.4))) + 4*sin(2*pi*(9*u-.63*y))
            fibers = 4*sin(2*pi*(16*u+.24*sin(3*y))) * cos(12*y+.6*sin(6*pi*u))
            shade = field+grain+fibers
            selected = None
            for scar in nearby:
                v = (y-scar.height)/scar.length
                w = (u-scar.azimuth-v*scar.tilt+.5)%1-.5
                side = w/scar.width
                outline = 1-.48*abs(v-.03)+.15*sin(16*v+scar.tone)
                top = .48+.10*sin(5*side+scar.chip)
                bottom = -.41+.14*abs(side+scar.chip)+.06*sin(9*side+scar.tone)
                if bottom < v < top and abs(side)<outline and (
                        selected is None or scar.height>selected[0].height):
                    selected = (scar,v,side,bottom,top)
            if selected is not None:
                scar,v,side,bottom,top = selected
                visibility = scar.wear*(.75+.25*min(1,y/.46))
                # The undercut follows only part of the chipped margin.
                shadow = -23 if v-bottom<.13 and abs(side-scar.chip)<.66 else 0
                pale = 15 if top-v<.115 and abs(side+scar.chip)<.58 else 0
                grain_face = 4*sin(13*side+8*v+scar.tone)
                shade += visibility*(scar.tone+5+shadow+pale+grain_face)
            base = (107+8*junction,88+3*junction,67-3*junction)
            image.putpixel((px,py),color(tuple(round(n) for n in base),round(shade)))
        image.putpixel((63,py),image.getpixel((0,py)))
    return image


def plate_material():
    image = Image.new("RGB",(64,64))
    rng = Random(70296)
    swatches = ((139,104,71),(127,94,60),(117,91,68),(112,92,72))
    for y in range(64):
        for x in range(64):
            local = (x%16)/15
            if y<53:
                along = y/52
                # Narrow longitudinal fibers carry across the sloping face of each base.
                grain = 7*sin(local*23+along*.9)+5*sin(local*48-along*1.3)
                crease = -11*abs(local-.55)+6*(1-along)
                shade = grain+crease+rng.randint(-6,6)
            else:
                shade = -45+rng.randint(-4,5)
            image.putpixel((x,y),color(swatches[x//16],round(shade)))
    return image


def collar_plates(mesh):
    """Sweep overlapping, individually anchored petiole remnants around the collar."""
    rng = Random(442)

    def surface(u,y,projection):
        flare = max(0, (y-COLLAR_FLARE_START)/(1-COLLAR_FLARE_START))
        ring = trunk_ring(SHAFT_RADIUS + (COLLAR_RADIUS-SHAFT_RADIUS)*flare,0)
        at = (u%1)*8
        index = int(at)
        frac = at-index
        a,b = ring[index],ring[(index+1)%8]
        angle = 2*pi*u
        return (a[0]+frac*(b[0]-a[0])+cos(angle)*projection,y,
                a[2]+frac*(b[2]-a[2])+sin(angle)*projection)

    # Ends descend from the crown and lap over the next attachment. The lowest
    # remnants are short and irregular, so the silhouette fades into the scars.
    rows = (
        (5,.49,.128,.024,.061),
        (8,.74,.254,.049,.066),
        (9,.977,.285,.064,.059),
    )
    lateral = (-1,-.37,.26,1)
    for rank,(count,attachment,length,projection,width) in enumerate(rows):
        for i in range(count):
            phase = (i+(rank%2)*.53)/count + rng.uniform(-.020,.020)
            height = attachment+rng.uniform(-.042,.035)
            if rank==2:
                height = min(.989,height)
            reach = length*rng.uniform(.81,1.19)
            depth = projection*rng.uniform(.80,1.14)
            half_width = width*rng.uniform(.76,1.22)
            skew = rng.uniform(-.039,.037)
            cut = rng.uniform(-.27,.22)
            swatch = rng.choice((2,3,3) if rank==0 else (0,1,1,2))
            # Vary the edge height across the plate, including chips at some corners.
            edge = tuple(rng.uniform(-.027,.025) - (.027 if j==1 else 0) for j in range(4))
            vertices = []
            uv = []
            for k,(distance,spread,raise_amount) in enumerate(((0,.62,-.034),(.32,.85,.29),(.69,1,.63),(1,.88,1))):
                row = []
                texels = []
                for j,side in enumerate(lateral):
                    angle = phase + half_width*side*spread + distance*skew
                    y = height-reach*distance + edge[j]*distance**2 + cut*side*reach*distance
                    arch = raise_amount*(.53+.47*(1-abs(side)))
                    row.append(surface(angle,y,depth*arch))
                    texels.append(((swatch*16+1.5+13*(side+1)/2)/64, .91-distance*.70))
                vertices.append(row)
                uv.append(texels)
            mesh.lines.append("usemtl plates")
            for k in range(3):
                for j in range(3):
                    mesh.face((vertices[k][j],vertices[k][j+1],vertices[k+1][j+1],vertices[k+1][j]),
                              "stalk",coordinates=(uv[k][j],uv[k][j+1],uv[k+1][j+1],uv[k+1][j]))
            mesh.lines.append("usemtl underside")
            for j in range(3):
                return_edge = []
                for index in (j,j+1):
                    side = lateral[index]
                    y = vertices[-1][index][1]
                    u = phase + half_width*side*.88 + skew
                    return_edge.append(surface(u,y+.023,-.004))
                u0,u1 = uv[-1][j][0],uv[-1][j+1][0]
                mesh.face((vertices[-1][j],vertices[-1][j+1],return_edge[1],return_edge[0]),
                          "stalk",coordinates=((u0,.10),(u1,.10),(u1,.045),(u0,.045)))
            for j in (0,3):
                back = []
                for k,(distance,spread) in enumerate(((0,.62),(.32,.85),(.69,1),(1,.88))):
                    u = phase+half_width*lateral[j]*spread+distance*skew
                    back.append(surface(u,vertices[k][j][1]+(.023 if k==3 else 0),-.004))
                for k in (1,2):
                    side = (vertices[k][j],vertices[k+1][j],back[k+1],back[k])
                    coords = ((uv[k][j][0],.12),(uv[k+1][j][0],.12),(uv[k+1][j][0],.048),(uv[k][j][0],.048))
                    mesh.face(side if j==0 else side[::-1],"stalk",coordinates=coords if j==0 else coords[::-1])


def stem_mesh(name,height,course):
    mesh = CrownMesh(name)
    mesh.lines[1] = "mtllib mature_stipe.mtl"
    mesh.lines.append("usemtl stem")
    if course == 0:
        rings = ((SHAFT_RADIUS*1.15,0),(SHAFT_RADIUS*1.066,.32),(SHAFT_RADIUS,1))
    elif course == height-1:
        rings = ((SHAFT_RADIUS,0),(SHAFT_RADIUS,COLLAR_FLARE_START),(COLLAR_RADIUS,1))
    else:
        rings = ((SHAFT_RADIUS,0),(SHAFT_RADIUS,1))
    for (lower,y0),(upper,y1) in zip(rings,rings[1:]):
        low,high = trunk_ring(lower,y0),trunk_ring(upper,y1)
        v0,v1 = (course+y0)/height,(course+y1)/height
        for i in range(8):
            j = (i+1)%8
            u0,u1 = i/8,(i+1)/8
            mesh.face((low[j],low[i],high[i],high[j]),"stalk",coordinates=((u1,v0),(u0,v0),(u0,v1),(u1,v1)))
    cap = trunk_ring(rings[-1][0],1)
    v_top = (course+1)/height
    for i in range(8):
        mesh.face((cap[i],cap[(i+1)%8],(.5,1,.5)),
                  "stalk",coordinates=((i/8,v_top),((i+1)/8,v_top),((i+.5)/8,v_top-.016)))
    if course==height-1:
        collar_plates(mesh)
    return mesh


def generate(assets):
    models = assets/"models/block/palms/tier1"/SAGO
    sprites = assets/"textures/block/palms/tier1"/SAGO
    for output in (models,sprites):
        output.mkdir(parents=True,exist_ok=True)
    (models/"mature_stipe.mtl").write_text("\n".join(
        f"newmtl {name}\nKd 1 1 1\nd 1\nmap_Kd #{name}" for name in ("stem","plates","underside")
    )+"\n",encoding="ascii")
    for height in (2,3):
        worn_bark(height).save(sprites/f"mature_stipe_{height}.png")
    plate_material().save(sprites/"retained_petioles.png")
    prefix = f"{PREFIX}/{SAGO}"
    for section,height,course in SECTIONS:
        name = "mature_"+section
        write_mesh(models,name,stem_mesh(name,height,course))
        textures = {"stem":f"{prefix}/mature_stipe_{height}","upper":f"{prefix}/mature_stipe_{height}",
                    "plates":f"{prefix}/retained_petioles","underside":f"{prefix}/retained_petioles"}
        for facing,angle in FACING.items():
            model = foliage_model(SAGO,name,textures)
            if angle:
                model["transform"] = {"origin":"corner","rotation":{"y":-angle}}
            emit(models/f"{name}_{facing}.json",model)


if __name__ == "__main__":
    parser=ArgumentParser(description=__doc__)
    parser.add_argument("--output",type=Path,default=ASSETS)
    generate(parser.parse_args().output)
