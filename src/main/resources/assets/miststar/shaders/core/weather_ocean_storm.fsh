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

// A detached shelf cloud and distant vertical rain curtains over the sea.
vec4 squall(vec3 r,float t,float day) {
    float u=r.x+.29*r.z;
    float h=r.y+.046*sin(u*6.+t*.17);
    vec3 sky=mix(vec3(.74,.83,.83),vec3(.12,.21,.26),smoothstep(.14,.76,h));
    float bands=field(vec3(u*39.-t*2.,r.z*14.,r.y*1.2+.15*t));
    sky*=.61+.38*bands;
    for (int n=0;n<4;n++) {
        float row=float(n);
        vec3 p=vec3(u*5.-t*.21,r.z*4.+row*7.,t*.073+row);
        float line=.24+row*.14+.105*field(p)+.036*field(3.*p);
        float a=h-line;
        float roll=field(vec3(p.x*1.5,p.y,a*9.+t*.38));
        vec3 col=mix(vec3(.028,.066,.086),vec3(.51,.68,.71),(.63+.36*roll)*exp(-abs(a-.071)*14.));
        sky=mix(sky,col,smoothstep(-.04,.042,a));
    }
    if (Clock.z>=0.) {
        float id=floor(t*.29);
        float flash=exp(-fract(t*.29)*12.);
        float s=abs(u-.35*sin(id*31.)-.098*(field(vec3(h*8.,id,0.))-.5)-.036*(field(vec3(0.,id,h*140.))-.5));
        sky+=vec3(.61,.88,1.)*flash*(exp(-s*12.)+.87*exp(-s*421.))*(1.-smoothstep(.31,.45,h));
    }
    return vec4(sky*(.32+.68*day),1.);
}

void main() {
    vec3 ray=normalize(worldRay);
    if (ray.y<=-.15) { fragColor=vec4(0.); return; }
    vec4 pixel=squall(ray,Clock.x,smoothstep(-.23,.29,cos(Clock.y)));
    fragColor=vec4(pixel.rgb,pixel.a*Opacity*smoothstep(-.15,.01,ray.y));
}
