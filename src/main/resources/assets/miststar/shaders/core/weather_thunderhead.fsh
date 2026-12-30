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
mat2 spin(float a) {
    float c=cos(a),s=sin(a);
    return mat2(c,s,-s,c);
}
float billow(vec3 p,float t) {
    float n=field(p);
    p=p.zxy*2.06+vec3(t,0.,0.);
    n+=.48*field(p);
    p=p.zxy*2.19-vec3(.0,t,.0);
    return n+.24*field(p)+.12*field(p*2.15);
}

float thunderTwig(float u,float v,float signY,vec2 seed) {
    float branch=signY*u*(.41+.58*field(vec3(seed,1.)));
    branch+=smoothstep(.0,.052,u)*(.065*(field(vec3(seed,u*39.))-.5)+.023*(field(vec3(seed,u*137.))-.5));
    float d=abs(v-branch);
    float barb=abs(v-branch+signY*.96*(u-.104));
    if (u>.104 && u<.188) d=min(d,barb*1.7);
    return (1.-smoothstep(.10,.26,u))*(1.22*exp(-550.*d)+.19*exp(-74.*d));
}

// Black hanging mammatus, sheet lightning and three expanding night thunder rings
vec4 thunderHead(vec3 ray,float t,float day) {
    vec2 bearing=ray.xz/max(.08,length(ray.xz));
    vec3 p=vec3(ray.xz*4.3,ray.y*2.8);
    p.xy=spin(.067*t+.9*ray.y)*p.xy;
    p.z+=.12*t;
    float lobes=abs(2.*field(p)-1.);
    float curls=billow(p*2.35,.14*t);
    float rim=smoothstep(.58,1.27,.78*lobes+.61*curls);
    vec3 clouds=mix(vec3(.012,.017,.038),vec3(.11,.135,.235),rim*rim);
    clouds+=vec3(.075,.036,.14)*pow(max(0.,curls-.52),2.);
    clouds*=.62+.38*day;
    if (Clock.z>=0.) {
        float beat=t*.39;
        float seed=floor(beat), age=fract(beat);
        float pulse=exp(-6.*age)+.63*exp(-51.*abs(age-.143));
        float angle=seed*2.39996;
        float sweep=.5+.5*dot(bearing,vec2(cos(angle+age*5.),sin(angle+age*5.)));
        float power=pulse*(.16+.84*sweep)+.19*Clock.z;
        vec3 k=vec3(bearing,seed);
        float y=ray.y-.41-.26*(field(k*4.)-.5)-.107*(field(k*17.)-.5)
                      -.049*(field(k*62.)-.5)-.018*(field(k*234.)-.5);
        float stroke=0.;
        if (abs(y)<.34 && power>.009) {
            float cell=atan(bearing.x,bearing.y)*1.909859+seed*.63;
            float u=fract(cell)*.523599;
            vec2 id=vec2(floor(cell),seed);
            stroke=2.5*exp(-420.*abs(y))+.67*exp(-47.*abs(y));
            stroke+=thunderTwig(u,y,1.,id)+thunderTwig(.523599-u,y,-1.,id+3.7);
        }
        // The shock radiates from an off-centre point directly below the cloud
        vec3 axis=normalize(vec3(.24,1.,.32));
        float radius=length(ray-axis);
        float jitter=.047*(field(ray*16.+seed)-.5)+.018*(field(ray*57.+seed)-.5);
        float rings=0.;
        for (int i=0;i<3;i++) {
            float phase=age-.128*float(i);
            float d=abs(radius+jitter-1.72*phase);
            rings+=smoothstep(.0,.07,phase)*(1.-smoothstep(.44,.91,phase))
                    *(1.37*exp(-255.*d)+.31*exp(-34.*d));
        }
        clouds+=vec3(.33,.38,1.)*(.16+.84*rim)*power*exp(-6.*abs(y));
        clouds+=vec3(.62,.81,1.)*stroke*sqrt(power)+vec3(.45,.58,1.)*rings*(.46+.55*rim);
    }
    return vec4(clouds,1.);
}

void main() {
    vec3 ray=normalize(worldRay);
    if (ray.y<=-.15) { fragColor=vec4(0.); return; }
    vec4 pixel=thunderHead(ray,Clock.x,smoothstep(-.23,.29,cos(Clock.y)));
    fragColor=vec4(pixel.rgb,pixel.a*Opacity*smoothstep(-.15,.01,ray.y));
}
