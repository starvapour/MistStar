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

// Sunlit cloud banks, descending curtains of rain and shafts of light between them
vec4 cloudSwallow(vec3 ray,float t,float day) {
    vec3 light=normalize(vec3(.42,.71,.52));
    float glow=pow(max(0.,dot(ray,light)),5.);
    vec2 wind=vec2(-.053,.027)*t;
    vec2 ground=ray.xz/(.37+max(0.,ray.y));
    vec2 drift=ground*2.65+wind;
    float opening=field(vec3(drift*.76,.021*t));
    vec3 color=vec3(0.);
    float alpha=0.;
    // A broken deck of convex cauliflower lobes with translucent sun-facing rims
    for (int i=0;i<6;i++) {
        float h=float(i)*.2;
        vec3 p=vec3(drift+ground*h*1.21,h*1.54+.047*t);
        float lobe=field(p);
        float froth=billow(p*2.17,.073*t);
        float d=.90*lobe+.36*froth+.52*opening-.15*abs(h-.45);
        float a=smoothstep(.946,1.17,d)*.83;
        float curl=clamp(.53+1.8*(lobe-field(p+vec3(light.xz,.22)*.43)),0.,1.);
        float edge=1.-smoothstep(1.01,1.34,d);
        vec3 lit=mix(vec3(.24,.42,.60),vec3(.96,.99,1.),clamp(.08+.53*curl+.44*h+.42*edge,0.,1.));
        lit+=vec3(1.,.79,.43)*edge*(.19+.43*glow);
        color+=lit*(1.-alpha)*a;
        alpha+=(1.-alpha)*a;
        if (alpha>.985) break;
    }
    // Azimuthal streaks remain vertical as the camera turns
    vec2 bearing=ray.xz/max(.15,length(ray.xz));
    vec3 band=vec3(bearing*5.4+wind,.041*t);
    float mist=smoothstep(.47,.78,field(band))*(1.-smoothstep(.04,.61,ray.y));
    float streak=field(vec3(band.xy*17.,ray.y*2.5+t*.91));
    float curtain=mist*(.16+.47*streak);
    vec3 axis=ray;
    vec2 fan=vec2(dot(axis,normalize(vec3(light.z,0.,-light.x))),dot(axis,cross(light,normalize(vec3(light.z,0.,-light.x)))));
    vec2 radial=fan/max(.04,length(fan));
    float shaft=pow(field(vec3(radial*6.,.043*t)),2.)*(.08+.41*glow);
    vec3 tint=mix(vec3(.16,.26,.45),vec3(1.),day);
    color=mix(color,vec3(.47,.70,.88),curtain);
    alpha=mix(alpha,1.,curtain);
    color+=vec3(1.,.94,.71)*shaft*(1.-alpha);
    alpha+=shaft*(1.-alpha);
    return vec4(tint*color/max(.001,alpha),alpha);
}

// Forks share their exact root with the bright horizontal channel

void main() {
    vec3 ray=normalize(worldRay);
    if (ray.y<=-.15) { fragColor=vec4(0.); return; }
    vec4 pixel=cloudSwallow(ray,Clock.x,smoothstep(-.23,.29,cos(Clock.y)));
    fragColor=vec4(pixel.rgb,pixel.a*Opacity*smoothstep(-.15,.01,ray.y));
}
