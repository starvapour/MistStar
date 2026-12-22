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

// Streamers of spindrift, stretched horizontally across a diffuse snow sky.
vec4 blizzard(vec3 r,float t,float day) {
    vec3 color=mix(vec3(.76,.84,.91),vec3(.27,.4,.57),smoothstep(.01,.98,r.y));
    vec2 q=vec2(r.x+.33*r.z,r.y-.17*r.x);
    float ramp=sin(.81*t+q.x*1.7)*.14;
    for (int n=0;n<5;n++) {
        float layer=float(n);
        vec3 p=vec3(q.x*1.3-t*(.26+layer*.143),q.y*(4.5+layer*2.8)+layer*17.,r.z*1.8+.06*t);
        p.y+=.87*field(p*.57)+.31*sin(p.x*.78+layer);
        float m=field(p);
        float filaments=field(vec3(p.x*1.9,p.y*6.,p.z));
        float plume=smoothstep(.29,.97,m+.24*filaments+ramp);
        color=mix(color,vec3(.89,.96,1.)-.09*layer,plume*.58);
    }
    float glare=exp(-pow(length(r-normalize(vec3(-.35,.49,.82)))*2.9,2.));
    color+=.21*glare;
    color=mix(color,vec3(.83,.91,.96),1.-smoothstep(.0,.24,r.y));
    return vec4(color*mix(vec3(.19,.25,.39),vec3(1.),day),1.);
}

void main() {
    vec3 ray=normalize(worldRay);
    vec4 pixel=blizzard(ray,Clock.x,smoothstep(-.23,.29,cos(Clock.y)));
    fragColor=vec4(pixel.rgb,pixel.a*Opacity*smoothstep(-.15,.01,ray.y));
}
