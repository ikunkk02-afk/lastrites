"""Generate Last Rites paper craft block models, Jiangshi outfits, drops and recipes."""
import json
from pathlib import Path
root=Path(__file__).resolve().parents[1]/'src/main/resources'
a=root/'assets/lastrites'
d=root/'data/lastrites'
def save(p,v):
    p.parent.mkdir(parents=True,exist_ok=True)
    p.write_text(json.dumps(v,ensure_ascii=False,separators=(',',':'))+'\n',encoding='utf8')
def read(p):
    return json.loads(p.read_text(encoding='utf8'))
names={}
def label(key,zh,en): names[key]=(zh,en)

gold=(74,3)
black=(49,2)
red=(110,2)
white=(116,46)
jade=(2,46)
for i,(kind,zh,en,cloth) in enumerate([
    ('white','白僵','White Jiangshi',white),('black','黑僵','Black Jiangshi',black),
    ('leaper','跳僵','Leaping Jiangshi',jade),('king','尸王','Jiangshi King',red)]):
    key=kind+'_jiangshi'
    label('entity.lastrites.'+key,zh,en)
    label('item.lastrites.'+key+'_spawn_egg',zh+'刷怪蛋',en+' Spawn Egg')
    save(a/f'models/item/{key}_spawn_egg.json',{'parent':'minecraft:item/template_spawn_egg'})
    drops=read(d/'loot_table/entities/jiangshi.json')
    drops['pools'][0]['rolls']=[1,2,3,6][i]
    save(d/f'loot_table/entities/{key}.json',drops)
    if i<3:
        spawn=read(d/'neoforge/biome_modifier/jiangshi_spawns.json')
        spawn['spawners'].update(type='lastrites:'+key,weight=[6,4,2][i],maxCount=1)
        save(d/f'neoforge/biome_modifier/{key}_spawns.json',spawn)
    g=read(a/'geo/entity/jiangshi.geo.json')
    geo=g['minecraft:geometry'][0]
    geo['description']['identifier']='geometry.lastrites.'+key
    bones={b['name']:b for b in geo['bones']}
    def uv(col):
        return {f:{'uv':col,'uv_size':[6,6]} for f in ('north','south','east','west','up','down')}
    def part(b,x,y,z,w,h,l,c):
        bones[b]['cubes'].append(dict(origin=[x,y,z],size=[w,h,l],uv=uv(c)))
    for b in ['body','armRight','armLeft','legRight','legLeft']:
        bones[b]['cubes'][0]['uv']=uv(cloth)
    for c in bones['court_hat']['cubes'][2:7]: c['uv']=uv(cloth if i!=3 else black)
    if i==0:
        for x in (-5,4):
            part('head',x,23,-2,1,8,2,white)
            part('head',x,24,-2.1,1,.6,2.2,red)
        part('court_hat',-1,34,-1,2,4,2,white)
    if i==1:
        for y in (16,19,22):
            part('body',-4.7,y,-2.8,9.4,1.6,5.6,black)
            for x in (-4,3.5): part('body',x,y+.4,-3,.5,.5,.3,gold)
    if i==2:
        for x in (-5,4):
            part('head',x,30,-1,1,6,1,jade)
            part('head',x,36,-1,1,1,1,gold)
        for b in ('legLeft','legRight'):
            for y in (4,6,8): part(b,-4.15 if b=='legLeft' else -.15,y,-2.3,4.3,.55,4.6,red)
    if i==3:
        bones['court_hat']['cubes']=bones['court_hat']['cubes'][:3]
        part('court_hat',-6,32,-5,12,1,10,gold)
        part('court_hat',-5,33,-4,10,2,8,black)
        part('court_hat',-7,35,-6,14,.6,12,gold)
        for x in range(-6,7,2):
            part('court_hat',x,32,-5.95,.35,3,.35,red)
            part('court_hat',x-.1,31.6,-6,.55,.55,.55,gold)
        for x in (-9,4):
            part('body',x,23,-3,5,1.6,6,gold)
            part('body',x,24.6,-2.5,5,.65,5,black)
    save(a/f'geo/entity/{key}.geo.json',g)

textures={'w':'white_wool','k':'black_concrete','g':'yellow_terracotta','y':'yellow_concrete',
          'r':'red_concrete','p':'pink_wool','b':'stripped_dark_oak_log','t':'cyan_terracotta',
          'l':'lime_terracotta','o':'orange_concrete','a':'light_blue_concrete','c':'birch_planks'}
def box(color,x,y,z,X,Y,Z):
    pieces.append(dict(**{'from':[x,y,z],'to':[X,Y,Z]},faces={f:{'texture':'#'+color} for f in ('north','south','east','west','up','down')}))
def craft(key,zh,en,ingredient):
    key='paper_'+key
    label('block.lastrites.'+key,zh,en)
    states=read(a/'blockstates/paper_house.json')
    for s in states['variants'].values(): s['model']='lastrites:block/'+key
    save(a/f'blockstates/{key}.json',states)
    save(a/f'models/block/{key}.json',model())
    save(a/f'models/item/{key}.json',{'parent':'lastrites:block/'+key})
    loot=read(d/'loot_table/blocks/paper_house.json')
    loot['pools'][0]['entries'][0]['name']='lastrites:'+key
    save(d/f'loot_table/blocks/{key}.json',loot)
    save(d/f'recipe/{key}.json',dict(type='minecraft:crafting_shaped',pattern=[' P ','PXP','S S'],
        key={k:dict(item='minecraft:'+v) for k,v in [('P','paper'),('S','stick'),('X',ingredient)]},
        result=dict(id='lastrites:'+key)))
    pieces.clear()
def model():
    return dict(parent='minecraft:block/block',ambientocclusion=False,
        textures={**{k:'minecraft:block/'+v for k,v in textures.items()},'particle':'#w'},elements=pieces)
pieces=[]
box('t',2,0,4,14,2,12)
box('r',1,2,3,15,3,13)
for x in (0,13):box('g',x,3,3,x+3,5,13)
box('b',7,3,7,8,15,8)
for i in range(3):
    box('w',3+i,5+i*3,7,13-i,8+i*3,7.6)
    box('r',3+i,5+i*3,6.8,13-i,5.5+i*3,7.8)
box('y',8,14,7,12,16,7.6)
craft('boat','纸扎帆船','Paper Sailboat','oak_boat')
for z in (3,11): box('b',0,1,z,16,2,z+1)
box('g',3,0,2,13,3,14)
box('r',4,3,3,12,11,13)
for x in (3,11): box('y',x,3,2,x+2,11,3)
box('k',5,4,2.8,11,10,3)
for x in (5,10):box('r',x,4,2.5,x+1,10,3)
box('g',2,11,1,14,12,15)
box('r',3,12,2,13,13,14)
box('r',5,13,4,11,14,12)
box('y',7,14,7,9,16,9)
craft('sedan','纸扎花轿','Paper Sedan Chair','red_wool')
for i in range(3):
    y=i*4
    box('w',4+i,y,4+i,12-i,y+3,12-i)
    box('r',6+i*.5,y,3.9+i,10-i*.5,y+2,4+i)
    box('t',1+i,y+3,1+i,15-i,y+4,15-i)
    for x in (1+i,14-i):
        for z in (1+i,14-i):box('y',x,y+4,z,x+1,y+5,z+1)
box('g',7,12,7,9,16,9)
craft('pagoda','纸扎镇煞塔','Paper Ward Pagoda','amethyst_shard')
box('l',1,0,1,15,1,15)
for i in (1,11):
    box('p',i,1,5,i+4,5,11)
    box('p',5,1,i,11,5,i+4)
for x in (3,10):
    for z in (3,10):box('w',x,1,z,x+3,6,z+3)
box('y',6,1,6,10,7,10)
box('o',7,7,7,9,9,9)
craft('lotus','纸扎莲花灯','Paper Lotus Lamp','torch')
box('r',1,0,3,15,7,13)
box('b',1,7,3,15,8,13)
box('r',2,8,4,14,10,12)
for x in (2,12): box('g',x,0,2.8,x+2,10.2,13.2)
box('y',7,5,2.4,9,9,3)
craft('treasury','纸扎财箱','Paper Treasure Chest','gold_ingot')
for x in (2,12):
    box('k',x-1,0,5,x+3,3,11)
    box('r',x,3,6,x+2,14,10)
    box('w',x+.5,5,5.9,x+1.5,10,6)
box('b',1,10,5,15,13,11)
box('t',0,13,4,16,14,12)
box('k',2,14,5,14,15,11)
for x in (0,14):box('y',x,14,4,x+2,16,12)
box('g',6,10,4.9,10,13,5)
craft('gate','纸扎鬼门关','Paper Spirit Gate','soul_sand')
box('w',6,6,1,10,10,15)
box('w',5.5,5.8,8,10.5,10.2,12)
for z in (3,8,12):box('b',5.4,5.7,z,10.6,10.3,z+.5)
box('r',7,10.25,8.8,9,10.5,11)
m=model()
m['display']={'gui':{'rotation':[32,48,0],'scale':[1.05]*3}}
save(a/'models/item/remains.json',m)
label('item.lastrites.remains','裹尸布包','Shrouded Remains')
for i,lang in enumerate(('zh_cn','en_us')):
    path=a/f'lang/{lang}.json'
    data=read(path)
    data.update({k:v[i] for k,v in names.items()})
    path.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
