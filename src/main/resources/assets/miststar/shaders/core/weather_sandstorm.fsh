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

// A sunlit upper vault cut by a rolling ochre haboob. The dust front rises from the horizon.
vec4 sandWall(vec3 r,float t,float day) {
    vec3 sun=normalize(vec3(.32,.61,.7));
    float d=length(r-sun);
    vec3 color=mix(vec3(.97,.61,.31),vec3(.44,.4,.35),smoothstep(.2,.9,r.y));
    color+=vec3(.57,.57,.32)*(exp(-6.*d)+.98*(1.-smoothstep(.059,.067,d)));
    for(int n=0;n<6;n++) {
        float k=float(n);
        vec3 p=vec3(r.x*4.-t*(.13+.03*k),r.y*3.+t*.2,r.z*4.+19.*k);
        vec2 slope=vec2(field(p),field(p*2.63));
        float top=.52+.14*sin(t*.25+2.*r.z)-.062*k+.29*slope.x+.13*slope.y;
        float edge=top-r.y;
        float sand=smoothstep(-.042,.065,edge);
        float ledge=exp(-max(edge,0.)*13.);
        float grain=field(p*5.);
        vec3 dust=mix(vec3(.27,.10,.052),vec3(.91,.51,.19),.14+.11*k+.44*ledge);
        color=mix(color,dust*(.69+.38*slope.y+.18*grain),sand*.87);
    }
    return vec4(color*mix(vec3(.21,.22,.27),vec3(1.),day),1.);
}

void main() {
    vec3 ray=normalize(worldRay);
    if (ray.y<=-.15) { fragColor=vec4(0.); return; }
    vec4 pixel=sandWall(ray,Clock.x,smoothstep(-.23,.29,cos(Clock.y)));
    fragColor=vec4(pixel.rgb,pixel.a*Opacity*smoothstep(-.15,.01,ray.y));
}
