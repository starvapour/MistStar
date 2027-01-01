#version 150

flat in vec3 eye;
in vec3 plane;
flat in float seconds;
flat in float activity;
flat in int kind;
flat in vec2 centerUV;
uniform sampler2D Sampler0;
uniform int Capture;
out vec4 fragColor;

const float TAU=6.28318530718;
float cycle;
float pixel;

float hash(vec2 p) {
    vec3 h=fract(p.xyx*vec3(.1031,.11369,.13787));
    h+=dot(h,h.yzx+19.19);
    return fract((h.x+h.y)*h.z);
}

float noise(vec2 p) {
    vec2 i=floor(p),f=fract(p);
    f=f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+1.),f.x),f.y);
}

float bell(float d) { return exp2(-d*d); }
float sat(float v) { return clamp(v,0.,1.); }
mat2 rotate(float a) { float c=cos(a),s=sin(a); return mat2(c,s,-s,c); }

// 以径向为窄轴，沿开普勒剪切方向拉长湍流。不在极角接缝处重置噪声
float strands(vec2 d,float r,float signSpin) {
    if(kind>=4 || pixel>.17) return .63;
    vec2 a=rotate(signSpin*cycle*17.+r*2.7)*d;
    vec2 b=rotate(signSpin*cycle*9.+r*3.7)*d;
    float warp=.041*noise(4.*a+vec2(7.*r,1.))+.022*b.x;
    float w=r+warp;
    float f=noise(vec2(w*14.,.7)+a*3.4);
    float g=noise(vec2(w*41.+f*.5,8.)+b*4.3);
    float fine=noise(vec2(w*113.+g,9.)+a*6.);
    return (.22+f*1.18)*(.29+g*1.17)*mix(.35+fine*1.3,1.,sat(pixel*15.));
}

// 视点、轨道面和光线定义一个截面，直接求弯曲轨迹与盘面的前后两次交点
vec4 well(vec3 p,vec3 v,vec3 axis,float radius,vec3 warm,vec3 hot,float spin) {
    float b=max(.0001,length(p)/radius);
    float edge=pixel/radius;
    vec3 u=p/(b*radius);
    float m=dot(axis,v),n=dot(axis,u);
    float side=m<0.?-1.:1.;
    float sn=max(abs(m),.009);
    vec2 polar=normalize(vec2(sn,-side*n));
    vec3 along=normalize(cross(axis,abs(axis.z)<.95?vec3(0,0,1):vec3(1,0,0)));
    vec3 local=polar.x*u+polar.y*v;
    vec2 dir=vec2(dot(along,local),dot(cross(axis,along),local));
    float speed=dot(cross(axis,local),v)*spin;
    float beam=exp(speed*1.12);
    float fall=b-1.;
    float black=1.-smoothstep(-edge,edge,fall);
    float fade=smoothstep(.0,.09,fall);
    float primary=0.,secondary=0.,fog=0.;
    for(int i=0;i<2;i++) {
        float k=1.-polar.y;
        float inv=polar.x+.194*k*k/max(.25,b);
        float r=b/max(.001,inv);
        if (r>1.07 && r<3.38 && (i==0 || b>.995)) {
            float rim=smoothstep(1.14,1.46,r)*(1.-smoothstep(2.03,3.35,r));
            float dust=strands(dir,r,spin);
            float bath=bell((r-1.62)*1.15);
            float intensity=rim*(.1+1.64*dust)*bath;
            // 热斑沿吸积盘内缘剪切，算力源的两束窄带逆向掠过观测面
            if (activity>0.) {
                vec2 filament=rotate(spin*(cycle*73.+3.6*r))*dir;
                float arc=spin<0.?abs(filament.x):filament.x;
                float flux=bell((1.-arc)*(spin<0.?9.:4.));
                intensity*=1.+activity*(.36+1.28*flux);
            }
            if (i==0) {
                float shade=polar.y>0.?1.:fade;
                primary=intensity*shade;
                fog=.25*rim*shade;
            } else secondary=intensity*fade;
        }
        polar=-polar;
        dir=-dir;
    }
    float gap=abs(fall);
    float photon=bell((fall-.011)/max(.012,edge))+.28*bell((fall-.053)/max(.006,edge));
    float glare=exp(-gap*8.)*(.22+.34*fade)+.085*bell(fall*1.4);
    float corona=photon*.93*min(1.,.023/edge)+glare;
    float mid=b*n;
    float equator=bell(mid/(.07+.05*b+abs(m)*.94))*(1.-smoothstep(1.64,3.22,b));
    float power=(primary+equator*.13*fade)*beam+secondary*.55/beam;
    vec3 L=warm*(.88*power+.58*glare)+hot*(.53*corona*(.42+.65*beam)+.51*power*power);
    if (activity>0.) {
        float drive=activity*(.88+.12*sin(cycle*91.));
        L+=hot*drive*corona*.47;
        if (spin>0.) {
            // 缩窄的极轴辉光在玻璃舱内消散，近极轴俯视时自然隐去
            float polarRadius=length(p-axis*dot(p,axis));
            float jet=bell(polarRadius/(.14+.04*b))*smoothstep(.96,1.28,b)*(1.-smoothstep(1.58,2.25,b));
            L+=drive*jet*hot*.86;
        } else L+=vec3(.13,.49,1.)*drive*(secondary+primary*.34)*fade;
    }
    L*=smoothstep(.84,1.0,b);
    float depth=black+.74*fade*bell(fall*2.)+fog+primary*.74+secondary*.5+.33*equator;
    return vec4(L,sat(depth));
}

// 观察窗的边缘掠射反光随视角移动，和实体压条、静态玻璃切边共用尺寸
vec4 window(vec3 view,bool server) {
    float halfSide=server?6.:6.5;
    vec3 side=vec3(sign(view.x),0,0);
    float d=abs(view.x)<.00001?1.e5:(halfSide*sign(view.x)-plane.x)/view.x;
    float dz=abs(view.z)<.00001?1.e5:(halfSide*sign(view.z)-plane.z)/view.z;
    if (dz<d) {
        d=dz;
        side=vec3(0,0,sign(view.z));
    }
    if (!server) {
        vec3 cut=vec3(sign(view.x),0,sign(view.z));
        float dc=(10.5-dot(plane,cut))/max(.00001,dot(view,cut));
        if (dc<d) {
            d=dc;
            side=cut*.707107;
        }
    }
    vec3 hit=plane+d*view;
    float w=dot(side,view);
    float z=server?5.:4.5;
    if (hit.y < -z || hit.y > z || max(abs(hit.x),abs(hit.z))>halfSide+.001 ||
        (!server && abs(hit.x)+abs(hit.z)>10.501)) return vec4(0.);
    float x=hit.x*side.z-hit.z*side.x;
    vec3 ray=reflect(-view,side);
    float f=x-.43*hit.y+3.7*(ray.z-ray.x)-.7;
    float streak=.087*bell((f+3.)/.63)+.06*bell((f+4.)/.18);
    float rim=.078*bell((abs(hit.y)-z+.29)*4.);
    float amount=(.008+rim+streak+.28*pow(1.-sat(w),4.))*(server?.94:1.);
    vec3 glint=server?vec3(.52,.59,1.):vec3(1.,.71,.39);
    return vec4(mix(vec3(.68,.83,1.),glint,activity*.7),amount+activity*rim*1.2);
}

void main() {
    cycle=seconds*(TAU/120.);
    vec3 v=normalize(eye-plane);
    vec3 p=plane-v*dot(plane,v);
    float r=length(p);
    pixel=max(.003,length(dFdx(plane)));
    bool compute=kind==1 || kind==5;
    vec4 coat=kind>=4?vec4(0.):window(v,compute);
    if (r>5.8 && coat.a<.015) discard;
    vec4 col=vec4(0.);
    if (r<=5.8) {
        if (compute) {
            vec3 axis=normalize(vec3(.23,1.,.18));
            col=well(p,v,axis,2.16,vec3(.39,.31,1.4),vec3(.77,.86,1.),-1.);
        } else {
            vec3 axis=normalize(vec3(-.24,1.,-.135));
            col=well(p,v,axis,1.98,vec3(1.18,.48,.16),vec3(1.,.91,.69),1.);
        }
    }
    float fade=1.-smoothstep(4.36,5.77,r);
    vec3 color=(1.-exp(-col.rgb*1.18))*fade;
    float alpha=max(col.a*fade,max(color.r,max(color.g,color.b)));
    // 屏幕空间薄透镜，在明环外采样被偏折的背景，越靠近舱边偏折越小
    if (Capture!=0 && kind<4 && centerUV.x>-9. && r<5.77 && alpha<.999) {
        vec2 size=vec2(textureSize(Sampler0,0));
        vec2 uv=gl_FragCoord.xy/size;
        float radius=compute?2.16:1.98;
        float bend=1.85*radius*radius/max(.01,r*r)*(1.-smoothstep(3.55,5.77,r));
        vec2 source=mix(uv,centerUV,min(1.84,bend));
        vec2 border=min(source,1.-source)*size;
        float weight=(1.-alpha)*fade*smoothstep(.5,3.,min(border.x,border.y));
        color+=texture(Sampler0,clamp(source,.5/size,1.-.5/size)).rgb*weight;
        alpha+=weight;
    }
    color=mix(color,coat.rgb,coat.a);
    alpha=mix(alpha,1.,coat.a);
    if(alpha<.004) discard;
    fragColor=vec4(color/alpha,alpha);
}
