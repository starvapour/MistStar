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

// A forked discharge travelling along the underside of a cloud
vec2 discharge(vec3 ray,float t) {
    float cycle=t*.34;
    float seed=floor(cycle),age=fract(cycle);
    float theta=seed*2.4;
    vec3 axis=vec3(.8*sin(theta),.6,.8*cos(theta));
    float dp=dot(ray,axis);
    float halo=exp(-6.*(1.-dp));
    float pulse=exp(-8.*age)*(.77+.23*cos(61.*age));
    float light=halo*(pulse+.3*Clock.z);
    if (dp<.32 || age>.61) return vec2(light,0.);
    float u=dot(ray,vec3(cos(theta),0.,-sin(theta)));
    float v=dot(ray,vec3(-.6*sin(theta),.8,-.6*cos(theta)));
    vec3 k=vec3(u,seed,4.);
    float strand=v-.27*(field(k*5.)-.5)-.098*(field(k*24.)-.5)
                  -.046*(field(k*89.)-.5)-.018*(field(k*280.)-.5);
    float d=abs(strand);
    if (u>-.35 && u<.16) d=min(d,1.65*abs(strand+.42*(u-.16)+.06*(field(k*70.)-.5)));
    float arc=(.36*exp(-38.*d)+1.85*exp(-452.*d))*sqrt(pulse)*smoothstep(.42,.82,dp);
    return vec2(light,arc);
}

// View of a descending vortex against the distant cloud deck
vec4 funnel(vec3 ray,float t,float daylight,float flash) {
    // Slice the cone in a vertical plane normal to its bearing
    vec2 horizontal=spin(.29+.055*sin(.12*t))*ray.xz;
    if (horizontal.y<=.1) return vec4(0.);
    vec2 uv=vec2(horizontal.x,ray.y)/horizontal.y;
    if (abs(uv.x)>1.32 || uv.y>1.55) return vec4(0.);
    float h=clamp(uv.y,0.,1.45);
    float reach=.21+(.23+.41*h)*h;
    float bend=.085*sin(2.6*h+.38*t)+.046*sin(4.1*h-.24*t);
    if (abs(uv.x-bend)>1.65*reach+.07) return vec4(0.);
    vec4 sum=vec4(0.);
    // Front, shoulder and far wall of the funnel shear past one another
    for (int i=0;i<7;i++) {
        float z=(float(i)-3.)*.37;
        float altitude=uv.y*(1.+z*reach*.42);
        vec2 ring=vec2((uv.x-bend)*(1.+z*reach*.42)/reach,z);
        float r=length(ring);
        // Keep vertical shear bounded even after days of world time
        float phase=.56*t+.82*sin(.31*t-2.3*h)+4.*altitude+1.9*r;
        vec2 q=spin(phase)*ring;
        vec3 p=vec3(q*2.1,10.*altitude-.73*t);
        float swirl=billow(p,.16*t);
        float edge=1.-smoothstep(.62,1.42,r-.42*(swirl-.92));
        float a=edge*smoothstep(.45,1.13,swirl+.33*(1.-r))*.78;
        float rim=smoothstep(.36,1.22,r)*(.57+.43*ring.x);
        float shade=.115+.38*swirl+.55*rim;
        vec3 color=mix(vec3(.034,.035,.086),vec3(.27,.32,.49),shade*shade);
        color*=.42+.58*daylight;
        color+=vec3(.42,.66,1.)*flash*(.14+rim);
        sum+=vec4(color,1.)*(1.-sum.a)*a;
        if (sum.a>.98) break;
    }
    return sum*smoothstep(-.065,.066,uv.y)*(1.-smoothstep(.52,1.42,uv.y));
}


vec4 vortex(vec3 r,float t,float day) {
    vec2 q=r.xz-vec2(.17,.52);
    float radius=length(q);
    vec2 light=Clock.z<0.?vec2(0.):discharge(r,t);
    vec3 color=vec3(.024,.025,.069);
    float trans=1.;
    for (int i=0;i<7;i++) {
        float z=float(i)/7.;
        vec2 swirl=spin(4.3*radius-.24*t+.19*z)*q;
        vec3 p=vec3(swirl.x,r.y,swirl.y)*(3.4+1.95*z);
        p.y+=.43*z-.08*t;
        float n=field(p*1.4+vec3(0.,.09*t,0.));
        p+=vec3(.66,-.85,.58)*(n-.5);
        float d=billow(p*1.74,.12*t);
        float a=smoothstep(.6,1.34,d+.23*z+.11)*.69;
        float edge=clamp(.40+1.55*(d-.45-field(p*1.74+vec3(.11,.26,.24))),0.,1.);
        float shade=pow(clamp(1.51-d,0.,1.),2.)*(.47+.93*edge+.49*z);
        color+=trans*a*(vec3(.41,.46,.73)*shade+vec3(.3,.5,1.)*light.x);
        trans*=1.-a;
    }
    vec4 cone=funnel(r,t,day,light.x);
    color=mix(vec3(.20,.27,.36),color,smoothstep(-.034,.24,r.y))*(.4+.6*day);
    return vec4(color*(1.-cone.a)+cone.rgb+vec3(.64,.81,1.)*light.y,1.);
}

void main() {
    vec3 ray=normalize(worldRay);
    if (ray.y<=-.15) { fragColor=vec4(0.); return; }
    vec4 pixel=vortex(ray,Clock.x,smoothstep(-.23,.29,cos(Clock.y)));
    fragColor=vec4(pixel.rgb,pixel.a*Opacity*smoothstep(-.15,.01,ray.y));
}
