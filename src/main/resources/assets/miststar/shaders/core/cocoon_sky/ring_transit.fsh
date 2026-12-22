#version 150
uniform sampler2D Sampler0;
uniform vec4 Rift;
uniform float FadeStart;
uniform vec4 Area;
in vec2 local;
in vec2 screen;
out vec4 fragColor;

float hash(vec2 q) {
    vec3 v=fract(q.xyx*vec3(.1031,.1030,.0973));
    v+=dot(v,v.yzx+33.33);
    return fract((v.x+v.y)*v.z);
}
float ridge(float x,float seed) {
    float i=floor(x);
    return mix(hash(vec2(i,seed)),hash(vec2(i+1.,seed)),fract(x))-.5;
}
float dust(vec2 q) {
    vec2 cell=floor(q);
    vec2 pos=fract(q)-.12-.76*vec2(hash(cell),hash(cell+31.));
    return pow(hash(cell-5.),7.)*(1.-smoothstep(.0,.095,length(pos)));
}

// 对数半径上的恒速运动投影成向外加速的轨迹，角向分格保持首尾相接。
float trails(float angle,float depth,float count,float speed,float travel,float seed,float aa) {
    float lane=angle*count;
    float key=mod(floor(lane),count)+seed;
    float phase=depth-travel*(.65+.65*hash(vec2(key,17.)))+hash(vec2(key,5.));
    vec2 cell=vec2(key,floor(phase));
    float across=abs(fract(lane)-.18-.64*hash(cell));
    float width=.043+aa*count;
    float line=1.-smoothstep(0.,width,across);
    float head=fract(phase)-.69;
    float tail=mix(.022,.22+.36*hash(cell+13.),speed);
    float streak=smoothstep(-tail,0.,head)*(1.-smoothstep(0.,.021,head));
    return line*streak*pow(hash(cell+7.),3.)*.07/max(width,.07);
}

vec3 transit(vec2 p,float age,float seed,float px) {
    float speed=smoothstep(.31,.69,age);
    float r=length(p);
    float theta=atan(p.y,p.x+.00001);
    // 平滑径向压缩和非均匀光路偏折，不画曲速泡的边界。
    float u=log(.024+r)+speed*(.46*atan(1.7*r)+.048*sin(5.*r-9.*age));
    float v=(theta+.072*speed*sin(2.*theta+u*2.-age*5.)+.10*speed*atan(2.*r))/6.2831853;
    float travel=age*.34+13.*pow(max(0.,age-.28),2.);
    float aa=min(.001,px/(6.2831853*max(r,.15)));
    float stars=trails(v,u*1.37,173.,speed,travel,seed,aa)
               +.55*trails(v,u*2.4,319.,speed,travel*1.35,seed+97.,aa);
    float veil=.52+.21*sin(theta*17.+u*2.)+.16*sin(theta*41.-u*3.)+.1*cos(theta*7.+u*4.);
    vec3 tint=mix(vec3(.34,.84,1.),vec3(.17,.32,1.),smoothstep(.05,1.95,r));
    vec3 sky=vec3(.004,.009,.044)+tint*(.025+.38*exp(-r*2.)*(.55+veil));
    sky+=vec3(.54,.86,1.)*.65*exp(-r*17.);
    sky+=(tint*3.3+vec3(.42))*stars*smoothstep(.025,.21,r);
    return sky;
}

void main() {
    float age=Rift.x;
    vec2 scale=vec2(Rift.y,1.);
    vec2 p=local*scale;
    float r=length(p);
    float reach=mix(1.,length(scale),Rift.z);
    float px=max(.001,2./(Area.w*float(textureSize(Sampler0,0).y)));
    float burst=smoothstep(.105,.43,age);
    float pull=smoothstep(.37,.61,age);
    float fade=1.-smoothstep(FadeStart,1.,age);
    float seed=Rift.w;
    float radius=mix(.012,.18,burst)+pull*reach*1.04;
    float wave=reach*(.04+1.56*smoothstep(.0,.38,age));
    float impact=1.-smoothstep(wave*.65,wave+.06,r);
    if (impact<.001) discard;

    // 裂口完全吞没视野后跳过碎片搜索和场景纹理采样。
    if (age>=.61 && r<reach*.93) {
        float cover=mix(1.-smoothstep(.62,.98,r),1.,Rift.z);
        vec3 sky=transit(p,age,seed,px);
        fragColor=vec4(sky*(1.-smoothstep(FadeStart-.075,FadeStart+.015,age)),fade*cover*impact);
        return;
    }

    // 扭曲的相邻空间片在各自的交界处分开，远侧细裂纹稍晚才贯通
    vec2 q=p*vec2(1.85,2.23)+vec2(seed*.43,seed*.81);
    q.x+=.22*sin(q.y*1.83)+.064*ridge(q.y*4.,seed);
    q.y+=.18*sin(q.x*2.37)+.048*ridge(q.x*7.,seed+4.);
    vec2 cell=floor(q), f=fract(q);
    float best=10.,second=10.;
    vec2 shard=vec2(0.),origin=vec2(0.);
    for(int x=-1;x<=1;x++) for(int y=-1;y<=1;y++) {
        vec2 offset=vec2(x,y);
        vec2 key=cell+offset;
        vec2 v=offset+.09+.82*vec2(hash(key+3.4),hash(key+29.1))-f;
        float d=dot(v,v);
        if (d<best) {
            second=best;
            best=d;
            shard=key;
            origin=v;
        } else second=min(second,d);
    }
    float bias=hash(shard+8.);
    float ray=bias*9.;
    float opening=smoothstep(.085,.38,age-.085*bias);
    float gaps=(sqrt(second)-sqrt(best))*.21;
    float fracture=gaps-mix(.001,.031,opening)+.11*(1.-smoothstep(.04,.23,age));
    // 斜贯视野的主断层沿裂口露出深空，挤压出两条不等长的分支
    float off=p.x+p.y*.26;
    float delta=p.y-.32*p.x+.26*ridge(off*2.6,seed)+.052*ridge(off*15.,seed);
    float fissure=abs(delta)-(.003+burst*.122)*(.84+.28*sin(5.*off));
    float fork=max(abs(delta+.61*off+.15+.06*ridge(off*6.,seed+1.))-.047*burst,-off-.91);
    float gap=min(fracture,min(fissure,fork));
    float theta=atan(p.y,p.x);
    float hollow=r-radius*(1.+.064*sin(5.*theta+.9)+.035*sin(theta*13.-age*3.));
    gap=min(gap,hollow);
    float cut=1.-smoothstep(-px,px,gap);
    float glow=exp(-abs(gap)*35.);
    float edge=1.-smoothstep(px*.4,px*1.85+.002,abs(gap));
    float ripple=exp(-abs(r-wave*.76)*14.);
    vec2 n=p/max(r,.0001);
    vec2 shift=(opening*(origin*.14+vec2(bias-.5,hash(shard)-.5)*.26)
                +vec2(-.31,1.)*sign(delta)*(.015+.083*burst)
                +n*(.055*ripple+.15*pull+.02*burst))*impact;
    vec2 uv=screen+shift*.5*Area.zw/scale;
    vec2 split=n*(.001+.006*glow)*Area.zw/scale;
    vec3 scene=vec3(texture(Sampler0,clamp(uv+split,.001,.999)).r,
                    texture(Sampler0,clamp(uv,.001,.999)).g,
                    texture(Sampler0,clamp(uv-split,.001,.999)).b);
    vec3 rim=mix(vec3(.16,.57,1.),vec3(.73,.31,.99),.5+.5*sin(ray*7.+5.*r));
    vec2 abyss=p*(1.+.16*age)/(r+.24);
    float sparks=dust(abyss*43.+seed)+.48*dust(abyss*137.-seed);
    vec3 dark=vec3(.002,.003,.014)+rim*(.016+.13*glow)*burst+vec3(.72,.88,1.)*sparks;
    vec3 col=mix(scene*(1.-.45*burst),dark,cut);
    col+=rim*(glow*.37+ripple*.08)+vec3(.65,.91,1.)*edge*.70;
    col+=rim*.28*exp(-abs(hollow-.045)*68.)*burst;
    if (cut>.001 && age>.27) {
        float warp=smoothstep(.27,.55,age);
        col=mix(col,transit(p,age,seed,px),cut*warp);
    }
    col*=1.-smoothstep(FadeStart-.075,FadeStart+.015,age);
    float cover=mix(1.-smoothstep(.62,.98,r),1.,Rift.z);
    fragColor=vec4(col,fade*cover*impact*smoothstep(0.,.045,age));
}
