#version 150
uniform sampler2D Sampler0;
uniform vec3 Clock;
uniform float Opacity;
in vec3 worldRay;
out vec4 fragColor;

// Packed adjacent Z slices of the same periodic noise used by the lunar sky
float field(vec3 p) {
    vec3 i=floor(p),f=fract(p);
    f=f*f*(3.-2.*f);
    vec2 v=textureLod(Sampler0,(i.xy+vec2(37.,17.)*i.z+f.xy+.5)/256.,0.).rg;
    return mix(v.x,v.y,f.z);
}
// 沿方位采样，整束光从同一条下缘向上散开，天顶淡出以免光丝汇聚成涡心
vec3 aurora(vec3 r,float t) {
    vec2 az=r.xz*inversesqrt(max(.08,dot(r.xz,r.xz)));
    float sheet=dot(az,vec2(.6,-.8));
    float bend=field(vec3(az*3.4,.048*t));
    float pleat=field(vec3(az*10.5,.083*t+18.));
    float thread=field(vec3(az*48.,.11*t));
    float width=length(fwidth(az));
    thread=mix(thread,.5,smoothstep(.008,.029,width));

    float base=.37+.17*sheet+.27*(bend-.5)+.064*(pleat-.5);
    float lift=r.y-base;
    float aa=min(.045,fwidth(lift));
    float crest=smoothstep(-.015-aa,.01+aa,lift)*(1.-smoothstep(.004,.067+aa,lift));
    float height=.12+.11*pleat+.09*thread;
    float veil=smoothstep(-.028-aa,.028+aa,lift)*(1.-smoothstep(.01,height,lift));
    float back=lift-.12-.12*(1.-bend)+.085*(pleat-.5);
    float echo=smoothstep(-.036,.016,back)*(1.-smoothstep(.01,.17,back));
    float halo=1.-smoothstep(.0,.14,abs(lift));
    vec3 hue=mix(vec3(.09,.77,.55),vec3(.48,.19,.76),smoothstep(.01,.2,lift));
    vec3 light=vec3(.27,.98,.69)*(.36*crest+.09*halo);
    light+=hue*veil*(.19+.65*thread)+vec3(.22,.38,.88)*echo*(.1+.35*pleat);
    float gaps=smoothstep(.23,.62,abs(sheet)+.39*(bend-.5));
    return light*gaps*(1.-smoothstep(.79,.94,r.y));
}

// 暖灰色高空积尘与近处冷灰碎云逆向流动，两层各自沿风向拉长
vec4 fallout(vec3 r,float t,float day) {
    vec2 p=r.xz/(.62+.7*max(0.,r.y));
    vec2 warp=vec2(field(vec3(p*2.5+vec2(.038*t,0.),.032*t)),
                   field(vec3(p*4.3+vec2(0.,.047*t),13.-.021*t)))-.5;
    vec2 high=(p+.21*warp)*vec2(2.6,6.8);
    float ash=.68*field(vec3(high+vec2(.057*t,-.011*t),.016*t))
             +.32*field(vec3(high*2.4+vec2(.14*t,.01*t),.04*t));
    vec2 crosswind=mat2(.8,.6,-.6,.8)*(p-.13*warp.yx);
    vec2 low=crosswind*vec2(4.,11.)-vec2(.165*t,.034*t);
    float scud=.61*field(vec3(low,7.+.057*t))
              +.27*field(vec3(low*2.05+warp,.029*t))
              +.12*field(vec3(low*3.6-warp,.114*t));

    float shadow=smoothstep(.31,.79,ash);
    float cover=smoothstep(.37,.72,scud+.085*(ash-.5));
    vec3 dust=mix(vec3(.63,.50,.36),vec3(.22,.215,.26),shadow);
    vec3 dusk=mix(vec3(.12,.135,.215),vec3(.041,.047,.089),shadow);
    vec3 sky=mix(dusk,dust,day);
    vec3 torn=mix(vec3(.043,.06,.095),vec3(.23,.255,.29),day)*(1.36-.74*scud);
    sky=mix(sky,torn,.84*cover);
    vec3 curtain=aurora(r,t);
    sky+=curtain*(1.-.38*shadow)*(1.-.83*cover)*(.94-.5*day);
    vec3 haze=mix(vec3(.14,.095,.11),vec3(.58,.39,.255),day);
    sky=mix(haze,sky,smoothstep(-.055,.24,r.y));
    return vec4(sky,.84+.08*shadow+.065*cover);
}

void main() {
    vec3 ray=normalize(worldRay);
    vec4 pixel=fallout(ray,Clock.x,smoothstep(-.23,.29,cos(Clock.y)));
    fragColor=vec4(pixel.rgb,pixel.a*Opacity*smoothstep(-.15,.01,ray.y));
}
