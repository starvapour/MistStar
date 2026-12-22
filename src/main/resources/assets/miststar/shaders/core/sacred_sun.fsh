#version 150

uniform vec3 Origin;
uniform float Age;
uniform float Layer;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
in vec3 local;
in vec3 outward;
in vec3 flow;
out vec4 fragColor;
const float TAU=6.28318530718;
const float R=8.3;

float hash(vec3 p) {
    p=fract(p*vec3(.1031,.11369,.13787));
    p+=dot(p,p.yzx+19.19);
    return fract((p.x+p.y)*p.z);
}

float grain(vec3 p) {
    vec3 j=floor(p), f=fract(p);
    f=f*f*(3.0-2.0*f);
    vec3 a=vec3(1.0,0.0,0.0);
    float b=mix(hash(j),hash(j+a.xyz),f.x);
    float c=mix(hash(j+a.yxz),hash(j+a.xxy),f.x);
    float d=mix(hash(j+a.yzx),hash(j+a.zyx+a.xyz),f.x);
    float e=mix(hash(j+a.yxz+a.zyx),hash(j+1.0),f.x);
    return mix(mix(b,c,f.y),mix(d,e,f.y),f.z);
}

vec3 spin(vec3 p,float a) {
    p.xz=mat2(cos(a),sin(a),-sin(a),cos(a))*p.xz;
    return p;
}

// 无经纬纹理接缝的三维对流场，从大涡流逐级细化到表面亮粒
vec3 photosphere(vec3 n,float facing) {
    float t=Age*.105;
    vec3 p=spin(n,-Age*.037+.12*n.y)*3.6;
    vec3 drift=vec3(grain(p+vec3(0,t,0)),grain(p.yzx+vec3(-t,5,1)),grain(p.zxy+vec3(4,0,t)))-.5;
    p+=drift*.84;
    float terrain=grain(p*1.8+vec3(0,t,0))*.59+grain(p.zxy*3.9-t*.48)*.41;
    vec3 wind=normalize(vec3(.21,1,.54)+drift*.91);
    p+=wind*(.4*terrain+.072*sin(9.0*terrain+t));
    float ridges=grain(p*7.4+drift*2.1-t*.4);
    float cell=grain(p.yxz*18.5+drift*3.0+t*.35);
    float aa=clamp(1.0-.27*length(fwidth(p)*38.0),0.0,1.0);
    float micro=mix(.5,grain(p.zxy*38.0+vec3(t*.22,0,0)),aa);
    float braid=abs(.5-ridges*.7-.3*cell);
    float filament=1.0-smoothstep(.012,.05+min(fwidth(braid),.045),braid);
    float light=clamp(.51+(terrain-.5)*1.14+(cell-.5)*.45+(micro-.5)*.25
                      +.16*filament+.13*facing-.37*pow(1.0-facing,2.2),0.0,1.0);
    vec3 warm=mix(vec3(1.0,.405,.073),vec3(1.0,.81,.32),smoothstep(0.0,.51,light));
    vec3 plasma=mix(warm,vec3(1.0,.997,.91),smoothstep(.28,.9,light));
    plasma+=vec3(.03,.077,.10)*filament;
    plasma+=vec3(.19,.38,.42)*pow(1.0-facing,14.0);
    return min(plasma,vec3(1.0));
}

// 外层球壳仅限定光冕的投影范围，按视线与球心的垂距积分并在切点测试深度
vec4 corona(vec3 ray) {
    float travel=dot(ray,Origin);
    if (travel<=0.0) discard;
    vec3 point=travel*ray-Origin;
    float rho=length(point);
    if (rho<R-.025) discard;
    vec4 clip=ProjMat*ModelViewMat*vec4(ray*travel,1.0);
    gl_FragDepth=.5+.5*clip.z/clip.w;
    float h=max(0.0,rho-R);
    vec3 n=spin(point/rho,-Age*.037);
    vec3 shift=vec3(0.0,Age*.07,0.0);
    float swell=grain(n*7.0+shift);
    float strands=grain(n*44.0+shift+vec3(2.7*swell+h*.58));
    float mist=grain(n*19.0+vec3(2.1*strands-h*.44)+shift.zxy);
    float flecks=grain(n*107.0+vec3(mist*4.2+h*1.2)+shift);
    float rays=pow(.54*strands+.31*mist+.15*flecks,3.0);
    float jet=exp(-h*(.76+1.5*(1.0-swell)));
    float veil=exp(-h*.67);
    vec3 col=vec3(1.0,.84,.48)*exp(-h*5.5)*.81
            +vec3(1.0,.49,.115)*jet*(.26+2.5*rays)
            +vec3(1.0,.68,.25)*veil*.37;
    return vec4(col,1.0-smoothstep(3.2,4.85,h));
}

vec4 filament(float facing) {
    float x=flow.x,k=flow.y;
    float wing=clamp(facing,0.0,1.0);
    float tube=.14*wing+.87*pow(wing,12.0);
    if (k>29.0) {
        float i=k-30.0;
        float phase=TAU*(x+Age*(.045+.023*i));
        float pulse=pow(.5+.5*cos(phase*5.0),12.0);
        float tick=pow(.5+.5*cos(phase*48.0),6.0);
        float section=smoothstep(-.82,-.62,cos(phase*3.0));
        vec3 tint=mix(vec3(1.0,.62,.19),vec3(.82,.98,1.0),abs(i-1.0)<.5?.95:.2);
        return vec4(tint,flow.z*tube*(.05+section*(.54+.57*tick)+1.1*pulse));
    }
    float heat=.5+.5*sin(x*17.0-Age*3.7+k*7.0);
    float surge=pow(.5+.5*sin(x*7.0-Age*2.1+k*4.0),4.0);
    vec3 tint=mix(vec3(1.0,.265,.038),vec3(1.0,.90,.57),tube*(.32+.68*heat));
    return vec4(tint,flow.z*tube*(1.1+.72*surge));
}

void main() {
    vec3 ray=normalize(Origin+local);
    vec3 n=normalize(outward);
    float mu=-dot(ray,n);
    float fade=1.0-smoothstep(144.0,192.0,length(Origin));
    gl_FragDepth=gl_FragCoord.z;
    if (Layer<.5) {
        if (mu<=0.0) discard;
        fragColor=vec4(photosphere(n,mu)*(.66+.34*fade),1.0);
    } else if (Layer<1.5) {
        if ((length(Origin)>13.2)!=(mu>0.0)) discard;
        fragColor=corona(ray);
        fragColor.a*=fade;
    } else {
        if (mu<=0.0) discard;
        fragColor=filament(mu);
        fragColor.a*=fade;
    }
}
