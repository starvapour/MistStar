#version 150

in vec2 uv;
flat in float ticks;
flat in float nearLayer;
out vec4 fragColor;

const vec3 ice = vec3(.40,.92,1.);
const vec3 lilac = vec3(.54,.29,1.);
const vec3 gold = vec3(1.,.72,.36);

vec3 hash(vec2 p) {
    vec3 h = fract(vec3(p.xyx)*vec3(.1031,.1030,.0973));
    h += dot(h,h.yzx+33.33);
    return fract((h.xxy+h.yzz)*h.zyx);
}

float noise(vec2 p) {
    vec2 i=floor(p), f=fract(p);
    f=f*f*(3.-2.*f);
    return mix(mix(hash(i).x,hash(i+vec2(1,0)).x,f.x),
               mix(hash(i+vec2(0,1)).x,hash(i+vec2(1,1)).x,f.x),f.y);
}

float glow(float d,float width) {
    return exp2(-abs(d)/width);
}

float glint(vec2 p) {
    vec3 seed=hash(floor(p));
    vec2 d=fract(p)-.5-.8*(seed.xy-.5);
    float size=.010+.036*pow(seed.z,9.);
    float variance=size*size+.17*dot(fwidth(p),fwidth(p));
    float core=exp(-dot(d,d)/variance)*size*size/variance;
    float rays=glow(d.x,.008)*glow(d.y,.089)+glow(d.y,.007)*glow(d.x,.067);
    return core*(.7+.3*sin(91.*seed.y+.14*ticks))+rays*smoothstep(.94,1.,seed.z);
}

// 由星茧天穹边界的浪脊、长光柱和短波纹叠出流动帷幕
vec3 tide(float x,float y,float t,float offset) {
    float a=x*4.+offset;
    float fold=noise(vec2(a*1.9-t,.34*t));
    float rib=noise(vec2(a*7.+fold-t*1.8,t*.37));
    float silk=noise(vec2(a*55.+rib-2.*t,t));
    float wave=.10+.19*abs(x)+.089*sin(1.6*a+1.3*t)+.10*fold+.018*rib;
    float d=y-wave;
    float edge=glow(d,.004)+.48*glow(d-.020*rib,.002);
    float beams=glow(d,.115+.10*fold)*(.3+.6*rib+.4*silk)*smoothstep(-.04,.066,d);
    vec3 tint=mix(vec3(.05,.58,1.),lilac,.45+.45*sin(1.9*a+t+3.*y));
    return ice*edge + tint*(beams+.43*glow(d,.035)) + ice*(.30*glow(d,.023)*silk);
}

void main() {
    float t=ticks*.051;
    float y=uv.y, u=uv.x;
    float envelope=smoothstep(15.,29.,ticks)*(1.-smoothstep(70.,87.,ticks));
    float mask=(1.-smoothstep(.68,1.,abs(u)))*(1.-smoothstep(.72,1.,y));
    mask*=smoothstep(0.,.045,y)*envelope;
    vec3 light;
    float shade=0.;
    if(nearLayer<.5) {
        vec2 p=vec2(uv.x*1.5,y);
        float cloud=noise(p*4.-vec2(.15*t,.3*t));
        float mist=noise(p*12.+cloud-t*.30);
        float dust=noise(p*41.+mist-vec2(.17,.33)*t);
        shade=.68*glow(y-.44,.44)+.26*cloud;
        light=vec3(.014,.025,.105)+mix(vec3(.05,.25,.77),lilac,cloud)
                *glow(y-.47-.18*u-.14*sin(u*5.+t),.065+.09*mist)*(.16+mist*dust);
        light+=ice*glint(p*37.+vec2(0,-.6*t)) + vec3(1.,.88,.72)*glint(p*12.+.15*t)*1.8;
        light+=tide(u+.035*sin(9.*y+t), y-.19, t*.55, 3.)*.7;
    } else {
        float x=u+.052*sin(6.*y-2.*t)+.022*sin(13.*y+2.*t);
        light=tide(x,y,t,0.);
        // 亮丝起于翻页处，在书页上方分为两翼
        float flow=noise(vec2(x*43.-3.*sin(y*4.-t),t-y*4.));
        float ray=abs(x)-(.09+.73*y+.07*sin(9.*y-3.*t));
        light+=mix(ice,lilac,flow)*glow(ray,.046+.14*y)*(.25+flow*flow)*glow(y,.28);
        light+=ice*glow(ray-.053*flow,.005)*glow(y,.32);
        light+=gold*glow(ray+.11*sin(8.*y+t),.0024)*glow(y,.38);
        vec2 d=vec2(u*(.74+y),y-.14);
        float pulse=.68+.32*sin(t*5.);
        light+=vec3(.36,.78,1.)*glow(length(d),.084)*1.65;
        light+=gold*(glow(d.x,.003)*glow(d.y,.28)+glow(d.y,.0028)*glow(d.x,.33))*pulse;
        light+=vec3(1.2,1.,.88)*glow(length(d),.025)*3.;
        light+=ice*glint(vec2(x*14.,y*9.-t*1.7))*1.9;
    }
    // 亮部保留蓝白过渡，暗部透明以便看清手中的书
    float power=max(max(light.r,light.g),light.b);
    float opacity=clamp(max(power,shade),0.,1.);
    fragColor=vec4((1.-exp(-light*1.46))/max(opacity,.001),opacity*mask);
}
