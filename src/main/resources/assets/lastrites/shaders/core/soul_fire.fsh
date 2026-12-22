#version 150
in vec2 uv;
flat in int motif;
flat in int palette;
flat in float age;
flat in float opacity;
out vec4 fragColor;

const float PI = 3.14159265;
const float TAU = 6.28318531;
vec3 shadow, fire, light;

void pigments() {
    if (palette == 0) { // vermilion
        shadow=vec3(.43,.005,.052); fire=vec3(1.,.17,.015); light=vec3(1.,.76,.21);
    } else if (palette == 1) { // gold leaf
        shadow=vec3(.64,.19,.014); fire=vec3(1.,.63,.055); light=vec3(1.,.96,.59);
    } else if (palette == 2) { // jade
        shadow=vec3(.021,.115,.24); fire=vec3(.01,.85,.67); light=vec3(.53,1.,.91);
    } else if (palette == 3) { // ghost flame
        shadow=vec3(.09,.05,.45); fire=vec3(.13,.54,1.); light=vec3(.49,.97,1.);
    } else {
        shadow=vec3(.105,.001,.21); fire=vec3(.58,.13,1.); light=vec3(.39,1.,.92);
    }
}

float hash(vec2 p) {
    vec3 h = fract(p.xyx * vec3(.1031,.1030,.0973));
    h += dot(h,h.yzx+33.33);
    return fract((h.x+h.y)*h.z);
}

float noise(vec2 p) {
    vec2 i=floor(p), f=fract(p);
    f=f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1.,0.)),f.x),
               mix(hash(i+vec2(0.,1.)),hash(i+1.),f.x),f.y);
}

float billow(vec2 p) {
    return noise(p)*.56 + noise(p*2.03+5.3)*.27 + noise(p*4.12+17.1)*.12 + noise(p*8.27)*.05;
}

float sat(float x) { return clamp(x,0.,1.); }
float line(float d,float radius,float aa) { return 1.-smoothstep(radius,radius+aa,abs(d)); }
vec3 heat(float t) {
    vec3 base=mix(shadow,fire,smoothstep(.04,.48,t));
    return mix(mix(base,light,smoothstep(.46,.8,t)),vec3(1.,.995,.93),smoothstep(.8,1.,t));
}

// UV follows the curved mesh. Noise flows back from the advancing tip, then eats through the wake.
vec4 slash(vec2 p) {
    float x=p.x, y=p.y;
    float taper=pow(max(.00001,sin(PI*x)),.63);
    float flow=x*12.+age*8.;
    vec2 wind=vec2(flow+y*2.7, y*3.8-age*4.);
    float eddy=billow(wind);
    float grain=billow(wind*vec2(2.65,1.5)+vec2(eddy*3.,age*3.));
    float hot=palette==0 ? 1. : .62;
    float d=y + .045*(eddy-.5)+.012*sin(flow*3.);
    float r=abs(d)/(taper+.02);
    float crest=hot*(.135+max(0.,grain-.31)*1.17 + .14*(eddy-.5));
    float width=mix(.077+.09*grain,crest,smoothstep(-.06,.06,d));
    float tear=smoothstep(.35,1.,age);
    float shape=width*(.93+eddy*.57)-r-tear*(.95-grain)*.59;
    float edge=1.-smoothstep(.0,.035,abs(shape));
    float body=smoothstep(-.015,.025,shape);
    float thread=line(r-.114-.034*eddy,.005,.01) + line(r-.19-.033*grain,.002,.007);
    float white=1.-smoothstep(.012,.046+.018*grain,r);
    float inner=exp(-12.*r)*.89;
    float halo=exp(-4.8*r)*.8;
    float ink=body*(.14+.52*grain)+inner+thread*.49+white+edge*.18;
    vec3 rgb=heat(ink);
    float alpha=sat(halo+body*.86+inner+thread*.57+edge*.32);
    return vec4(rgb,alpha*smoothstep(0.,.14,taper)*line(y, .84, .16));
}

// Eight trigrams, a toothed outer scale and two interlocking squares.
vec4 wheel(vec2 p) {
    float r=length(p), a=atan(p.y,p.x)+PI;
    float aa=clamp(fwidth(r),.001,.014);
    float sector=mod(a+PI/8.,PI/4.)-PI/8.;
    vec2 local=r*vec2(cos(sector),sin(sector));
    float rim=line(r-.92,.005,aa)+line(r-.894,.002,aa)+line(r-.61,.006,aa);
    rim+=line(local.x-.548,.004,aa)+line(local.x-.513,.002,aa);
    float tick=abs(fract(a*96./TAU)-.5);
    rim+=line(tick,.055,.06)*line(r-.863,.009+.012*step(.95,cos(a*32.-PI/3.)),aa);
    float band=floor((local.x-.659)/.059);
    float bars=line(mod(local.x-.659,.059)-.0295,.013,aa)*line(local.y,.133,aa);
    int n=int(mod(floor(a*4./PI+.5),8.));
    int trigram=int[8](7,6,5,4,0,1,2,3)[n];
    bool split=(trigram & (1 << int(clamp(band,0.,2.))))==0;
    if (band<0. || band>2. || (split && abs(local.y)<.021)) bars=0.;
    float diamond=abs(r-.759)+abs(.29-abs(local.y));
    float studs=line(diamond-.051,.008,aa)+line(diamond,.016,aa);
    float shard=line(abs(r-.92)+1.65*abs(local.y),.069,aa);
    float glow=.44*exp(-32.*abs(r-.92))+.32*exp(-25.*abs(r-.61));
    float lines=sat(rim+bars+studs+shard);
    float glint=pow(.5+.5*cos(4.*a-13.*age),8.);
    return vec4(heat(.21+.41*lines+.43*glint+shard),sat(lines*.98+glow));
}

vec4 flare(vec2 p) {
    float r=length(p);
    float halo=.84*exp(-4.6*r);
    float spike=exp(-abs(p.y)*63.)*pow(sat(1.-abs(p.x)),2.);
    float star=exp(-abs(p.x)*62.)*pow(sat(1.-abs(p.y)),3.);
    float rays=(spike+.58*star)*1.6;
    return vec4(heat(halo+rays+.21),sat(halo+rays)*line(r,.84,.16));
}

vec4 coin(vec2 p) {
    float r=length(p), h=max(abs(p.x),abs(p.y));
    float aa=clamp(fwidth(r),.002,.04);
    float a=atan(p.y,p.x);
    float emboss=line(r-.8,.055,aa)+line(h-.325,.031,aa);
    float glint=pow(.5+.5*sin(a*2.+age*16.),3.);
    vec2 f=abs(p);
    vec2 q=vec2(min(f.x,f.y),max(f.x,f.y)-.555);
    float stamp=line(q.x,.026,aa)*line(q.y,.129,aa)
        +line(abs(q.y)-.076,.019,aa)*line(q.x,.13,aa)
        +line(q.x-.101,.019,aa)*line(q.y,.067,aa);
    float foil=.34+.26*glint+.12*sin(12.*r+age*9.)+.36*emboss+.2*stamp;
    return vec4(heat(foil),line(r,.889,aa)*smoothstep(.237,.237+aa,h));
}

vec4 plume(vec2 p) {
    float y=p.y*.5+.5, x=p.x;
    vec2 v=vec2(x*3.,y*3.-age*4.);
    float n=billow(v);
    x+=(n-.5)*(.2+.8*y);
    float f=billow(vec2(x*6.,y*4.-age*6.)+n*1.7);
    float height=1.-y-abs(x)*1.43 + (f-.52)*.95;
    float fringe=smoothstep(-.08,.12,height);
    float t=height+.25*n;
    return vec4(heat(t),fringe*smoothstep(0.,.13,y)*line(p.y,.72,.28)*line(p.x,.68,.32));
}

void main() {
    pigments();
    vec4 color;
    if (motif==0) color=slash(uv);
    else if (motif==1) color=wheel(uv);
    else if (motif==2) color=flare(uv);
    else if (motif==3) color=coin(uv);
    else color=plume(uv);
    color.a*=opacity;
    if (color.a < .005) discard;
    fragColor=color;
}
