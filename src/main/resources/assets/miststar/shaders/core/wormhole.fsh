#version 150
in vec3 worldRay;
in vec3 viewRay;
uniform mat4 ProjMat;
uniform mat4 ModelViewMat;
uniform vec3 Origin;
uniform vec3 Axis;
uniform float Progress;
uniform sampler2D Sampler0;
out vec4 fragColor;

float hash(vec2 p) {
    vec3 q=fract(p.xyx*vec3(.1031,.1030,.0973));
    q+=dot(q,q.yzx+33.33);
    return fract((q.x+q.y)*q.z);
}

float noise(vec2 p) {
    vec2 f=fract(p), i=floor(p);
    f=f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),
               mix(hash(i+vec2(0,1)),hash(i+1.),f.x),f.y);
}

float stars(vec2 p) {
    vec2 cell=floor(p);
    float h=hash(cell);
    vec2 d=fract(p)-.2-.6*vec2(hash(cell+9.),hash(cell-4.));
    return smoothstep(.83,1.,h)*exp(-dot(d,d)*90.);
}

vec3 beyond(vec2 uv,float t) {
    vec2 p=uv*2.8+vec2(.25*t,.12*t);
    float dust=noise(p*2.)+.52*noise(p*5.)+.25*noise(p*13.)+.13*noise(p*36.);
    float band=exp(-abs(p.y-p.x*.44+.74*dust-.5)*2.);
    vec3 tint=mix(vec3(.12,.38,.72),vec3(.83,.39,.21),noise(p*.83));
    return vec3(.006,.013,.039)+tint*band*dust*dust*.56
        +vec3(.74,.87,1.)*(stars(p*9.)+.56*stars(p*21.));
}

// 每一段放电从上一段的终点延伸，分支共用前半段
float bolts(float angle,float r,float t) {
    vec2 sector=vec2(angle*1.11408+3.5,0.);
    float id=floor(sector.x);
    float pulse=t*16.+hash(vec2(id,1.))*5.;
    float seed=id+floor(pulse)*17.;
    float x=r/(.32+hash(vec2(seed,3.))*.92);
    if (x<0. || x>1.) return 0.;
    float path=.28*(noise(vec2(x*6.,seed))-.5)+.15*(noise(vec2(x*19.,seed))-.5)
              +.045*(noise(vec2(x*53.,seed))-.5);
    float y=fract(sector.x)-.5-path;
    float fork=y-max(0.,x-.42)*(.48+.32*noise(vec2(x*24.,seed)));
    float d=min(abs(y),abs(fork)+.009);
    float flash=smoothstep(x-.17,x+.02,fract(pulse)*3.)*(1.-fract(pulse));
    return flash*(1.-x)*(.022/(.004+d)+.17*exp(-12.*d));
}

float stream(vec2 p,float t) {
    float orbit=length(p);
    float spin=atan(p.y,p.x+.00001)-t*3.6;
    float threads=noise(vec2(orbit*32.,3.*sin(spin)+orbit*3.));
    float vapor=noise(vec2(orbit*11.,cos(spin)*4.+orbit));
    float disk=exp(-abs(orbit-1.24)*3.7)*(.21+.79*threads)*(.45+vapor);
    return disk*smoothstep(.92,1.09,orbit)*(1.-smoothstep(1.8,2.34,orbit));
}

vec2 rotate2(vec2 v,float a) {
    return mat2(cos(a),sin(a),-sin(a),cos(a))*v;
}

// 三个波段近似取样，频率比大于一时将长波段能量移向短波
vec3 spectral(vec3 light,float ratio) {
    vec3 shifted=ratio>1. ? vec3(light.r*.28,light.r*.75,light.g+.22*light.b)
                          : vec3(light.g+.25*light.r,light.b*.55,light.b*.19);
    float weight=clamp(abs(log(ratio))*2.7,0.,.82);
    return mix(light,shifted,weight)*clamp(pow(ratio,1.4),.69,1.42);
}

void main() {
    float t=Progress;
    float bloom=smoothstep(.265,.75,t);
    float fall=smoothstep(.64,.96,t);
    float radius=.024+.122*smoothstep(.0,.21,t)+1.52*bloom;
    vec3 center=Origin+Axis*(2.75-2.51*fall);
    vec3 ray=normalize(worldRay);
    float along=dot(ray,center);
    float gap=length(center-along*ray);
    float distanceToCenter=length(center);
    float inside=1.-smoothstep(.5,1.,distanceToCenter/radius);
    if (distanceToCenter>radius && (along<=0. || gap>max(2.4*radius,radius+1.3))) discard;
    float hit=along-sqrt(max(0.,radius*radius-gap*gap));
    vec4 clip=ProjMat*vec4(normalize(viewRay)*max(.12,hit),1.);
    gl_FragDepth=clamp(.5+.5*clip.z/clip.w,0.,1.);

    vec3 n=distanceToCenter>.001 ? center/distanceToCenter : Axis;
    vec3 right=normalize(cross(n,abs(n.y)>.99 ? vec3(0,0,1) : vec3(0,1,0)));
    vec3 up=cross(right,n);
    vec2 uv=vec2(dot(ray,right),dot(ray,up))*distanceToCenter/radius;
    float r=length(uv);
    float a=atan(uv.y,uv.x+.000001);
    vec2 radial=vec2(cos(a),sin(a));
    float edge=abs(r-1.);
    float horizon=1.-smoothstep(.975,1.025,r);
    // 按相机投影把世界中的偏折光线映回当前帧，球内外共用同一半径
    vec2 pixel=gl_FragCoord.xy/vec2(textureSize(Sampler0,0));
    vec2 dir=pixel-.5;
    vec3 cameraCenter=mat3(ModelViewMat)*center;
    vec4 centerClip=ProjMat*vec4(cameraCenter,1.);
    if (centerClip.w>.05) dir=pixel-(.5+.5*centerClip.xy/centerClip.w);
    float aspect=ProjMat[1][1]/ProjMat[0][0];
    dir.x*=aspect;
    float influence=1.-smoothstep(1.,2.18,r);
    float swirl=(.56+.29*sin(14.*t-6.*r))*influence+(.48+2.6*t)*horizon;
    float pull=.40*influence/(.72+edge)+.18*horizon;
    vec2 offset=rotate2(dir,swirl)*(1.-pull)-dir;
    offset.x/=aspect;
    vec2 samplePos=clamp(pixel+offset,.001,.999);
    vec3 scene=texture(Sampler0,samplePos).rgb;
    vec3 ice=vec3(.38,.71,1.);
    // 视线速度为正代表靠近，径向速度使用展开位移的时间导数
    float travel=clamp((t-.64)/.32,0.,1.);
    float speed=.32*4.*travel*(1.-travel);
    float headOn=sqrt(1.-speed*speed)/(1.-speed*dot(ray,Axis));
    // 仅对深处发出的光施加引力红移，游戏中的等效半径为演出参数
    float gravity=sqrt(1.-.39*exp(-edge*6.)*bloom);
    vec3 col=vec3(0.);
    if (r<1.025) {
        // 球面边缘的光线越过远端天极，使星云沿视界折返
        float theta=asin(min(r,1.))*1.87;
        vec2 sky=radial*sin(theta)+vec2(.18,-.12)*cos(theta);
        sky=rotate2(sky,4.8*t-2.6*r+.6*sin(9.*r-15.*t));
        col=beyond(sky,t)*(.45+.95*bloom);
        float waves=noise(rotate2(radial,6.*t-r*6.)*4.+vec2(8.*r-5.*t));
        float spiral=pow(.5+.5*sin(4.*a+17.*r-29.*t+waves*3.),4.);
        col+=mix(ice,vec3(.89,.63,.27),waves)*spiral*waves*.62*smoothstep(.05,.72,r);
        col=spectral(col,gravity*headOn)+spectral(scene,headOn)*(.12+.28*r);
        col+=ice*.18*pow(r,5.);
    }

    // 倾斜的尘盘，远侧在球面上方弯成光弧
    vec2 p=rotate2(uv,-.29+.18*sin(7.*t));
    float bend=exp(-p.x*p.x*1.69);
    float farSide=stream(vec2(p.x,(p.y-.77*bend)*4.7),t);
    float nearSide=stream(vec2(p.x,(p.y+.32*bend)*4.7),t);
    float disk=farSide*smoothstep(.0,.1,p.y-.77*bend)
              +nearSide*(1.-smoothstep(-.1,.0,p.y+.32*bend));
    // 切向速度投影到视线，远近两侧都保留横向多普勒项
    float beta=.36*bloom/sqrt(max(1.,r));
    float los=beta*clamp(p.x/max(.9,r),-1.,1.)*.94;
    float doppler=sqrt(1.-beta*beta)/(1.-los);
    col+=spectral(vec3(1.,.87,.74),doppler*gravity*headOn)*disk*2.1;
    float rim=.014/(edge+.008)+.34*exp(-edge*6.);
    col+=spectral(ice,gravity*headOn)*rim*(.57+.56*noise(radial*5.+t*2.));
    col+=vec3(1.,.92,.79)*exp(-edge*160.);
    float arc=bolts(a,gap-radius,t)*smoothstep(0.,.13,t)*(1.-smoothstep(.42,.78,t));
    col+=vec3(.74,.84,1.)*arc;
    float flare=exp(-abs(t-.265)*32.);
    col+=ice*flare*exp(-abs(uv.y)*16.-abs(uv.x)*.5)*2.;

    // 穿越视界后，星点沿视线拉伸，收束到远端的出口
    if (inside>0.) {
        float q=acos(clamp(dot(ray,Axis),-1.,1.));
        float angle=a*23.87324;
        float lane=floor(angle);
        float speed=hash(vec2(lane,9.));
        float trail=fract(q*.64-t*(1.7+speed*3.)+speed*13.);
        float width=clamp(fwidth(angle)*.54,.085,.48);
        float streak=exp(-abs(fract(angle)-.5)/width)*smoothstep(.45,1.,trail)
                    *speed*.085/width*smoothstep(.02,.17,q);
        vec3 tunnel=beyond(radial*q*.55,t)+ice*(streak*1.8+.036/(q+.04));
        col=mix(col,spectral(tunnel,headOn),inside);
        col=mix(col,vec3(.82,.94,1.),smoothstep(.935,1.,t)*inside);
    }
    // 扭曲的边界连续归零，避免硬切和采样到屏幕对边
    float extra=1.-smoothstep(1.08,1.29,gap-radius);
    float coverage=max(influence,1.-smoothstep(1.72,2.38,r));
    float opacity=max(coverage,extra*(1.-bloom));
    opacity=mix(opacity,1.,inside);
    if (opacity<.001) discard;
    col+=scene*(1.-max(horizon,inside));
    fragColor=vec4(col,opacity);
}
