#version 150

uniform sampler2D Sampler0;
uniform float Clock;
uniform vec3 Eye;
in vec3 worldRay;
out vec4 fragColor;

#define t Clock
const vec3 ice=vec3(.36,.87,1.);
float valueNoise(vec3 p) {
    vec3 i=floor(p), f=fract(p);
    f=f*f*(3.-2.*f);
    // 先折回周期再插值，避免长时间运行后高位偏移吞掉纹素内的小数
    vec2 cell=mod(i.xy+vec2(37.,17.)*mod(i.z,256.),256.);
    vec2 c=textureLod(Sampler0,(cell+f.xy+.5)/256.,0.).rg;
    return mix(c.x,c.y,f.z);
}
float cloud(vec3 p) {
    return .54*valueNoise(p)+.26*valueNoise(p*2.14)+.13*valueNoise(p*4.52)+.07*valueNoise(p*9.53);
}
mat2 spin(float a) {
    return mat2(cos(a),sin(a),-sin(a),cos(a));
}
float glow(float x,float width) {
    x/=width;
    return 1./(1.+x*x);
}
// 三股银丝绕同一条有弹性的链轴交错，光沿链身传播，不改变晶体表层
vec2 filament(vec2 uv,float width,float phase) {
    float along=uv.x;
    float crossing=uv.y;
    float k=along*9.42478+phase-.36*t;
    float jitter=(valueNoise(vec3(along*11.,phase,.52*t))-.5)*.031;
    jitter+=(valueNoise(vec3(along*32.,phase,.83*t))-.5)*.008;
    float dist=fract(crossing+.5)-.5;
    float grain=smoothstep(.0,.022,width);
    float core=0.;
    for(int i=0;i<3;i++) {
        float phi=k+2.0944*float(i);
        float path=.013*sin(phi)*(.35+.65*sin(along*3.14159))+jitter;
        float size=.0029+.56*width;
        core+=glow(dist-path,size)*(.72+.27*cos(phi))*.0029/size;
    }
    float current=pow(max(.0,sin(along*1.74-t*.76+phase*2.)),10.);
    float body=glow(dist-jitter,.014+width)*.015/(.015+width);
    float air=glow(dist,.063+width);
    float silver=.50*core+.20*body+.082*air;
    return vec2(silver*(.71+.24*current),air*(.09+.105*current))*(1.-.52*grain);
}
vec3 lattice(vec2 point,float depth,float pixel) {
    vec2 uv=spin(.63+.14*depth)*point/(2.72+depth*.51);
    float drift=.22*t+depth*3.7;
    // 相邻的结点一起伸缩，在大跨度上弯曲网面，避免薄片近似的密集平行纹
    vec2 bend=vec2(sin(uv.y*.96+drift)+.56*cos(uv.x*1.78-drift*.65),
                   sin(.83*uv.x-drift*.8)+.57*cos(uv.y*1.61+drift));
    uv+=bend*.147+.12*vec2(valueNoise(vec3(uv,.17*t)),valueNoise(vec3(uv+17.,.14*t)));
    uv+=.034*vec2(sin(uv.y*4.+drift),sin(uv.x*4.-drift));
    float w=.002+min(.12,pixel*.26)+depth*.0033;
    vec2 lines=filament(uv,w,depth+3.)+filament(uv.yx,w,depth+.83);
    vec2 joint=fract(uv+.5)-.5;
    float node=glow(length(joint),.026+w)*.027/(.027+w);
    float local=.69+.27*valueNoise(vec3(uv*.4,.13*t));
    vec3 wire=vec3(.75,.85,.96)*lines.x+vec3(.24,.49,.74)*lines.y;
    return (wire+vec3(.38,.55,.68)*node)*local;
}
// 将同一片银链网切过顶面和竖面，坐标在台阶转角处连续
vec2 plane(vec3 p) {
    return p.xz+(p.y-3.11)*vec2(.76,-.81);
}
vec3 spaceFrame(vec3 ray) {
    vec3 pos=Eye+worldRay;
    vec3 normal=normalize(cross(dFdx(worldRay),dFdy(worldRay)));
    float facing=clamp(-dot(ray,normal),.0,1.);
    // 角点两侧共用折射位移，法线只控制磨砂层和明暗
    vec3 refracted=refract(vec3(ray.x,-abs(ray.y),ray.z),vec3(0.,1.,0.),.71);
    float pixel=length(worldRay)*.0016/max(.22,facing);
    vec2 p=plane(pos);
    vec2 stepIn=refracted.xz/(-refracted.y);
    float side=1.-abs(normal.y);
    float frost=valueNoise(vec3(p*.37,11.));
    float grain=valueNoise(vec3(p*68.,8.5))-.5;
    float sand=valueNoise(vec3(p*21.,3.6))-.5;
    float grainFade=1.-smoothstep(.006,.038,pixel);
    float vein=cloud(vec3(p*.115,1.9));
    vec3 base=mix(vec3(.028,.066,.118),vec3(.106,.18,.246),vein);
    vec2 warp=vec2(sand,grain)*.017*grainFade;
    vec3 farNet=lattice(p+stepIn*5.2+warp,2.,pixel);
    vec3 middle=lattice(p+stepIn*2.38+warp,1.,pixel);
    vec3 front=lattice(p+stepIn*.77+warp,0.,pixel);
    vec3 field=base+front*.90+middle*vec3(.24,.33,.41)+farNet*vec3(.10,.15,.21);
    // 上层雾面保持静止，掠射时散射增强，压低远处的亮度对比
    float fresnel=pow(1.-facing,3.);
    vec3 face=mix(vec3(.25,.34,.45),vec3(.58,.71,.80),frost);
    float silk=.16+.10*frost+.42*fresnel+.12*glow(vein-.55,.033);
    vec3 result=mix(field,face,silk);
    result+=grain*.077*grainFade+sand*.045*(1.-smoothstep(.012,.07,pixel));
    result=mix(result,vec3(.42,.51,.60),.10);
    return min(result,vec3(.78,.83,.89))*(1.-side*.18);
}

void main() {
    fragColor=vec4(spaceFrame(normalize(worldRay)),1.);
}
