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

// Tangled streamlines feeding a rotating opening above a moving ground funnel.
vec4 canopy(vec3 r,float t,float day) {
    vec2 p=r.xz/max(.21,r.y)-vec2(.24,.69);
    float l=length(p);
    vec2 q=spin(t*.42-1.6*log(.15+l))*p;
    float tendril=field(vec3(q*vec2(1.5,5.),.15*t));
    float grit=field(vec3(q*vec2(4.,17.),.26*t));
    float arc=sin(l*6.+t*.5+tendril*3.);
    float curtain=smoothstep(.055,.41,l+.12*arc);
    vec3 eye=vec3(.66,.77,.61)*exp(-l*2.);
    vec3 cloud=mix(vec3(.035,.08,.076),vec3(.31,.45,.36),.49*tendril+.2*grit+.19*arc+.15);
    vec3 sky=mix(eye,cloud,curtain);
    sky=mix(vec3(.46,.55,.45),sky,smoothstep(.0,.31,r.y));
    return vec4(sky*(.26+.74*day),1.);
}

void main() {
    vec3 ray=normalize(worldRay);
    if (ray.y<=-.15) { fragColor=vec4(0.); return; }
    vec4 pixel=canopy(ray,Clock.x,smoothstep(-.23,.29,cos(Clock.y)));
    fragColor=vec4(pixel.rgb,pixel.a*Opacity*smoothstep(-.15,.01,ray.y));
}
