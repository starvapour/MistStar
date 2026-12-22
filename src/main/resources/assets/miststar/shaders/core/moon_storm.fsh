#version 150
uniform sampler2D Sampler0;
uniform vec3 Weather;
in vec3 worldRay;
out vec4 fragColor;

// Packed adjacent slices, periodic across all three axes.
float field(vec3 p) {
    vec3 i=floor(p), f=fract(p);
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
    p=p.zxy*2.13+vec3(0.,t,0.);
    n+=.5*field(p);
    p=p.zxy*2.02-vec3(t,0.,0.);
    n+=.25*field(p)+.125*field(p*2.07)+.065*field(p*4.1);
    return n;
}

void main() {
    vec3 ray=normalize(worldRay);
    bool fire=Weather.y>.5;
    float t=Weather.x;
    vec3 horizon=fire ? vec3(1.,.35,.065) : vec3(.29,.25,.54);
    float fade=smoothstep(-.065,.23,ray.y);
    if (fade==0.) { fragColor=vec4(horizon,1.); return; }

    // Spherical shell centred off the zenith. Rotate the inner wall faster.
    vec3 local=ray;
    local.yz=spin(.634)*local.yz;
    local.xy=spin(.32)*local.xy;
    float r=length(local.xz);
    vec2 q=spin(1.85*r-t*.095)*local.xz;
    float eye=smoothstep(.05,.38,r+field(vec3(q*6.,.1*t))*.13);
    float flash=0., arc=0.;
    vec3 light=normalize(vec3(-.54,.58,-.67));
    if (!fire && Weather.z>=0.) {
        float cycle=t*.71;
        float angle=floor(cycle)*2.4;
        vec3 center=vec3(.82*sin(angle),.58,.82*cos(angle));
        float pulse=exp(-8.*fract(cycle))*(.8+.2*cos(56.*cycle));
        vec3 tangent=vec3(cos(angle),0.,-sin(angle));
        float u=dot(ray,tangent), v=dot(ray,cross(tangent,center));
        if (dot(ray,center)>.78 && pulse>.025) {
            float seed=floor(cycle);
            vec3 k=vec3(u,seed,17.);
            float path=.27*(field(k*6.)-.5)+.096*(field(k*25.)-.5)+.044*(field(k*84.)-.5)+.012*(field(k*270.)-.5);
            float dist=abs(v-path);
            float fork=abs(v-path-.65*(u-.08)+.035*(field(k*96.)-.5));
            if (u>.08 && u<.32) dist=min(dist,fork*1.9);
            arc=sqrt(pulse)*(1.-smoothstep(.13,.53,abs(u)))*(.55*exp(-36.*dist)+2.*exp(-440.*dist));
        }
        flash=pulse*exp(-4.*distance(ray,center))+.36*Weather.z;
    }
    float hot=pow(max(dot(ray,light),0.),6.);
    vec3 sky=fire ? vec3(1.3,.47,.09)+hot*vec3(.6,.72,.38)
                  : vec3(.36,.39,.8)+hot*vec3(.6,.56,.37)+flash;
    vec4 sum=vec4(0.);
    float jitter=.32+.36*fract(52.982*fract(dot(gl_FragCoord.xy,vec2(.06711,.00584))));
    for(int i=0;i<14;i++) {
        float h=(float(i)+jitter)/14.;
        float d=2.6+2.4*h;
        vec3 p=vec3(q.x,local.y,q.y)*d;
        p.y+=.12*t-.8*h;
        if (fire) {
            p=ray*d*1.17;
            p.xz=spin(.15*p.y+.078*t)*p.xz;
            p.y-=t*.24;
        }
        float warp=field(p*1.27+vec3(0.,.2*t,0.));
        p+=vec3(.62,-.79,.45)*(warp-.5);
        float density=billow(p*2.1,.21*t);
        float mask=fire ? 1. : eye;
        float a=smoothstep(.73,1.33,density+.22*h-.24*(1.-mask))*mask*.64;
        // Forward difference along the light direction highlights protruding edges.
        float edge=clamp(.55+1.7*(density-.48-field(p*2.1+light*.39)),0.,1.);
        float rim=clamp(1.5-density,0.,1.);
        float glow=rim*rim*(.55+edge+1.4*h);
        vec3 color;
        if (fire) {
            color=vec3(.095,.042,.058)+vec3(.57,.10,.018)*glow
                  +vec3(1.4,.70,.08)*glow*glow*(.6+hot);
        } else {
            color=vec3(.04,.035,.11)+glow*mix(vec3(.33,.18,.59),vec3(.52,.72,1.),hot)
                  +vec3(.66,.73,1.)*flash*(.48+glow);
        }
        sum+=vec4(color,1.)*(1.-sum.a)*a;
        if (sum.a>.98) break;
    }
    vec3 rgb=sum.rgb+sky*(1.-sum.a)+arc*vec3(.72,.77,1.);
    if (fire) {
        vec3 plume=ray*vec3(11.,3.,11.);
        plume.y-=t*.75;
        plume.xz=spin(t*.09+ray.y*.6)*plume.xz;
        vec3 ash=plume*vec3(7.,17.,7.);
        float spark=field(floor(ash));
        if (spark>.92) {
            vec3 offset=fract(ash)-.5;
            rgb+=vec3(1.5,.92,.25)*smoothstep(.92,1.,spark)*exp(-36.*dot(offset,offset));
        }
        float heat=smoothstep(.94,1.52,billow(plume,.29*t));
        rgb+=vec3(1.,.27,.018)*heat*exp(-4.*max(ray.y,0.));
    }
    fragColor=vec4(mix(horizon,rgb,fade),1.);
}
