#version 150
in vec2 local;
uniform vec3 Vision;
out vec4 fragColor;

float halo(float d,float w) {
    float f=d/w;
    return 1./(1.+f*f);
}

// Curved vanes split into barbs. Each one carries a nested, offset image of the same plume.
vec4 plume(vec2 p,float seed,float phase,float pixel) {
    float y=p.y;
    float bend=.24*sin(3.7*y+seed+phase)+.08*sin(7.*y-seed+phase);
    float x=p.x-bend;
    float h=clamp(y+.5,0.,1.);
    float width=.19*pow(max(.0001,4.*h*(1.-h)),.71)*(.91+.21*h+.09*sin(seed+11.*y));
    float u=abs(x)/width;
    float sweep=y-.24*abs(x)-.16*u*u+.032*sin(13.*y+seed+phase);
    float vane=1.-smoothstep(.68,1.04,u+.09*sin(53.*sweep+seed));
    vane*=smoothstep(0.,.08,h)*(1.-smoothstep(.977,1.,h));
    float spine=halo(x,.003+pixel)+.29*halo(x,.018);
    float teeth=sin(112.*sweep+sign(x)*seed+phase*3.);
    float satin=.5+.5*cos(22.*sweep-5.*phase+seed);
    float barb=halo(teeth,.17+pixel*120.)*(.14+.86*satin);
    vec2 eye=vec2(8.*x,6.2*(y-.215)+1.1*x);
    float ring=length(eye)+.086*sin(eye.y*4.+phase);
    float ripple=halo(sin(9.*ring-2.*phase),.23)*halo(ring-.63,.41);
    vec3 ink=mix(vec3(.015,.035,.21),vec3(.046,.31,.85),satin);
    ink+=vec3(.05,.32,.6)*barb+vec3(.25,.43,.98)*ripple;
    ink*=.37+.63*smoothstep(.1,.42,ring);
    ink+=vec3(.54,.93,1.)*(.81*spine+.71*halo(ring-.62,.024)+.35*halo(u-.85,.032));
    return vec4(ink,vane*(.53+.27*satin+.12*barb));
}

void main() {
    float phase=Vision.y*.52359878;
    float aspect=max(1.,Vision.x);
    vec2 p=local*vec2(aspect,1.);
    float pixel=abs(dFdy(p.y));
    float wave=sin(11.*length(p+.1*sin(phase))-4.*phase);
    vec3 c=vec3(.012,.034,.145)+vec3(.014,.08,.17)*(.5+.5*wave);
    float opacity=.54;
    // Broad elliptical peripheral fans scaled to screen aspect, side-wing curtains covering left/right thirds, and central crossing plumes.
    for(int i=0;i<11;i++) {
        float n=float(i);
        float a=n*2.39996+.21*sin(phase+n);
        vec2 axis=vec2(cos(a),sin(a));
        vec2 offset;
        float size;
        if (i<7) {
            float r=.72+.14*sin(n+phase);
            offset=axis*vec2(aspect*.78,1.)*r;
            size=2.68;
        } else if (i<9) {
            float side=i==7?-1.:1.;
            float sa=side*1.35+.24*sin(phase*1.1+n);
            axis=vec2(cos(sa),sin(sa));
            offset=vec2(side*aspect*.78,.16*sin(phase+n*2.));
            size=2.75;
        } else {
            offset=axis*.08;
            size=2.10;
        }
        vec2 v=p-offset;
        vec2 q=vec2(dot(v,vec2(axis.y,-axis.x)),dot(v,axis))/size;
        q.y+=.09*sin(n*4.+phase);
        vec4 layer=plume(q,1.7*n,phase,pixel/size);
        c=mix(c,layer.rgb,layer.a);
        opacity=max(opacity,.54+.46*layer.a);
    }
    fragColor=vec4(c,Vision.z*opacity);
}
