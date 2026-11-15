"""Apply the user-authorized C02 deed choice without reformatting the catalogue."""
from pathlib import Path
import json
ROOT=Path(__file__).resolve().parents[2]
p=ROOT/'src/main/resources/data/britannia_mod/blacksmithing/craftables.json'
raw=p.read_bytes();text=raw.decode('utf-8-sig');data=json.loads(text)
recipe={'id':'cannon_deed','category':'Cannons','display_name':'Cannon Deed',
        'output':'britannia_mod:cannon_deed','output_count':1,
        'ingredients':[{'key':'ingot','count':64},{'key':'board','count':32}],
        'skills':[{'key':'blacksmithy','minimum':65},{'key':'carpentry','minimum':65}],
        'retains_color':False,'makers_mark':False,'learned_recipe':None,
        'race':None,'gender':None,'batch':False,'recyclable':False}
existing=[r for r in data['recipes'] if r['id']=='cannon_deed']
if existing:assert existing==[recipe]
else:
    decoder=json.JSONDecoder();start=text.index('[',text.index('"recipes"'))+1
    while text[start].isspace():start+=1
    first,end=decoder.raw_decode(text,start)
    assert first['id']!='cannon_deed'
    insert=json.dumps(recipe,indent=4,ensure_ascii=False).replace('\n','\n                    ')
    text=text[:end]+',\n                    '+insert+text[end:]
    encoded=text.encode('utf-8')
    if raw.startswith(b'\xef\xbb\xbf'):encoded=b'\xef\xbb\xbf'+encoded
    p.write_bytes(encoded)
check=json.loads(p.read_bytes().decode('utf-8-sig'));assert len(check['recipes'])==205
print('C02 deed catalogue: 205 entries; existing recipes retained')
