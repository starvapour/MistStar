#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;
uniform sampler2D Sampler5;
uniform sampler2D Sampler6;
uniform sampler2D Sampler7;
uniform sampler2D Sampler8;
uniform vec3 Clock;
uniform float Surge;
uniform vec3 Eye;
in vec3 worldRay;
out vec4 fragColor;

#define t Clock.x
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
float stars(vec3 p,float scale) {
    p*=scale;
    vec3 i=floor(p), d=fract(p)-.5;
    vec2 a=textureLod(Sampler0,(i.xy+vec2(37.,17.)*i.z+.5)/256.,0.).rg;
    d+=vec3(a-.5,fract(a.x*89.)-.5)*.56;
    return exp(-dot(d,d)*240.)*smoothstep(.43,.95,a.y)*(.74+.24*sin(a.x*45.+t));
}
vec3 galaxy(vec3 r) {
    float n=cloud(r*4.+vec3(8.,0.,.008*t));
    float dust=cloud(r*19.+3.*n);
    float haze=glow(r.y+.54*r.x-.58*r.z+n*.49,.19)*n;
    vec3 milk=mix(vec3(.27,.095,.51),vec3(.17,.61,.87),dust)*haze*smoothstep(.22,.74,dust);
    return vec3(.013,.016,.056)+milk+vec3(.83,.91,1.)*(stars(r,54.)+.82*stars(r,112.));
}

// 天朔的火风暴随纬度流动，轮廓以外留出日珥和稀疏辉冠
vec3 giant(vec3 r) {
    vec3 axis=normalize(vec3(-.40,.18,1.));
    float k=dot(axis,r);
    vec3 normal=r-axis*k;
    float q=length(normal);
    float h=q-.76;
    float edge=exp(-abs(h)*7.)*smoothstep(0.,.47,k);
    vec3 sky=vec3(.025,.006,.043)+vec3(.21,.022,.044)*pow(1.-r.y,3.)+stars(r,69.)*.36;
    if (k<.25) return sky;
    vec3 f=normal/max(.001,q);
    float plume=cloud(f*18.+vec3(.061*t,h*16.,-.044*t));
    float flame=h-.022*(plume-.5);
    sky+=vec3(1.,.22,.045)*edge*(.25+1.3*smoothstep(.48,.81,plume-h*1.6));
    sky+=vec3(1.,.55,.13)*glow(flame,.009)*1.3;
    if (flame<0.) {
        vec3 p=normal+axis*sqrt(max(0.,.76*.76-q*q));
        p.xy=spin(-.24)*p.xy;
        p.xz=spin(.016*t)*p.xz;
        float curl=cloud(p*9.+.022*t);
        p.y+=.086*(curl-.5);
        float streak=cloud(p*vec3(7.,71.,8.)+vec3(.061*t,0.,0.));
        float spots=cloud(p*48.+curl*2.-.033*t);
        float heat=.61*streak+.51*spots+.19*curl-.13;
        vec3 core=mix(vec3(.24,.006,.035),vec3(1.,.15,.022),smoothstep(.31,.67,heat));
        core+=vec3(.56,.68,.26)*smoothstep(.63,.86,heat);
        sky=core+vec3(.62,.35,.06)*exp(h*38.);
    }
    return sky;
}

// 从天谷向上，云层在不同高度截住穿过尘埃环的光
vec3 moon(vec3 r) {
    vec3 axis=normalize(vec3(-.14,.57,1.));
    float k=dot(axis,r);
    float d=k-.916;
    vec3 c=mix(vec3(.49,.75,.86),vec3(.024,.078,.24),smoothstep(.03,.78,r.y));
    c+=stars(r,79.)*.83;
    vec3 orbit=r-axis*k;
    orbit.xy=spin(.051*t)*orbit.xy;
    float dust=valueNoise(orbit*93.);
    c+=vec3(1.,.94,.72)*(.27*glow(d,.019)+glow(d,.0026)*(.61+dust)+.42*glow(d-.004,.0007));
    for(int i=0;i<2;i++) {
        vec3 p=r*vec3(5.,16.,5.)+vec3(.016*t,6.,.005*t)*(1.+float(i)*.73);
        float ridge=cloud(p);
        float gap=k+.23*(ridge-.5)+.12*float(i);
        float band=cloud(p*vec3(2.,4.,2.)+ridge);
        float shape=.891-gap+.072*(band-.5);
        vec3 shelf=mix(vec3(.054,.11,.26),vec3(.5,.81,.86),ridge);
        shelf*=.79+.48*band;
        shelf+=vec3(.64,.52,.34)*glow(shape,.024);
        c=mix(c,shelf,smoothstep(-.011,.007,shape));
    }
    return c;
}

// 空间站的三片经轮绕正交轴旋转，以射线与各轮平面的交点确定遮挡
void wheel(vec3 p,vec3 ray,inout float depth,inout vec3 color) {
    float z=-p.z/ray.z;
    if (z<=depth) return;
    vec2 u=p.xy+z*ray.xy;
    float r=length(u);
    float a=atan(u.y,u.x);
    float petal=cos(a*8.);
    float rib=abs(r-.72-.054*petal);
    float rail=abs(r-.58);
    float face=min(rib-.036,min(rail-.016,abs(r-.84)-.012));
    vec2 b=vec2(max(abs(u.x),abs(u.y)),min(abs(u.x),abs(u.y)));
    float tower=max(b.x-1.12,b.y-.031-.057*glow(b.x-.74,.096));
    float arch=max(abs(r-.695)-.14,abs(sin(12.*a))-.095);
    float mask=min(face,min(arch,tower));
    if(mask>0.) return;
    float panel=fract(a*18./3.141593);
    vec3 metal=mix(vec3(.093,.047,.053),vec3(.97,.64,.26),.4+.34*cos(3.*a)+.26*panel);
    metal*=.58+.39*abs(ray.z)+.29*sin(r*137.);
    metal+=vec3(1.,.84,.52)*glow(mask,.005);
    metal+=ice*(glow(rib,.004)*step(.48,panel)+glow(rail,.004)+glow(b.y,.005));
    depth=z;
    color=metal;
}
vec3 station(vec3 r) {
    vec3 sky=galaxy(r);
    vec3 axis=normalize(vec3(-.15,.49,1.));
    if(dot(r,axis)<.79) return sky;
    vec3 right=normalize(cross(axis,vec3(0,1,0)));
    vec2 uv=vec2(dot(r,right),dot(r,cross(right,axis)))*2.23;
    float radius=length(uv);
    uv=spin(.022*t)*uv;
    vec3 p=vec3(uv,0.),ray=vec3(0.,0.,1.);
    p.xz=spin(.7)*p.xz;
    ray.xz=spin(.7)*ray.xz;
    p.yz=spin(.62)*p.yz;
    ray.yz=spin(.62)*ray.yz;
    float depth=-2.;
    float inner=max(abs(uv.y),dot(abs(uv),vec2(.866,.5)));
    if (inner<.205) {
        sky=mix(vec3(1.4,1.29,1.14),vec3(.41,.74,.93),inner*3.);
        depth=sqrt(.057-inner*inner);
    }
    wheel(p,ray,depth,sky);
    wheel(p.yzx,ray.yzx,depth,sky);
    wheel(p.zxy,ray.zxy,depth,sky);
    sky+=mix(ice,vec3(1.,.28,.12),.5+.5*sin(.58*t))*glow(radius,.28)*.65;
    return sky;
}

// 两层扭动的纤维交汇在空洞边界，发亮的信号沿相邻纤维穿行
vec3 web(vec3 r) {
    vec3 c=vec3(.008,.004,.028);
    for(int i=0;i<2;i++) {
        vec3 p=r*(2.8+float(i)*3.9)+vec3(.012*t,2.,.018*t)*float(i+1);
        p+=cloud(p*1.37)*.92;
        float a=valueNoise(p)-.48;
        float b=valueNoise(p+34.)-.51;
        float g=abs(a)+abs(b);
        float thread=glow(a,.013)+.52*glow(b,.008);
        float signal=glow(sin(8.*(a+b)-.74*t),.18);
        vec3 hue=i==0?vec3(.23,.45,1.):vec3(.83,.24,.57);
        c+=hue*(thread*(.29+signal*.48)+.24*glow(a,.09)+.07*glow(b,.21)+.62*glow(g,.047));
        c+=ice*glow(g,.011);
    }
    return c;
}
// 南侧仰角约三十度处为主体中心
vec2 skyPlane(vec3 r) {
    return vec2(r.x,.866*r.y-.5*r.z);
}

vec3 rings(vec3 r) {
    vec2 p=spin(.32)*skyPlane(r);
    vec3 c=galaxy(r);
    float strand=r.y-.39-.22*r.x;
    float helix=.082*sin(17.*r.x+3.*r.z+.035*t);
    c+=ice*glow(abs(strand)-abs(helix),.006)*(.16+.75*pow(abs(cos(68.*r.x)),12.));
    if(dot(r,vec3(0,.5,.866))<.55) return c;
    float d=length(p);
    c+=vec3(.22,.58,.88)*glow(d-.287,.026);
    if(d<.287) {
        vec3 n=vec3(p,sqrt(.287*.287-d*d))/.287;
        float crust=cloud(n*5.+cloud(n*11.)+.009*t);
        float city=valueNoise(floor(n*115.));
        c=mix(vec3(.018,.05,.12),vec3(.37,.67,.81),smoothstep(.34,.71,crust));
        c*=.18+max(0.,dot(n,vec3(-.6,.8,.24)));
        c+=ice*smoothstep(.78,.96,city)*smoothstep(.47,.61,crust);
        c+=vec3(1.,.96,.85)*glow(length(p-vec2(-.122,.11)),.049)*2.3;
    }
    if(d>.287 || p.y<0.) {
        float orbit=length(p*vec2(1.,3.8));
        float band=min(abs(orbit-.42),min(abs(orbit-.57),abs(orbit-.69)));
        float grain=valueNoise(vec3(p*72.,.06*t));
        c+=vec3(1.,.75,.44)*(.42*glow(band,.023)+glow(band,.006)*(grain+.52));
        c+=ice*glow(band-.018,.002);
    }
    return c;
}

// 投影中的花瓣由同色恒星聚成，暗花只在掠过微光时显形
vec3 blooms(vec3 r) {
    vec2 plane=r.xz/(1.+abs(r.y));
    float curl=cloud(r*4.);
    float dust=cloud(r*21.+curl*3.);
    float lane=r.y-.53+.25*r.x-.35*r.z+.62*(curl-.5);
    float bank=glow(lane,.23);
    vec3 c=galaxy(r)*.69+vec3(.14,.037,.19)*curl;
    c+=mix(vec3(.58,.09,.24),vec3(.13,.19,.57),dust)*bank*dust;
    c+=vec3(.83,.51,.25)*glow(lane+.06*(dust-.5),.05)*smoothstep(.46,.73,dust)*.36;
    float grains=valueNoise(r*625.);
    float flecks=pow(grains,6.)*7.+.75*stars(r,182.);
    for(int i=0;i<4;i++) {
        float layer=float(i);
        vec2 grid=spin(.91*layer)*(plane+.048*vec2(curl,dust))*(5.6*exp2(layer*.88));
        vec2 seed=textureLod(Sampler0,(floor(grid)+.5)/256.,0.).rg;
        vec2 u=fract(grid)-.5+.29*(seed-.5);
        float size=.46+.54*fract(seed.x*37.);
        u=spin(seed.y*21.)*u/size;
        u.y*=1.+seed.x*.75;
        float d=length(u);
        if(d>.35) continue;
        float a=atan(u.y,u.x)+d*(seed.y-.5)*3.;
        float n=4.+floor(seed.x*7.);
        float lobe=.5+.5*cos(n*a);
        float shape=d-.07-.23*pow(lobe,.42);
        float heart=d-.035-.124*pow(.5-.5*cos(n*a),.51);
        float veins=.52+.48*cos(4.*n*a+.83*sin(d*40.));
        float filaments=(1.-smoothstep(-.013,.012,shape))*(.28+.52*veins+.19*lobe);
        float petals=filaments+.36*glow(shape,.012)+.54*glow(heart,.016);
        float core=glow(d,.032);
        float family=fract(seed.y*71.);
        vec3 tint=family<.27?vec3(1.,.094,.16):family<.48?vec3(1.,.52,.082):
                  family<.71?vec3(.19,.61,1.):family<.92?vec3(.76,.25,.86):vec3(1.,.96,.79);
        float flicker=.87+.13*sin(t*.35+seed.x*74.);
        float density=smoothstep(.18,.87,.48*bank+.62*dust+.53*seed.y-.21);
        c+=density*flicker*(tint*(petals*(.42+flecks)+glow(d,.167)*.17)+vec3(1.,.9,.72)*core*1.61)
            *(.86-.11*layer)*(1.-smoothstep(.31,.35,d));
    }
    return c;
}

vec3 scope(vec3 r) {
    vec2 p=skyPlane(r);
    float front=dot(r,vec3(0.,.5,.866));
    float d=length(p);
    float angle=atan(p.y,p.x);
    float sparks=valueNoise(vec3(cos(angle)*236.,sin(angle)*236.,d*12.-.15*t));
    vec3 amber=vec3(1.,.43,.112);
    vec3 dusk=vec3(.49,.16,.69);
    vec3 c=galaxy(r)*.64+vec3(.033,.019,.069);
    if(front<.05) return c;
    float shell=.493;
    float rim=d-shell;
    vec3 corona=mix(vec3(1.,.39,.16),vec3(.25,.58,1.),smoothstep(-.24,.24,-p.x));
    float halo=glow(rim,.143)*smoothstep(.05,.31,front);
    c+=corona*(.14+.21*pow(sparks,4.))*halo;
    c+=amber*pow(sparks,10.)*.31*smoothstep(.05,.42,front);
    c+=dusk*glow(p.y+.18+.11*p.x,.127)*.66*smoothstep(.05,.48,front);
    if(rim<0.) {
        vec3 n=vec3(p,sqrt(shell*shell-d*d))/shell;
        n.xy=spin(.063)*n.xy;
        n.yz=spin(.526)*n.yz;
        float lat=n.y;
        float lon=atan(n.z,n.x)+.012*t;
        float u=lon/6.2831853;
        float grain=cloud(n*27.);
        float circuit=valueNoise(vec3(n*154.));
        vec3 metal=mix(vec3(.026,.018,.061),vec3(.145,.112,.214),grain);
        c=metal*(.85+.5*n.z)+corona*.39*pow(1.-sqrt(max(0.,1.-d*d/(shell*shell))),3.);
        float seam=abs(fract(31.*lat)-.5);
        float joint=abs(fract(36.*u+floor(31.*lat)*.27)-.5);
        float panels=glow(seam,.052)+.36*glow(joint,.041);
        c+=vec3(1.,.404,.196)*panels*(.054+pow(circuit,4.)*.68);
        c+=amber*pow(circuit,12.)*smoothstep(.41,.79,grain);
        float mainRing=abs(lat+.138);
        float lower=abs(lat+.593);
        float tick=glow(fract(u*184.)-.5,.086);
        float strip=1.-smoothstep(.016,.021,mainRing);
        float rails=glow(mainRing-.021,.0036)+glow(lower-.015,.0038);
        c+=amber*(.31*glow(mainRing,.081)+.45*glow(lower,.068)+strip*(.43+grain+.34*tick));
        c+=vec3(1.,.73,.36)*rails*1.22;
        c+=amber*(glow(mainRing-.064,.002)+glow(lower-.095,.002))*.38;
        if(lat<-.6) {
            float spoke=glow(fract(u*14.)-.5,.023);
            c+=amber*(glow(sin(81.*lat),.16)*(.22+.77*circuit)+.45*spoke);
        }
        vec2 port=vec2((fract(8.*u+.13)-.5)*.67,lat-.23);
        float lens=length(port*vec2(.87,1.32));
        c+=amber*glow(lens-.105,.004)*.62;
        c+=vec3(.87,.52,.97)*(glow(lens,.041)+.4*glow(lens-.057,.004));
        c+=vec3(1.,.92,.76)*glow(lens,.019)*2.1;
        c+=corona*glow(rim,.003)*1.28;
    }
    float disc=p.y+.322-.125*p.x-.25*p.x*p.x;
    float dust=cloud(vec3(p*vec2(7.,73.),.017*t));
    float flare=glow(disc,.048)*(.38+.67*dust)+.91*glow(disc,.009);
    c+=vec3(.78,.48,1.)*flare*glow(p.x,.52)*smoothstep(.07,.53,front);
    c+=vec3(1.,.64,.31)*glow(p.x-.043,.018)*glow(p.y+.322,.093);
    return c;
}

vec3 attractor(vec3 r) {
    vec2 p=spin(.27)*r.xy;
    // The same violet caustic follows the narrowing aperture through the entire cycle.
    float phase=.5-.5*cos(.31415927*t);
    float width=.19-.082*phase*phase;
    float edge=abs(p.x+.14*r.z)-width*r.z;
    float pulse=sin(36.*p.y-1.1*t)*.008;
    vec3 lens=r;
    lens.x+=sign(p.x+.14*r.z)*width*glow(edge,.14);
    vec3 c=galaxy(normalize(lens));
    c*=smoothstep(-.008,.003,edge+pulse);
    float echo=glow(edge+pulse,.005)+.46*glow(edge-.026-pulse,.008);
    c+=vec3(.78,.68,1.)*echo;
    float arc=sin(24.*p.y+.81*t-3.*log(.02+abs(edge)));
    c+=vec3(.24,.41,.98)*glow(edge,.117)*smoothstep(-.038,.016,edge)*(.32+.61*glow(arc,.19));
    return c;
}

vec3 oldSky(vec3 r) {
    float ridge=cloud(r*6.);
    float cut=r.y-.52+.27*r.x+.13*(ridge-.5)+.031*valueNoise(r*104.);
    vec3 c=galaxy(r)+ice*stars(r,43.);
    vec3 shadow=vec3(.012,.015,.031)*ridge;
    return mix(c,shadow,smoothstep(-.003,.002,cut))+vec3(.54,.71,1.)*(.52*glow(cut,.004)+.18*glow(cut,.049));
}

// 低角度暖光沿环形山照亮一侧坑壁
float craters(vec2 grid) {
    vec2 seed=textureLod(Sampler0,(floor(grid)+.5)/256.,0.).rg;
    vec2 local=fract(grid)-.5+.44*(seed-.5);
    float d=length(local)/(.064+.146*seed.x);
    float light=dot(local,vec2(.8,-.6))/max(.001,length(local));
    return (glow(d-1.,.13)*(.46+.54*light)-glow(d-.72,.25)*(.38+.62*light))*(1.-smoothstep(1.,1.31,d));
}

vec3 refuge(vec3 r) {
    float ripple=cloud(r*3.+.013*t);
    float lace=cloud(r*14.+ripple);
    float wave=16.*r.y+7.*ripple+.76*lace;
    vec3 c=mix(vec3(.94,.35,.13),vec3(.059,.037,.19),smoothstep(.08,.89,r.y));
    c+=(.5+.5*cos(vec3(0.,2.1,4.2)+wave))*(.14+.14*sin(wave*1.8));
    c+=vec3(.45,.17,.31)*glow(sin(wave+.25*lace),.18)*lace+.51*stars(r,54.);
    float forward=dot(r,vec3(0,.5,.866));
    if(forward<.36) return c;
    vec2 p=spin(-.21)*skyPlane(r);
    vec2 u=p-vec2(.24+.024*sin(t*.014),0.);
    float d=length(u);
    float arc=u.y+.13*u.x*u.x;
    float track=smoothstep(.36,.62,forward)*(1.-smoothstep(-.13,-.04,u.x));
    float gravel=cloud(vec3(u*vec2(9.,93.),.51));
    float plume=glow(arc+.046*(gravel-.5),.028+.041*gravel);
    float strand=glow(arc-.043+.009*gravel,.008)+glow(arc+.061+.014*gravel,.018);
    c+=vec3(1.,.56,.27)*track*(plume*(.22+.68*gravel)+strand*.28)*gravel;
    c+=vec3(1.,.82,.47)*track*plume*(stars(r,247.)+stars(r,119.))*1.6;
    float rock=cloud(vec3(u*57.,.31));
    float rim=.182-d+.003*(rock-.5);
    // 断岸由一簇大小各异的岩块组成，靠近破裂面的部分向外脱落
    float tear=u.x+.091-.19*u.y;
    float split=0.;
    float facet=0.;
    if(abs(tear)<.132 && d<.26) {
        vec2 grid=spin(.57)*(u+vec2(.014*(rock-.5),.009*(valueNoise(vec3(u*132.,1.))-.5)))*28.;
        vec2 base=floor(grid);
        float land=8.,gap=8.,nextRock=8.;
        for(int j=-1;j<=1;j++) for(int i=-1;i<=1;i++) {
            vec2 cell=base+vec2(i,j);
            vec2 seed=textureLod(Sampler0,(cell+.5)/256.,0.).rg;
            vec2 origin=cell+.12+.76*seed;
            vec2 at=spin(-.57)*origin/28.;
            float mass=at.x+.091-.19*at.y+.079*(seed.y-.5)
                    +.024*sin(at.y*69.+.36)+.013*sin(at.y*138.);
            vec2 v=origin-grid;
            float dist=dot(v,v);
            if(mass<0.) gap=min(gap,dist);
            else if(dist<land) {
                nextRock=land;
                land=dist;
                facet=seed.x;
            } else nextRock=min(nextRock,dist);
        }
        tear=.022*(gap-land)+.004*(rock-.5);
        split=glow(nextRock-land,.047)*glow(tear,.034);
    }
    if(rim>0. && tear>0.) {
        vec3 n=normalize(vec3(u,sqrt(max(0.,.182*.182-d*d))));
        float relief=cloud(n*7.+2.*rock)+.28*cloud(n*36.)+.12*valueNoise(n*166.);
        vec2 uv=n.xy/(1.+n.z);
        float pits=craters(uv*5.)+.68*craters(spin(.71)*uv*14.)+.41*craters(uv*42.);
        float shade=dot(n,vec3(-.81,.29,.47))+.32*(relief-.67)+.17*pits;
        vec3 surface=mix(vec3(.26,.17,.22),vec3(.95,.79,.59),smoothstep(.39,.96,relief+.26*pits));
        c=vec3(.084,.054,.116)+surface*(.17+.98*smoothstep(-.14,.92,shade));
        c+=vec3(1.,.54,.19)*(.43*glow(rim,.004)*max(0.,shade)+(.31+.67*facet)*glow(tear,.003));
        c+=vec3(.34,.17,.081)*glow(tear,.021)*rock;
        c*=1.-.62*split;
        c+=vec3(.39,.19,.08)*split*facet;
    }
    if(u.x<-.06 && u.x>-.36 && abs(arc)<.16) {
        for(int k=0;k<7;k++) {
            float id=float(k);
            vec2 base=vec2(-.167-.021*id,-.091+.18*fract(.21+id*.618));
            vec2 q=spin(1.73*id+.009*t)*(u-base);
            float size=.019-.0017*id;
            float edge=max(max(abs(q.y+.34*q.x)*1.48,abs(q.x-.22*q.y)),dot(abs(q),vec2(.95,.72)))-size+.004*(rock-.5);
            if(edge<0.) {
                float light=smoothstep(-.004,.003,q.x+.58*q.y);
                c=mix(vec3(.085,.048,.109),vec3(.94,.57,.31),light)*(.5+rock);
                c+=vec3(.85,.47,.21)*glow(edge,.0016);
            }
        }
    }
    // 碎块分层错位，分别计算断面和背光面
    if(u.x<-.028 && abs(arc)<.235) {
        for(int i=0;i<3;i++) {
            float layer=float(i);
            vec2 grid=spin(.45+layer)*(u+.013*(rock-.5))*(19.*exp2(layer*1.41));
            vec2 seed=textureLod(Sampler0,(floor(grid)+.5)/256.,0.).rg;
            vec2 q=spin(seed.x*13.)*(fract(grid)-.5+.36*(seed-.5));
            float size=(.067+.224*seed.y)*(.38+.62*plume);
            float edge=max(abs(q.x+.24*q.y),max(abs(q.y)*1.29,dot(abs(q),vec2(.89,.82))))-size;
            float weight=track*sqrt(plume)*smoothstep(.42,.83,seed.x+.42*plume+.08*layer);
            vec3 face=mix(vec3(.15,.074,.117),vec3(.92,.56,.29),smoothstep(-.08,.09,q.x-q.y));
            face+=vec3(.84,.57,.33)*glow(edge,.033)*smoothstep(-.08,.12,q.x+q.y);
            c=mix(c,face,weight*(1.-smoothstep(-.023,.022,edge)));
        }
    }
    return c;
}

// 第 110、111 章。南侧 42° 上空的蓝星，只余局部弯月。壳本身不发光。
vec3 starlock(vec3 r) {
    vec3 c=galaxy(r);
    float k=dot(r,vec3(0.,.66913061,.74314483));
    if(k<.36) return c;
    vec2 q=vec2(r.x,.74314483*r.y-.66913061*r.z)/k;
    float d=length(q);
    // 双星中另一颗红巨星的锥状遗迹，远侧散开，不与蓝色光球相连。
    if(q.x<-.35 && abs(q.y)<1.20) {
        vec2 v=spin(.32)*(q+vec2(.47,-.01));
        float w=max(.001,-v.x);
        float gas=cloud(vec3(v*4.,t*.003));
        float veil=v.y+.23*w+.098*(gas-.45);
        float cone=glow(veil,.012+.25*w)*smoothstep(.015,.27,w)*(1.-smoothstep(.66,1.45,w));
        float fil=cloud(vec3(v*vec2(8.,35.),gas+.002*t));
        c+=mix(vec3(.27,.07,.11),vec3(.86,.37,.19),gas)*cone*(.20+1.4*fil*fil);
    }
    if(d>.85) return c;
    vec2 axis=q/max(d,.00001);
    float star=d-.44;
    float clot=cloud(vec3(q*20.,.018*t));
    float mantle=length(q+vec2(.19,-.066))-.455+.015*(clot-.5);
    float edge=star+.0027*(clot-.5);
    float exposed=smoothstep(-.080,.060,length(.44*axis+vec2(.19,-.066))-.455);
    float rim=glow(star,.012);
    float haze=1.-smoothstep(.03,.38,star);
    vec3 blue=vec3(.10,.41,1.);
    float flare=cloud(vec3(axis*6.,.058*t))+valueNoise(vec3(axis*57.,star*16.-.083*t))*.31;
    c+=blue*(.074+.89*exposed)*(1.6*glow(star,.053)+.68*glow(star,.21))*haze*(.36+flare);
    c+=vec3(.4,.78,1.)*exposed*(rim*.82+glow(star-.012*(flare-.48),.0025)*1.16);
    if(edge>.10) return c;
    float depth=sqrt(max(0.,.44*.44-d*d));
    vec3 n=vec3(q,depth)/.44;
    vec3 u=n*7.0+vec3(.026*t,.016*t,-.033*t);
    float churn=cloud(u);
    float eddies=valueNoise(5.8*u+3.45*churn);
    float convection=cloud(u*18.+churn*4.+eddies*2.);
    float heat=.12+churn*.44+eddies*.28+.43*convection;
    vec3 face=mix(vec3(.055,.21,.68),vec3(.60,.89,1.),smoothstep(.44,.93,heat));
    face+=vec3(.44,.71,1.)*rim+vec3(.04,.12,.22)*glow(mantle,.01);
    vec3 shadow=vec3(.0008,.0014,.0032);
    float arc=1.-smoothstep(-.0015,.0015,edge);
    // 壳仅遮蔽星面，背光从扇形缺口透出，暗处不叠加星点。
    vec3 light=mix(shadow,face,smoothstep(-.0016,.0016,mantle));
    return mix(c,light,arc);
}

// 第 1497、1499、1504 章。北侧 46° 的剖视窗口，外侧高轨碎片、低层壳体与向下分叉的晶状支撑。
vec3 blackMountainSection(vec3 r,vec3 old) {
    float k=dot(r,vec3(0.,.7193398,-.69465837));
    if(k<.58 || r.y<.26)return old;
    vec2 q=vec2(r.x,.69465837*r.y+.7193398*r.z)/k;
    float x=q.x;
    float drift=6.2831853*fract(t/48.);
    float swell=sin(drift);
    float frost=cloud(vec3(q*12.,7.2));
    float vein=valueNoise(vec3(q*67.,2.9));
    float grain=valueNoise(vec3(q*295.,1.2));
    float fleck=.065*(frost-.5)+.019*(vein-.5)+.006*(grain-.5);
    // Ragged advancing margins of the same dark shell. Distant edges taper into the old sky.
    float bend=.058*x+.047*sin(5.3*x)+.018*sin(11.2*x+.9);
    float span=.398-.454*x*x+.064*sin(8.3*x+1.9)+.074*(frost-.47);
    float seam=abs(q.y+bend+fleck)-span+fleck;
    // The outer shell absorbs the glow over a wide band, with dust trailing into the shadow.
    float margin=seam+.104*(frost-.5)+.033*(vein-.5);
    float cut=(1.-smoothstep(-.29,.195,margin))*smoothstep(.26,.46,r.y)*smoothstep(.58,.82,k);
    if(cut<=0.)return old;
    float density=cloud(vec3(x*6.4,q.y*9.,4.2));
    float basin=.041-.174*x*x+.034*sin(5.8*x-.38)+.025*sin(14.9*x+.8);
    float surface=basin+.119*(density-.53)+.031*(vein-.5)+.013*(grain-.5);
    float altitude=q.y-surface;
    vec3 iceBlue=vec3(.35,.69,1.);
    float flow=cloud(vec3(q*vec2(8.,12.)+.31*swell,3.1+.28*cos(drift)));
    float tide=cloud(vec3(q*vec2(19.,12.)+flow*1.3,1.9+.38*sin(2.*drift)));
    float rays=glow(x-.014+.083*sin(7.*q.y),.155)+.46*glow(x+.39+.053*sin(8.*q.y),.076);
    vec3 sky=galaxy(r)*.81;
    sky+=vec3(.075,.19,.41)*glow(altitude-.135,.25)*(.46+1.19*flow);
    sky+=iceBlue*(.068+.19*rays+.11*tide)*glow(altitude-.16,.146);
    // Broken upper orbit. Detached shards have independent slopes, clipped corners and shadowed facets.
    float belt=q.y-.216+.159*x*x-.047*sin(6.*x+.33);
    float orbit=belt+.024*(flow-.5);
    for(int j=0;j<3;j++){
        float row=float(j);
        float count=4.4+row*(5.1+row*3.9);
        float u=x*count+.32*row;
        float bucket=floor(u+.5);
        for(int m=-1;m<=1;m++){
            float tag=bucket+float(m);
            vec2 seed=textureLod(Sampler0,(vec2(32.5+tag,19.5+row*63.))/256.,0.).rg;
            vec2 aux=textureLod(Sampler0,(vec2(131.5+tag,63.5+row*45.))/256.,0.).rg;
            float jolt=seed.x-.5;
            float height=(.53+row*.55)*(aux.y-.5)+.053*sin(4.*tag+row);
            vec2 pos=vec2(u-tag-.57*jolt,orbit*count-height);
            if(j==0 && tag==0.)pos=vec2(u,(q.y-.222+.17*x*x)*count);
            float tilt=1.35*(aux.x-.5)+.08*x+.027*sin(drift+tag);
            pos=spin(tilt)*pos;
            vec2 size=vec2(.15+.33*seed.y,.048+.17*aux.y);
            if(j==0 && tag==0.)size=vec2(.372,.145);
            pos.y+=.23*pos.x*pos.x+.052*(vein-.5);
            vec2 a=pos/size;
            float wedge=max(abs(a.x+.25*a.y)*.86,max(abs(.38*a.x+.91*a.y),abs(.68*a.x-.64*a.y)))-1.;
            float chip=wedge+.21*(grain-.5)+.4*(frost-.5);
            if(chip>.52)continue;
            float shade=smoothstep(-.98,.87,-a.y+.54*a.x+1.1*(vein-.5));
            float glint=(.09+.91*shade)*glow(chip,.143);
            vec3 stone=mix(vec3(.009,.015,.041),vec3(.066,.134,.21),shade*(.32+.52*grain));
            stone+=vec3(.31,.53,.68)*glint*(.21+.71*vein);
            stone+=iceBlue*glow(a.y-.44*a.x+.09,.076)*.067;
            sky=mix(sky,stone,1.-smoothstep(-.058,.048,chip));
            sky+=iceBlue*.092*glint;
        }
    }
    // Cold plasma behind the translucent fibre network. The photosphere has no drawn outline.
    float g=q.y+.303+.135*x*x+.10*(tide-.46)+.058*(flow-.55)+.017*(vein-.5);
    float heat=1.-smoothstep(-.093,.083,g);
    vec3 plasma=vec3(.021,.074,.156)+iceBlue*(.043+.35*tide+.21*flow)*glow(g,.218);
    plasma+=vec3(.39,.72,.98)*heat*(.39+.63*tide+.27*grain);
    plasma+=vec3(.049,.26,.55)*glow(g+.028,.051)*(.22+.85*flow);
    plasma+=iceBlue*rays*.16*glow(g-.089,.162);
    float roots=0.,inner=0.,shine=0.,haze=0.;
    float depth=max(0.,basin-q.y);
    for(int i=-5;i<=5;i++){
        float tag=float(i);
        float seed=fract(41.42*sin(14.35*tag+.53));
        float turn=cos(36.2*tag+.42);
        float start=.174*tag+.065*(seed-.44);
        float w=.013+.014*seed;
        float branch=.041+.056*abs(turn);
        float reach=max(0.,depth-branch);
        float path=start+.29*turn*depth+.011*sin(19.*depth+tag*1.4)+.048*depth*sin(11.*depth+2.6*tag);
        float lane=x-path;
        if(abs(lane)>.47)continue;
        float width=w*(1.-.62*smoothstep(.015,.279,depth))+.057*glow(depth,.049+.027*seed);
        float shard=abs(lane+.13*width)-width;
        float cap=1.-smoothstep(.126+.11*seed,.32+.04*turn,depth);
        roots=max(roots,(1.-smoothstep(-.0019,.0019,shard))*cap);
        shine=max(shine,cap*(glow(shard,.0016)+.57*glow(lane+.5*width,.0019)));
        inner=max(inner,cap*glow(lane-.41*width,.0028));
        haze=max(haze,glow(shard,.015)*cap);
        for(int j=-1;j<=1;j+=2){
            float s=float(j);
            float section=lane+s*(.20+.35*seed+.11*s*turn)*reach+.059*reach*sin(tag*.81+24.*depth);
            float rad=w*(.66-.43*smoothstep(0.,.27,reach));
            float ray=abs(section)-rad;
            float leaf=abs(abs(section)-max(0.,reach-.043)*(.27+.15*turn))-.27*rad;
            float first=smoothstep(.0,.028,reach);
            float joint=smoothstep(.038,.081,reach);
            roots=max(roots,first*(1.-smoothstep(-.0017,.002,ray)));
            shine=max(shine,first*.91*glow(ray,.0015)+joint*.68*glow(leaf,.0013));
            inner=max(inner,first*glow(section-.39*rad,.0014));
            haze=max(haze,first*glow(ray,.008)+joint*.55*glow(leaf,.004));
        }
    }
    float cool=1.-.76*heat;
    vec3 support=mix(vec3(.037,.12,.227),vec3(.22,.51,.78),.5*flow+.34*inner+.16*grain);
    plasma=mix(plasma,support,roots*.69*cool);
    plasma+=vec3(.42,.78,1.)*cool*(.71*shine+.25*inner+.22*haze)*(.48+.66*tide);
    // Carbon crust breaks up where it meets the roots. Backlight escapes through separated cracks only.
    float shoulder=abs(x+.025+.022*sin(q.y*14.)+.031*(frost-.5));
    float cleft=glow(shoulder,.068)+.72*glow(x-.406+.19*q.y,.047)+.61*glow(x+.43-.31*q.y,.037);
    float lower=basin-.020-.052*(density-.47)-.043*(frost-.56)-.042*(vein-.54)-.014*(grain-.5);
    lower+=.057*cleft-.064*roots*glow(altitude,.049);
    float underside=q.y-lower;
    float upper=altitude+.069*cleft-.028;
    float shell=min(-upper,underside);
    float rim=glow(underside,.009)*(.18+.82*tide);
    float side=smoothstep(-.088,.026,altitude+.13*(frost-.5));
    vec3 rock=mix(vec3(.005,.011,.029),vec3(.085,.151,.226),(.29+.7*grain)*(.34+.55*vein)*(1.-.53*side));
    rock+=iceBlue*(.082*glow(upper,.008)*frost+.23*rim);
    rock+=vec3(.086,.21,.37)*glow(underside,.027)*(.13+.86*roots);
    vec3 view=mix(plasma,sky,smoothstep(-.027,.064,altitude));
    view=mix(view,rock,smoothstep(-.006,.005,shell));
    view+=iceBlue*(.29*cleft+.078)*glow(altitude+.02,.075)*(.39+.63*flow);
    view+=iceBlue*cleft*glow(altitude,.13)*(.45+.71*grain)*(.29+.59*tide);
    float penumbra=smoothstep(-.31,.085,margin+.103*(flow-.5));
    float plume=glow(altitude-.045,.30)*(.16+.84*tide)*(.21+.79*frost);
    vec3 hazeLight=vec3(.036,.11,.26)*plume;
    vec3 shadow=old*(1.-.63*cut)+hazeLight*cut;
    return mix(shadow,view,cut*(1.-.91*penumbra));
}

// 奇树。两次被动观测的光轴均为正南上仰 38 度。方向判断与 PulsarTree.spot 共用。
vec3 pulseRay(vec3 r) {
    return vec3(r.x,.788010754*r.y-.615661475*r.z,.615661475*r.y+.788010754*r.z);
}
float rootDensity(vec3 p) {
    // Longitude-free vein fields. Grooves branch off a few broad ridges, wrapping across both limbs.
    vec3 seed=vec3(8.7,1.3,4.5);
    vec3 q=4.73*p;
    q+=.66*vec3(cloud(q+.27),cloud(q+seed),valueNoise(q*1.35+9.12));
    float mainRoot=valueNoise(q)-.504;
    float branch=valueNoise(q*2.18+seed)-.51;
    float fine=valueNoise(q*4.69+seed.zyx)-.5;
    float gate=1.-smoothstep(.05,.25,abs(mainRoot));
    return max(glow(mainRoot,.054),max(gate*.99*glow(branch,.068),gate*.72*glow(fine,.046)));
}
vec3 pulsarAdult(vec3 r) {
    vec3 b=pulseRay(r);
    vec2 p=b.xy;
    float d=length(p);
    float cycle=fract(t/6.);
    float phase=6.2831853*cycle;
    float bright=.5+.5*cos(phase);
    float pulse=bright*bright;
    float dust=cloud(r*5.21+vec3(0.,.46,.34));
    float grain=valueNoise(r*147.);
    vec3 back=mix(vec3(.009,.017,.058),vec3(.096,.033,.101),dust*dust);
    back+=vec3(.45,.68,.87)*(stars(r,62.)+.54*stars(r,141.));
    // Irregular channels of hot metal bound by the surrounding magnetic field.
    vec3 cage=vec3(r.x*2.,r.y,r.z);
    float field=cloud(cage*2.6+vec3(.014*t,8.,.27));
    float river=r.y-.74+.24*sin(3.51*r.x+3.76*r.z)+.32*(field-.5);
    float edge=glow(river,.013)+.32*glow(river-.052*field,.009);
    back+=vec3(1.,.41,.13)*(.38*edge*(.51+grain)+.14*glow(river,.094))*(.34+.66*dust);
    if(b.z<.08)return back;
    vec2 axis=vec2(.40674,.913545);
    float along=dot(p,axis);
    float side=p.x*axis.y-p.y*axis.x;
    float beamSide=side-.109*sin(phase)*along;
    float width=.016+.065*abs(along);
    vec3 cyan=vec3(.29,.71,1.);
    vec3 beam=cyan*(.12+1.32*pulse)*glow(beamSide,width)*(.71+.29*grain)
            +vec3(.65,.85,1.)*(.11+.88*pulse)*glow(beamSide,width*.18);
    back+=beam*smoothstep(.23,.37,abs(along))*(1.-smoothstep(.47,1.,d));
    float halo=glow(d-.335,.018);
    back+=cyan*(halo*.61+glow(d-.335,.079)*.31)*(.66+.55*pulse);
    // 16 km radius viewed at 48 km, with up to .52 km of dark material above the smooth sphere.
    if(d>.347)return back;
    vec3 n=vec3(p*3.,sqrt(max(0.,1.-dot(p,p)*9.)));
    n=normalize(n);
    n.xy=spin(.419)*n.xy;
    n.xz=spin(phase)*n.xz;
    float ridges=rootDensity(n);
    float rad=.333333+.01083*ridges;
    float rim=1.-smoothstep(rad-.0013,rad+.0013,d);
    float grainStar=cloud(n*17.);
    float day=.53+.47*dot(n,vec3(-.45,.72,.33));
    float scorch=pow(1.-clamp(n.z*n.z+n.x*n.x,0.,1.),5.);
    float pole=(.24+1.15*pulse)*scorch;
    vec3 crust=mix(vec3(.15,.29,.52),vec3(.82,.99,1.),day*.67+.33*grainStar);
    crust*=.87+.08*pulse+.09*grain;
    crust+=vec3(.31,.5,.77)*pole;
    float thread=smoothstep(.14,.56,ridges);
    vec3 black=mix(vec3(.06,.095,.158),vec3(.006,.008,.021),ridges);
    vec3 root=mix(crust,black,thread);
    root+=vec3(.36,.55,.74)*glow(ridges-.24,.045)*(.3+day)*.57;
    root+=cyan*glow(d-rad,.0026)*.60;
    return mix(back,root,rim);
}

vec3 pulsarView(vec3 r) {
    vec3 image=pulsarAdult(r);
    if(Clock.z<=.933333)return image;
    float fog=cloud(r*6.+vec3(.04*t));
    vec3 cover=mix(vec3(.061,.023,.068),vec3(1.,.42,.12),fog*fog);
    bool entering=int(Clock.y)!=11;
    float show=entering?smoothstep(.966667,1.,Clock.z):1.-smoothstep(.933333,.966667,Clock.z);
    return mix(cover,image,show);
}

// 星斑体。暗色来自光球表面群体截光，零之后只剩明亮的光球。
int spotMask(int digit) {
    // Five three-bit rows, read from the top. Each occupied cell is an aggregate of smaller spots.
    if(digit==9) return (7<<12)|(5<<9)|(7<<6)|(1<<3)|7;
    if(digit==8) return (7<<12)|(5<<9)|(7<<6)|(5<<3)|7;
    if(digit==7) return (7<<12)|(1<<9)|(2<<6)|(2<<3)|2;
    if(digit==6) return (7<<12)|(4<<9)|(7<<6)|(5<<3)|7;
    if(digit==5) return (7<<12)|(4<<9)|(7<<6)|(1<<3)|7;
    if(digit==4) return (5<<12)|(5<<9)|(7<<6)|(1<<3)|1;
    if(digit==3) return (7<<12)|(1<<9)|(7<<6)|(1<<3)|7;
    if(digit==2) return (7<<12)|(1<<9)|(7<<6)|(4<<3)|7;
    if(digit==1) return (2<<12)|(6<<9)|(2<<6)|(2<<3)|7;
    return (7<<12)|(5<<9)|(5<<6)|(5<<3)|7;
}
float spotAbsorption(vec2 q, float age) {
    if(age>=21. || abs(q.x)>.036 || abs(q.y)>.054)return 0.;
    // Resolve the last ten numerals. They share a position on the star in the tracking telescope.
    vec2 uv=q/.018;
    vec2 cell=floor(uv+.5);
    if(abs(cell.x)>1. || abs(cell.y)>2.)return 0.;
    int bit=int(3.*(cell.y+2.)+1.-cell.x);
    int digit=9-int(min(9.,floor(age*.5)));
    float occupied=float((spotMask(digit)>>bit)&1);
    if(digit<9 && age<20.) {
        float last=float((spotMask(digit+1)>>bit)&1);
        occupied=mix(last,occupied,smoothstep(0.,.11,fract(age*.5)));
    }
    float noise=cloud(vec3(uv*4.,age*.08));
    vec2 delta=uv-cell;
    delta+=.071*vec2(sin(cell.x*7.+cell.y*8.),cos(cell.x*9.-cell.y*3.));
    float penumbra=length(delta*vec2(.97,1.04))+.31*(noise-.47);
    float fine=valueNoise(vec3(uv*18.,.53*age));
    float colony=(.70*(1.-smoothstep(.29,.47,penumbra))+.30*(1.-smoothstep(.39,.59,penumbra)))
                  *(.81+.19*smoothstep(.03,.71,fine));
    return colony*occupied*smoothstep(0.,.34,age)*(1.-smoothstep(20.,21.,age+.32*(noise-.5)));
}
vec3 stellarCountdown(vec3 r) {
    // Axis at yaw 30, elevation 31. Use angular coordinates to keep the spots fixed in zoom.
    vec3 axis=vec3(-.42858365,.51503807,.74232866);
    vec2 q=vec2(dot(r,vec3(-.8660254,0.,-.5)),dot(r,vec3(.25751904,.85716730,-.44603606)));
    float k=dot(r,axis),d=length(q);
    vec3 background=vec3(.012,.009,.043)+vec3(.13,.053,.089)*cloud(3.7*r)*.42;
    background+=vec3(.74,.81,.96)*(stars(r,65.)+.86*stars(r,125.));
    if(k<.28)return background;
    const float size=.27563736; // 16-degree solar radius
    vec2 uv=q/size;
    vec2 ray=uv/max(.003,length(uv));
    float off=d-size;
    vec3 radial=vec3(ray*9.,off*3.7-.041*t);
    float stream=cloud(radial);
    float trace=valueNoise(radial*4.2);
    vec3 corona=vec3(1.,.49,.18)*(.84*glow(off,.022)+.49*glow(off,.069));
    corona+=vec3(1.,.25,.07)*(.59*stream+.39*trace)*glow(off,.051+.093*stream);
    float knot=glow(off-.037-.011*sin(12.*ray.y),.003);
    corona+=vec3(.93,.25,.064)*knot*smoothstep(.58,.83,stream)*.65;
    vec3 outer=background+corona;
    if(off>.002)return outer;
    float facing=sqrt(max(0.,1.-dot(uv,uv)));
    vec3 n=vec3(uv,facing);
    vec3 flow=n*6.8;
    float belt=cloud(flow+vec3(.025*t,-.037*t,.02*t));
    float conv=cloud(flow*4.6+belt*1.93+.023*t);
    float cells=valueNoise(flow*20.+conv*2.+.068*t);
    float threads=glow(conv-.61,.046)*(.29+.71*cells);
    vec3 star=mix(vec3(1.,.48,.10),vec3(1.,.96,.64),clamp(.15+.77*belt+.47*conv-.23*cells,0.,1.));
    star+=vec3(.015,.074,.14)*threads;
    star*=.75+.25*facing;
    star+=vec3(.25,.13,.03)*glow(off,.005);
    float coverage=spotAbsorption(q,mod(t,24.));
    vec3 colour=mix(star,vec3(.035,.011,.029),min(1.,coverage*1.13));
    return mix(colour,outer,smoothstep(-.0009,.0015,off));
}

// The cyan broken arcs show the instrument reading, separate from the shaded body
vec3 quietFlyby(vec3 r) {
    const vec3 home=vec3(-.45315389,.42261826,.78488557);
    const vec3 east=vec3(-.86602540,0.,-.5);
    const vec3 north=vec3(.21130913,.90630779,-.36599815);
    vec3 sky=galaxy(r)*vec3(.67,.86,.95);
    float toward=dot(r,home);
    if(toward>.90) {
        vec2 q=vec2(dot(r,east),dot(r,north));
        float dist=length(q),radius=.22495105;
        float edge=dist-radius;
        vec3 air=vec3(.12,.46,.55);
        sky+=air*(.58*glow(edge,.0045)+.18*glow(edge,.017));
        if(edge<.0014) {
            vec2 area=q/radius;
            vec3 norm=vec3(area,sqrt(max(0.,1.-dot(area,area))));
            vec3 terrain=norm;
            terrain.xz=spin(-.005*t)*terrain.xz;
            float body=cloud(terrain*4.2+vec3(6.,.8,4.1));
            float ridges=cloud(terrain*14.+body*5.);
            float relief=body+.19*(ridges-.48);
            float shelf=smoothstep(.465,.52,relief);
            vec3 ocean=mix(vec3(.036,.088,.18),vec3(.14,.48,.51),shelf);
            vec3 land=mix(vec3(.84,.62,.39),vec3(.27,.44,.37),smoothstep(.50,.57,relief));
            vec3 surface=mix(ocean,land,smoothstep(.511,.524,relief));
            vec3 deck=terrain;
            deck.xy=spin(.22+.05*body)*deck.xy;
            float clouds=cloud(deck*vec3(8.,17.,7.)+vec3(.009*t,.9,1.3));
            float bands=cloud(deck*vec3(13.,28.,12.)+clouds*2.7);
            float cover=smoothstep(.49,.68,clouds*.81+.27*bands);
            vec3 sun=normalize(vec3(-.81,.65,.1));
            float lit=dot(norm,sun);
            surface=mix(surface,vec3(.89,.92,.86),cover*.85);
            surface*=.125+.92*smoothstep(-.08,.84,lit);
            surface+=vec3(.008,.015,.056);
            float city=pow(smoothstep(.56,.82,valueNoise(terrain*92.)),3.)*glow(relief-.538,.026);
            surface+=vec3(1.,.54,.24)*city*(1.-cover)*(1.-smoothstep(-.3,.04,lit));
            surface+=air*pow(1.-norm.z,3.)*(.32+.7*max(0.,lit));
            sky=mix(surface,sky,smoothstep(-.0009,.0013,edge));
        }
    }
    float pass=mod(t,20.);
    float x=(pass-10.)*.155;
    vec3 pole=vec3(-.35966990,.69465837,.62296654);
    vec3 axis=normalize(pole+east*x);
    if(dot(r,axis)<.994)return sky;
    vec3 up=vec3(.34732918,.71933980,-.60159180);
    vec3 along=normalize(east-pole*x);
    vec2 q=vec2(dot(r,along),dot(r,up));
    float d=length(q);
    float alpha=smoothstep(.44,2.1,pass)*(1.-smoothstep(17.9,19.56,pass));
    float size=.015*inversesqrt(1.+x*x);
    vec2 block=spin(.43-.046*pass)*q/size;
    float shape=length(block*vec2(.80,1.15));
    float noise=cloud(vec3(block*2.9,3.7+.048*pass));
    float edge=shape-.87-.19*noise-.042*cos(block.x*7.);
    if(edge<.12) {
        vec3 n=normalize(vec3(block.x*.68,block.y*1.23,sqrt(max(.005,1.-shape*shape))));
        float sun=dot(n,normalize(vec3(-.31,.81,.56)));
        float pattern=cloud(n*8.1+vec3(.2,1.,7.));
        float cleft=glow(noise+.19*pattern-.605,.028);
        vec3 surface=mix(vec3(.25,.11,.285),vec3(.79,.55,.49),pattern);
        surface=mix(surface,vec3(.93,.66,.34),cleft*.86);
        surface*=.40+.68*smoothstep(-.24,.86,sun);
        surface+=vec3(.17,.23,.26)*glow(edge,.078);
        sky=mix(sky,surface,alpha*(1.-smoothstep(-.07,.08,edge)));
    }
    float breadth=.040+.002*sin(pass*2.4);
    float band=glow(d-breadth,.0019)*smoothstep(.012,.025,abs(q.y));
    float inner=glow(d-.032,.0012)*smoothstep(.023,.027,abs(q.x));
    float marks=glow(d-.051,.0016)*(1.-smoothstep(.001,.003,abs(q.y)));
    vec3 ink=vec3(.27,.78,.76);
    return mix(sky,ink,alpha*min(.92,.78*band+.62*inner+.88*marks));
}


// 旧天朔第 890 章。光从巨孔之外的生物光雾透入，孔位、材色与行进路线为回放推演。
// 四层有符号距离场。Sampler1 与其它天穹图集同用最近邻，局部重建连续距离和法线。
vec4 canopyField(vec2 point,int band) {
    vec2 q=clamp(vec2(511.5,127.5)-point*vec2(64.,32.),vec2(0.),vec2(1022.99,254.99));
    ivec2 a=ivec2(q)+ivec2(0,band*256);
    vec2 f=fract(q);
    vec4 low=mix(texelFetch(Sampler1,a,0),texelFetch(Sampler1,a+ivec2(1,0),0),f.x);
    vec4 high=mix(texelFetch(Sampler1,a+ivec2(0,1),0),texelFetch(Sampler1,a+ivec2(1,1),0),f.x);
    vec4 field=mix(low,high,f.y);
    float v=field.x*2.-1.;
    field.x=.28*v/max(.018,1.-abs(v));
    field.zw=(field.zw-.5)*2.040816;
    return field;
}

// 孔缘截面是圆滑的弧面，从细薄冠须向内渐厚。负值表示孔隙。
float canopyRadius2(float d) {
    return .16*(1.-exp(-3.125*max(d,0.)))+.5*min(d,0.);
}
vec3 canopyTissue(vec4 field,vec3 p,vec2 skew,vec3 ray,float plane,float travel,float footprint) {
    float dist=max(.0,field.x);
    float frond=field.y;
    vec2 grad=field.zw;
    vec3 n=normalize(vec3(-grad*.5*exp(-3.125*dist),2.*p.z+.5*dot(grad,skew)*exp(-3.125*dist))+.00001);
    vec3 q=vec3(p.xy,p.z+plane);
    float fold=valueNoise(q*vec3(2.6,2.6,3.6));
    float grain=valueNoise(q*vec3(10.8,10.8,6.1)+fold*1.7);
    float thread=valueNoise(q*vec3(32.,32.,11.)+grain);
    float fine=1.-smoothstep(.007,.029,footprint);
    float warp=dist+.069*(fold-.5)+.025*(grain-.5)+.008*(thread-.5)*fine;
    float ring=warp*44.+3.9*fold+.66*grain+.4*p.z;
    float ridge=sin(ring);
    float veins=glow(ridge+.21,.19)*(.40+.60*grain);
    float flutes=sin(3.*ring+fold*4.+thread*.96);
    float fineLine=(.5+.5*flutes)*fine;
    float capillary=glow(flutes+.09,.21)*fine*(.32+.68*thread);
    float grainlet=valueNoise(q*vec3(81.,81.,49.)+2.4*thread);
    float closeUp=1.-smoothstep(.002,.009,footprint);
    float throat=1.-smoothstep(.13,.53,warp);
    float warm=glow(warp-.083,.120)*(1.-frond);
    // 龙骨、内渠、孔唇、垂叶与冠缘取自五种原色。斜光在孔壁和向内翻卷处有不同散射。
    vec3 keel=vec3(.11,.101,.22);
    vec3 canal=mix(keel,vec3(.53,.20,.265),.19+.62*fold+.17*grain);
    vec3 lip=mix(canal,vec3(.96,.55,.299),warm*.94);
    vec3 green=mix(vec3(.031,.157,.196),vec3(.224,.639,.547),.26+.44*fold+.30*grain);
    green=mix(green,vec3(.50,.785,.623),.48*glow(warp-.028,.13));
    vec3 color=mix(green,lip,max(throat,.69)*(1.-frond));
    vec3 light=normalize(vec3(-.53,.75,-.46));
    n=normalize(n+vec3(grad,0.)*(ridge*.23+flutes*.052*fine)+vec3(.105,.14,.02)*(grain-.5));
    float direct=max(.0,dot(n,light));
    float side=max(.0,dot(n,vec3(.51,-.42,.75)));
    float rim=pow(max(.0,1.-abs(dot(n,ray))),3.);
    float glint=max(.0,dot(reflect(ray,n),light));
    vec3 sun=vec3(.98,.95,.77)*direct+vec3(.165,.46,.62)*side;
    color*=vec3(.235,.268,.365)+sun*(.66+.36*fold);
    color*=.71+.18*grain+.16*fold+.13*ridge+.12*fineLine;
    color+=mix(vec3(.39,.18,.174),vec3(.067,.39,.354),frond)*(.3+.45*direct)*veins;
    color*=1.+.18*(grainlet-.5)*closeUp;
    color+=mix(vec3(.285,.118,.103),vec3(.112,.334,.267),frond)*capillary*(.25+.45*direct);
    color+=vec3(.89,.85,.65)*pow(glint,20.)*(.058+.18*grain);
    color+=vec3(.55,.92,.955)*rim*(.059+.21*fold);
    color+=vec3(.68,.32,.134)*warm*(.19+.43*side);
    float transmitted=glow(warp,.074)*(.37+.55*fold+.35*grain);
    color+=mix(vec3(.43,.165,.097),vec3(.077,.349,.238),frond)*transmitted;
    float depth=exp(-.091*travel);
    return mix(vec3(.024,.086,.135),color,depth);
}

// 在每个孔层的短区间内，解弧形厚度与视线的交点。按切线覆盖率抗锯齿，保留孔后层次。
vec4 canopyLayer(vec3 origin,vec3 ray,int band,float plane,float limit,float pixel) {
    vec2 skew=band==0?vec2(.0):(band==1?vec2(.33,.1):vec2(-.35,-.1));
    float dz=plane-origin.z;
    float inv=1./max(.00001,abs(ray.z));
    float h=ray.z>=0.?dz:-dz;
    float near=max(.0,(h-.401)*inv);
    float far=min(limit,(h+.401)*inv);
    vec2 direction=ray.xy-skew*ray.z;
    vec2 entry=origin.xy+skew*dz;
    // 贴着孔面回望时，纵向厚度不再约束掠射线。另取冠须包围盒的出射距离。
    vec2 exitXY=(vec2(6.55,3.91)-sign(direction)*entry)/max(abs(direction),vec2(.00001));
    far=min(far,min(exitXY.x,exitXY.y));
    if(far<=near) return vec4(.0);
    vec2 mid=entry+direction*(.5*(near+far));
    float span=length(direction)*(far-near);
    if(any(greaterThan(abs(mid),vec2(6.5,3.9)+span*.5))) return vec4(.0);
    if(canopyField(mid,band).x < -.06-span*.74) return vec4(.0);
    float samples=min(4.+span*5.,36.);
    float stride=(far-near)/samples;
    vec2 start=entry+direction*near;
    float front=ray.z*near-dz;
    float prior=canopyRadius2(canopyField(start,band).x)-front*front;
    float hit=.0,coverage=.0;
    for(int i=0;i<36;i++) {
        if(float(i)>=samples) break;
        float offset=min(float(i+1)*stride,far-near);
        float interval=offset-float(i)*stride;
        float curve=max(interval*interval*ray.z*ray.z,1.e-7);
        float z=front+offset*ray.z;
        float after=canopyRadius2(canopyField(start+direction*offset,band).x)-z*z;
        float slope=after-prior+curve;
        float apex=clamp(.5*slope/curve,.0,1.);
        float peak=prior+apex*(slope-curve*apex);
        float aa=max(.00027,(near+offset)*pixel*.46);
        if(peak > -aa) {
            float value=smoothstep(-aa,aa,peak);
            if(value>coverage) {
                float u=peak<=.0?apex:clamp(-2.*prior/max(.000001,slope+sqrt(max(.0,slope*slope+4.*curve*prior))),.0,1.);
                hit=near+offset+interval*(u-1.);
                coverage=value;
            }
            if(coverage>=.999) break;
        }
        prior=after;
    }
    if(coverage<=.0) return vec4(.0);
    // 薄冠须在腔体交界处渐并入内壁，避免平直的截断缝。
    coverage*=1.-smoothstep(limit-.34,limit,hit);
    vec2 xy=entry+direction*hit;
    vec4 data=canopyField(xy,band);
    vec3 p=vec3(xy,ray.z*hit-dz);
    return vec4(canopyTissue(data,p,skew,ray,plane,hit,pixel*hit),coverage);
}

vec3 canopyLining(vec2 normal,float z,float travel,float footprint) {
    float phi=atan(normal.y,normal.x);
    vec3 p=vec3(normal*4.3,z*.68);
    float swell=valueNoise(p);
    float grain=valueNoise(p*3.1+1.52*swell);
    float cords=phi*27.+3.7*swell+1.9*grain+1.17*z;
    float inner=sin(cords);
    float flute=sin(2.*cords+.71*z+3.3*grain);
    float detail=valueNoise(p*8.8+grain);
    float fine=1.-smoothstep(.006,.029,footprint);
    float flick=valueNoise(p*vec3(20.,20.,8.)+detail*2.);
    float thread=sin(5.*cords+2.*detail+.79*flick)*fine;
    float grain2=valueNoise(p*vec3(48.,48.,23.)+1.6*flick);
    float silk=glow(sin(cords*2.+4.*detail+2.6*flick),.13)*fine;
    float branches=glow(detail+.22*grain2-.588,.036)*fine;
    float cuff=min(min(abs(z-5.3),abs(z-8.3)),min(abs(z-.3),abs(z-13.3)));
    float reflected=glow(cuff-.55,1.22);
    float vein=glow(inner-.21,.14)*(.38+.62*grain);
    vec3 base=mix(vec3(.069,.042,.114),vec3(.261,.103,.179),.7*swell+.3*grain);
    base=mix(base,vec3(.056,.335,.346),reflected*(.36+.47*swell));
    base*=.69+.23*inner+.14*flute+.06*thread+.32*detail;
    base+=vec3(.15,.34,.28)*vein*(.26+.68*reflected);
    base+=vec3(.312,.149,.117)*glow(inner+.62,.25)*reflected*grain;
    base*=1.+(.20*(grain2-.5)+.15*(flick-.5))*fine;
    base+=vec3(.099,.219,.177)*silk*(.27+.65*reflected);
    base+=vec3(.14,.231,.212)*branches*(.44+.48*flute)*(.58+.35*reflected);
    return base*(.72+.33*reflected-.23*normal.y)*(.89-.32*smoothstep(1.,9.,travel));
}

// 保留原有 720 刻镜头与三段加速。
vec3 canopyPassage(vec3 r) {
    float sec=mod(t,36.);
    float z=-10.+.35*sec+7.15*smoothstep(0.,11.,sec)
            +4.85*smoothstep(17.,22.,sec)+3.65*smoothstep(28.,33.,sec);
    float first=clamp(z-.3,0.,5.);
    float last=clamp(z-5.3,0.,8.);
    vec2 eye=vec2(.33,.10)*first-vec2(.35,.10)*last;
    vec3 ray=vec3(r.x,.76604444*r.y-.64278761*r.z,.64278761*r.y+.76604444*r.z);
    float pixel=max(.00002,max(length(dFdx(ray)),length(dFdy(ray))));
    float haze=cloud(r*4.7+vec3(.051*t,-.27,.088*t));
    float pupil=glow(ray.x+.32,.38)*glow(ray.y+.11,.31)*max(ray.z,0.);
    vec3 deep=vec3(.012,.022,.063)+haze*vec3(.027,.096,.133);
    vec3 outside=deep+(haze*.61+.24)*pupil*vec3(.28,.82,.90);
    float veil=smoothstep(0.,1.6,sec)*(1.-smoothstep(32.,35.,sec));
    vec2 a=ray.xy/vec2(5.62,2.48);
    vec2 b=eye/vec2(5.62,2.48);
    float aa=dot(a,a),ab=dot(a,b);
    float wall=(sqrt(max(0.,ab*ab+aa*(1.-dot(b,b))))-ab)/max(aa,1.e-8);
    float pos=z+wall*ray.z;
    bool inner=aa>1.e-7 && pos>.26 && pos<13.34;
    float limit=inner?wall+.13:36.;
    vec3 color=vec3(.0);
    float open=1.;
    for(int i=0;i<4;i++) {
        int band=ray.z>=0.?i:3-i;
        float plane=band==0?.3:band==1?5.3:band==2?8.3:13.3;
        vec4 hit=canopyLayer(vec3(eye,z),ray,band,plane,limit,pixel);
        color+=open*hit.a*hit.rgb;
        open*=1.-hit.a;
        if(open<.002) break;
    }
    if(open>.001) {
        outside+=vec3(.25,.73,.87)*stars(r+vec3(.009,-.003,.002)*sec,27.);
        if(inner) {
            float cover=smoothstep(.26,.48,pos)*(1.-smoothstep(13.12,13.34,pos));
            outside=mix(outside,canopyLining(b+a*wall,pos,wall,pixel*wall),cover);
        }
        color+=open*outside;
    }
    return mix(deep,color,veil);
}

// 同一段源孢信息的两种读法。光学底图始终是白丝，“色”按本地回放叠加。
// 开始于两支卷曲的丝束，接近中央时合流，不赋予操作者固定躯体。
vec3 sporePalette(vec3 r) {
    vec3 view=vec3(r.x,.76604444*r.y-.64278761*r.z,.64278761*r.y+.76604444*r.z);
    float now=mod(t,64.);
    float fog=valueNoise(r*4.+vec3(.014*t,.022*t,0.));
    vec3 sky=vec3(.013,.021,.060)+vec3(.033,.047,.103)*fog;
    float rain=stars(r+vec3(.004,.011,.001)*t,44.);
    sky+=vec3(.72,.78,.90)*rain;
    if(view.z<.43) return sky;
    vec2 q=view.xy/view.z;
    float outer=1.-smoothstep(.84,1.75,length(q));
    if(outer<=0.) return sky;
    float cycle=now*.09817477;
    float west=step(q.x,0.);
    vec2 pivot=mix(vec2(.40,.095),vec2(-.406,-.03),west);
    vec2 h=q-pivot;
    h.x*=mix(1.,-1.,west);
    h.y*=1.22;
    float d=length(h);
    float curl=4.1*exp(-4.3*d)+.18*sin(cycle*3.+3.7*west);
    vec2 bend=spin(curl)*h;
    vec2 knot=vec2(bend.x,.55*bend.y);
    float offset=abs(q.x);
    float veil=1.-smoothstep(.24,.40,d);
    float winding=valueNoise(vec3(knot*14.,.25*t+4.6*west));
    float strand=valueNoise(vec3(knot*vec2(75.,25.),.37*t+3.*west)+winding*.83);
    float core=glow(d,.085);
    float seed=glow(d-.111,.047);
    float bundle=(.53*core+.34*seed+.39*glow(bend.y,.038))*(.45+.88*winding+.46*strand);
    float threads=glow(bend.y+.041*(winding-.5)+.019,.007)+.56*glow(bend.y-.041-.031*strand,.005);
    float whirl=(bundle+threads*.49)*veil;
    // 大尺度的非对称 S 形包络。向下漂落的雪丝与两股被引导的主丝分开。
    float flow=q.y-.152*atan(4.2*q.x)+.13*q.x+.034*sin(q.x*8.+cycle*2.);
    float crest=smoothstep(.09,.5,offset);
    float stream=valueNoise(vec3(offset*7.+t*.24,flow*18.,2.5+smoothstep(-.17,.17,-q.x)));
    float wave=flow+.082*sin(13.*q.x+1.5*stream+cycle*2.)*crest+.021*(stream-.5);
    float sheath=glow(flow,.071+.044*crest);
    float silk=glow(wave,.013)+.72*glow(flow-.042+.041*stream,.007)+.41*glow(wave+.046,.007);
    float hand=glow(flow+.013,.24)*(.16+.22*stream);
    float fold=valueNoise(vec3(offset*14.+t*.35,flow*72.+3.*stream,.09*t));
    float fall=valueNoise(vec3(q.x*123.+.67*q.y,q.y*38.+t*2.7,2.*fog));
    float haze=glow(flow,.40)*(.08+.18*stream);
    float wind=(hand+.54*silk+.47*sheath)*(.25+1.04*fold)*(.97-.51*crest);
    float deposit=whirl+wind;
    vec3 dust=vec3(.83,.92,1.)*(haze*.56+glow(fall-.926,.022)*(.16+.54*sheath));
    vec3 ink=vec3(.82,.91,1.)*(.91*deposit/(1.+.48*max(0.,deposit-.53)));
    float chroma=smoothstep(.15,.75,-cos(t*.26179939));
    if(chroma>0.) {
        vec3 plain=ink;
        // 假彩和不同笔划同时标识信息特征，目标不靠色觉区分。
        float merge=1.-smoothstep(.03,.20,offset);
        float age=.72+.17*sin(cycle*4.-offset*7.)+.09*fold;
        vec3 band=mix(vec3(.14,1.,.84),vec3(1.,.46,.17),west);
        vec3 combined=mix(band,vec3(.85,.48,1.),merge);
        ink*=mix(vec3(1.),combined,age);
        vec2 seam=abs((q-pivot)*vec2(1.,1.12));
        float mark=mix(seam.x+seam.y,max(seam.x,seam.y)*1.29,west);
        float lines=glow(mark-.139,.0052)*(1.-smoothstep(.016,.061,min(seam.x,seam.y)));
        vec2 hub=abs(q);
        float keep=1.-smoothstep(.027,.076,min(hub.x,hub.y));
        float pair=glow(length(hub)-.099,.0033)*keep;
        float tracer=glow(wave+.105,.0026)*(1.-smoothstep(.18,.65,offset));
        ink=mix(ink,vec3(.01,.036,.081),.74*glow(mark-.139,.013));
        ink+=band*lines*.93+vec3(.79,.57,1.)*pair+.52*combined*tracer;
        ink=mix(plain,ink,chroma);
    }
    return sky+outer*(dust+ink);
}

// A collapsed dimension. The web is latent until the passing ship catches it.
// Sampler2 contains continuous optical paths, not animation frames.
vec4 laneWeave(vec2 uv) {
    vec2 texel=clamp(uv*1024.-.5,vec2(.0),vec2(1022.99));
    ivec2 corner=ivec2(floor(texel));
    vec2 f=fract(texel);
    vec4 a=mix(texelFetch(Sampler2,corner,0),texelFetch(Sampler2,corner+ivec2(1,0),0),f.x);
    vec4 b=mix(texelFetch(Sampler2,corner+ivec2(0,1),0),texelFetch(Sampler2,corner+ivec2(1,1),0),f.x);
    return mix(a,b,f.y);
}

// Each family of streaks narrows and slows down as it enters the opened domain.
vec3 laneRuns(vec2 p,float phase,float pixel,float period) {
    vec2 cell=floor(p);
    vec2 h=textureLod(Sampler0,(mod(cell,vec2(period,256.))+.5)/256.,0.).rg;
    vec2 offset=fract(p)-(.17+.66*h);
    float rad=.011+.038*h.y;
    float w=sqrt(rad*rad+pixel*pixel);
    float core=glow(offset.y,w)*rad/w;
    float train=glow(offset.x,.022+.085*h.x)*smoothstep(-.17,-.025,offset.x)*(1.-smoothstep(.032,.17,offset.x));
    float head=glow(offset.x-.015,.009)*core;
    float envelope=smoothstep(.12,.9,h.x)*(.64+.32*cos(6.2831853*(h.y+phase)));
    vec2 seam=abs(fract(p)-.5);
    envelope*=1.-smoothstep(.42,.50,max(seam.x,seam.y));
    vec3 tint=mix(vec3(.53,.45,1.),vec3(.36,.86,1.),h.y);
    return (tint*train*(core+.08*glow(offset.y,.14))+vec3(.77,.95,1.)*.32*head)*envelope;
}

vec3 fastLane(vec3 ray) {
    vec3 axis=vec3(ray.x,.71933980*ray.y-.69465837*ray.z,.69465837*ray.y+.71933980*ray.z);
    vec3 c=galaxy(ray)*vec3(.66,.72,.89);
    vec2 p=vec2(-axis.x,axis.y)/max(.20,axis.z);
    float pixel=clamp(.60*max(fwidth(p.x),fwidth(p.y)),.00012,.012);
    if(axis.z<.21)return c;
    float sec=mod(t,24.);
    float phase=sec/24.;
    float turn=phase*6.2831853;
    float unroll=smoothstep(5.92,6.68,sec)*(1.-smoothstep(11.44,13.48,sec));
    float launch=max(0.,sec-13.72);
    float ship=-.043+.012*(sec-6.64)-.229*max(0.,6.52-sec)+.037*launch*launch;
    float flight=1.-smoothstep(5.80,6.68,sec)+smoothstep(13.72,16.85,sec);
    float vis=smoothstep(.21,.54,axis.z);
    float shipVis=vis*smoothstep(.0,.81,sec)*(1.-smoothstep(21.,23.95,sec));
    float d=p.y-.128*p.x+.035*p.x*p.x;
    float fold=unroll*exp(-8.8*p.x*p.x);
    float curb=.003+.147*fold;
    float x=p.x/(1.+.77*fold);
    vec3 lilac=vec3(.44,.26,.96),aqua=vec3(.18,.90,1.),copper=vec3(1.,.45,.12);
    float haze=cloud(vec3(.88*x,5.*d,31.48));
    vec3 veil=mix(lilac,aqua,.53+.44*sin(1.37*p.x+2.*haze));
    c+=vis*veil*glow(d,.110+.38*curb)*(.042+.31*haze+.36*stars(ray,83.));
    // The two sides of the roadway shear out of the same single line.
    float rail=abs(d)-curb;
    float spread=.00125+.00084*abs(x);
    float width=sqrt(spread*spread+pixel*pixel);
    float wave=pow(.5+.5*cos(18.*x-9.*turn),4.);
    float edge=glow(rail,width)*spread/width;
    float wake=glow(rail,.012)*(.16+.12*wave)+glow(rail,.041)*.068;
    float surge=.5+.5*cos(47.*x-14.*turn);
    c+=vis*veil*(edge*(.51+.31*wave)+wake)*(.95-.43*fold);
    c+=vis*ice*glow(d,.0018+pixel*.42)*(.22+.51*surge)*(1.-.93*fold);
    float lane=d/(1.+1.61*fold);
    if(abs(lane)<.52) {
        float dust=1.-smoothstep(.08,.52,abs(lane));
        vec3 runs=laneRuns(vec2(x*3.3-32.*phase,lane*26.),phase*4.,pixel*26.,32.);
        runs+=laneRuns(vec2(2.05*x-13.*phase,lane*46.+.46),phase*2.,pixel*46.,13.)*.57;
        c+=runs*dust*(.82-.4*fold)*vis;
        // Faint, curved guides comb outwards along the moving light.
        float arc=abs(lane)-.021-.009*sin(8.*x-5.*turn);
        float bridge=glow(arc,.0017+pixel*.32)+.67*glow(arc-.017-.012*cos(7.*x+turn),.0016+pixel*.32);
        c+=veil*vis*(.08+.17*wave)*bridge*(1.-.82*fold);
    }
    vec2 q=vec2(p.x-ship,d);
    float jet=exp(-max(.0,-q.x-.048)*6.4)*(1.-smoothstep(-.05,-.039,q.x));
    float curl=.0022*sin(76.*q.x-45.*turn);
    float tail=glow(q.y+curl,.0043+.011*min(1.,abs(q.x)))+.16*glow(q.y,.021);
    c+=shipVis*flight*jet*(.8+.17*sin(q.x*57.-39.*turn))*copper*tail;
    c+=shipVis*flight*jet*vec3(.62,.84,1.)*glow(abs(q.y)-.021-.63*curl,.0024)*.71;

    // Smoothly stretch a translucent continuous weave out of the flight path.
    if(unroll>.001 && abs(p.x)<.52 && abs(d)<.56){
        float height=.011+.375*unroll;
        vec2 b=vec2(p.x/(.123+.318*sqrt(unroll)),(d+.036*p.x*unroll)/height);
        float r=length(b);
        if(r<1.18) {
            float shift=.047*sin(turn*4.8+.65);
            b=spin(shift+.053*sin(6.*turn-5.*r)) * b;
            b*=1.+.026*sin(7.*r-8.*turn)+.018*cos(5.*b.x+4.*b.y-5.*turn);
            b.y+=.033*sin(4.*b.x+3.*turn)*sin(4.*b.y);
            float shell=1.-smoothstep(.96,1.14,r);
            vec4 net=laneWeave(.5+.5*vec2(b.x,-b.y));
            float a=atan(b.y,b.x+.000001);
            float flow=pow(.5+.5*cos(3.*a+10.*r-11.*turn),4.);
            float echo=pow(.5+.5*sin(24.*r+8.*turn+sin(2.*a)),5.);
            float knot=pow(.5+.5*cos(7.*a+9.*turn-8.*r),6.);
            float gleam=.11+.79*flow+.24*echo+.28*knot;
            vec3 threads=mix(vec3(.69,.29,1.),vec3(.22,.43,1.),.50+.45*sin(a*2.+3.*turn));
            vec3 tissue=net.r*vec3(.13,.94,.87)+net.b*threads+net.g*vec3(.46,.65,.77)*gleam;
            float coat=smoothstep(.01,.51,unroll)*shell;
            c*=1.-.82*net.a*coat;
            c+=tissue*coat*(.94+.24*gleam);
            // A halo follows the boundary but never fills the central passage.
            c+=mix(lilac,aqua,.47+.48*sin(2.*a+turn))*coat*
                (.126*glow(r-.63,.20)+.19*net.g+.09*echo*glow(r-.61,.25));
        }
    }
    // Swept copper hull and twin drives. No ignition while it is held in the fold.
    if(abs(q.x)<.145 && abs(q.y)<.089) {
        float u=(q.x+.053)/.122;
        float h=abs(q.y);
        float keel=.003+.012*pow(max(.0,1.-u),.58)+.002*sin(3.14*u);
        float hull=max(max(-q.x-.048+.21*h,q.x-.069+.38*h),h-keel);
        float fin=max(abs(q.x+.007+.91*h)-.013+.13*h,h-.031);
        float nacelle=length(vec2((q.x+.032)*.25,h-.020))-.0056;
        float outline=min(min(fin,hull),nacelle);
        float mask=1.-smoothstep(-pixel,pixel,outline);
        float flank=clamp(q.y/max(.003,keel),-1.,1.);
        vec3 bronze=mix(vec3(.16,.055,.084),vec3(.96,.47,.18),.56+.41*flank);
        vec3 metal=mix(vec3(.075,.097,.17),vec3(.42,.62,.73),.54+.43*flank);
        vec3 surface=mix(metal,bronze,1.-smoothstep(-pixel,pixel,hull));
        float vent=glow(q.x+.026,.010)*glow(h-.009,.0032);
        surface=mix(surface,vec3(.026,.048,.099),.78*vent);
        surface+=ice*.27*vent*(.58+.42*cos(860.*q.x));
        surface+=vec3(.42,.42,.35)*glow(h-keel*.67,.0018);
        float canopy=length(vec2((q.x-.018)*.27,q.y-.002));
        surface=mix(surface,vec3(.032,.135,.25),1.-smoothstep(.0034,.0056,canopy));
        surface+=ice*.78*glow(q.x-.026,.008)*glow(q.y-.004,.0027);
        surface+=vec3(1.,.79,.48)*glow(canopy-.005,.0012)*.37;
        surface+=copper*.42*glow(h-.020,.0022);
        c=mix(c,surface,mask*shipVis);
        c+=shipVis*copper*(.24+.26*flight)*glow(outline,.0036);
        c+=shipVis*flight*vec3(1.,.86,.49)*glow(q.x+.053,.009)*glow(h-.020,.004);
    }
    return c;
}

// Chapters 752–755. Orthographic ray intersections with the six hinged sectors of a spindle.
vec3 spindleMaterial(vec2 uv) {
    vec2 st=vec2(640.,0.)+clamp(uv,0.,1.)*vec2(382.98,766.98);
    ivec2 a=ivec2(st);
    vec2 w=fract(st);
    vec3 low=mix(texelFetch(Sampler3,a,0).rgb,texelFetch(Sampler3,a+ivec2(1,0),0).rgb,w.x);
    vec3 high=mix(texelFetch(Sampler3,a+ivec2(0,1),0).rgb,texelFetch(Sampler3,a+ivec2(1,1),0).rgb,w.x);
    return mix(low,high,w.y);
}

// Ray origin and direction use the axial coordinate as z. Roots on both sides are
// relevant since the petals expose their inner linings as they rotate away.
void spindleShell(vec3 o,vec3 d,mat3 frame,float h,float sector,inout float z,
                  inout vec3 normal,inout vec3 surface) {
    const float R=.081;
    const float curve=.34;
    float bend=curve*R*R/(h*h);
    float taper=(1.+curve)*R*R/h;
    float a=dot(d.xy,d.xy)-bend*d.z*d.z;
    float b=dot(o.xy,d.xy)+(.5*taper-bend*o.z)*d.z;
    float c=dot(o.xy,o.xy)-R*R+(taper-bend*o.z)*o.z;
    float disc=b*b-a*c;
    if(disc<0.) return;
    float v=-b-(b>=0.?1.:-1.)*sqrt(disc);
    vec2 roots=vec2(v/(abs(a)<1.e-8?1.e-8:a),c/(abs(v)<1.e-8?1.e-8:v));
    for(int j=0;j<2;j++) {
        float k=roots[j];
        if(k<=z || abs(k)>.53) continue;
        vec3 f=o+d*k;
        if(f.z<0. || f.z>h || (sector>0. && abs(f.y)>.57735027*f.x)) continue;
        z=k;
        vec3 n=normalize(vec3(f.xy,.5*taper-bend*f.z));
        normal=frame*n;
        float angle=atan(f.y,f.x+1.e-8);
        float across=sector>0.?angle*1.9098593:fract(angle*.95492966+.5)*2.-1.;
        surface=vec3(.5+.5*across,f.z/h,sector);
    }
}

vec3 spindleAt(vec3 sky,vec2 p,float open,float hot,float seconds) {
    const float R=.081;
    const float H=.263;
    const vec3 sun=vec3(1.,.424,.102);
    const vec3 honey=vec3(1.,.775,.39);
    float crack=smoothstep(2.9,4.55,seconds);
    float reach=smoothstep(.02,.91,open);
    float angle=1.36135682*open;
    float co=cos(angle),si=sin(angle);
    float pitch=.286+.309*open;
    float cp=cos(pitch),sp=sin(pitch);
    vec3 ro=vec3(p.x,p.y*cp,-p.y*sp), rd=vec3(0.,sp,cp);
    mat3 lower=mat3(vec3(1,0,0),vec3(0,0,1),vec3(0,-1,0));
    vec3 n=vec3(0.,0.,1.);
    vec3 f=vec3(0.);
    float z=-1.;
    spindleShell(transpose(lower)*ro,transpose(lower)*rd,lower,.277,-1.,z,n,f);
    float lowerY=clamp(-p.y/(.277*cp),0.,1.);
    float lowerR=R*sqrt(max(0.,(1.-lowerY)*(1.-.34*lowerY)));
    float field=length(vec2(max(0.,abs(p.x)-lowerR),p.y+lowerY*.277*cp));
    vec2 xz=vec2(cos(.232),sin(.232));
    float flicker=0.;
    for(int i=0;i<6;i++) {
        vec3 radial=vec3(xz.x,0.,xz.y);
        vec3 axis=vec3(si*xz.x,co,si*xz.y);
        vec3 edge=vec3(co*xz.x,-si,co*xz.y);
        vec3 pivot=R*radial;
        mat3 frame=mat3(edge,vec3(-xz.y,0.,xz.x),axis);
        vec3 ray=transpose(frame)*(ro-pivot)+vec3(R,0.,0.);
        spindleShell(ray,transpose(frame)*rd,frame,H,float(i)+1.,z,n,f);
        vec3 tip=pivot+H*axis-R*edge;
        vec2 base=vec2(pivot.x,-sp*pivot.z);
        vec2 tail=vec2(tip.x,cp*tip.y-sp*tip.z);
        vec2 along=tail-base;
        float w=clamp(dot(along,p-base)/max(.0001,dot(along,along)),0.,1.);
        float offset=length(p-base-w*along);
        field=min(field,max(0.,offset-.029*(1.-w*w)));
        flicker+=glow(length(p-tail),.011)*(.45+.55*open);
        xz=mat2(.5,.8660254,-.8660254,.5)*xz;
    }
    float plasma=cloud(vec3(p*29.,.47*seconds));
    float whorl=valueNoise(vec3(p*84.+plasma*3.,seconds*.98));
    float fire=(.47+.64*plasma+.25*whorl)*hot;
    sky+=sun*fire*(.16*glow(field,.05)+.27*glow(field,.014));
    sky+=honey*.25*fire*flicker;
    vec3 result=sky;
    if(z>-.9) {
        bool inner=dot(n,rd)<0.;
        if(inner)n=-n;
        bool lid=f.z>0.;
        float up=f.y;
        float across=abs(2.*f.x-1.);
        float bevel=smoothstep(.92,1.,across);
        float seam=glow(1.-across,.024);
        float collar=glow(up-.041,.013)+.54*glow(up-.079,.007);
        vec3 ore=spindleMaterial(f.xy);
        vec3 light=normalize(vec3(-.56,.76,.39));
        float diffuse=.27+.66*max(0.,dot(n,light))+.14*max(0.,dot(n,rd));
        vec3 metal=mix(vec3(.84,.84,.86),vec3(.46,.246,.157),smoothstep(.29,.7,ore.r));
        if(inner)metal=mix(vec3(.24,.128,.085),vec3(.67,.43,.27),ore.g);
        vec3 spec=vec3(1.,.91,.78)*pow(max(0.,dot(n,normalize(light+rd))),36.);
        float fresnel=pow(clamp(1.-dot(n,rd),0.,1.),2.);
        metal=metal*(.5+.81*ore.g)*diffuse*(1.-.48*bevel)+.55*spec;
        metal+=vec3(.23,.38,.62)*fresnel+vec3(.24,.14,.055)*collar;
        float line=(lid?crack:0.)*seam*(1.-smoothstep(.98,1.,up))*(.25+.75*hot);
        float bright=.26*ore.b+.38*fresnel+.25*bevel+.09*collar+.37*line;
        float flare=fire*(.35+.22*ore.g+.17*plasma+bright);
        vec3 molten=mix(vec3(.72,.168,.034),vec3(1.,.81,.47),clamp(.26*whorl+.32*ore.g+bright,0.,1.));
        result=mix(metal,molten,clamp(flare,0.,.91));
        result+=fire*(sun*(.08+.16*whorl)+honey*(bright*.81+.35*ore.b));
        result+=honey*line*(.3+.44*hot);
        if(inner)result+=sun*(.1+.32*hot)*open*glow(up,.41);
    }
    // Luminous filament rises only after the seams have separated.
    float tip=.255*reach;
    float pulse=sin(11.*seconds);
    float y=clamp(p.y,0.,tip);
    float bend=.0042*pulse*y*y*15.;
    float dist=length(vec2(p.x-bend,p.y-y));
    float vis=smoothstep(.005,.055,open)*step(z,y*sp/cp+.004);
    float width=.0038+.0027*(1.-y/.255)+.011*glow(y,.021);
    float point=length(vec2(p.x-bend,p.y-tip));
    vec3 core=vec3(1.,.92,.69);
    result=mix(result,core,vis*(1.-smoothstep(width-.001,width+.0015,dist)));
    result+=vis*(.54+.46*hot)*(core*.91*glow(dist,width)+sun*.55*glow(dist,.022)+honey*.83*glow(point,.015));
    result+=reach*(.54+.46*hot)*honey*(.4*glow(point,.035)+.48*glow(p.y-tip,.0017)*glow(p.x-bend,.063));
    if(reach>0. && p.y>.034) {
        // Point-like mechanical motes lift away from the trembling tip on separate curved paths.
        vec3 spray=vec3(0.);
        for(int i=0;i<21;i++) {
            float j=float(i);
            float u=fract(j*.618034+seconds*(.18+.018*sin(j)));
            vec2 d=vec2((.056+.19*fract(.71*j))*sin(2.39*j)*u,
                        .057*sin(3.14159*u)+(.07*sin(4.26*j)-.091)*u*u);
            d.x+=.012*sin(8.*u+j)*u;
            float fall=length(p-vec2(0.,tip)-d);
            float energy=sin(3.14159*u);
            spray+=mix(honey,core,fract(j*.43))*energy*(.97*glow(fall,.00136)+.11*glow(fall,.0058));
        }
        result+=spray*smoothstep(.7,1.,reach)*hot;
    }
    return result;
}

vec3 spindleBloom(vec3 r) {
    vec3 v=vec3(r.x,.76604444*r.y-.64278761*r.z,.64278761*r.y+.76604444*r.z);
    float seconds=mod(t,16.);
    float now=mod(t,64.);
    float haze=cloud(r*4.5+vec3(.004*now,.0,8.));
    float dust=cloud(r*17.+haze*2.);
    float streak=glow(r.y-.21+.26*haze-.09*r.x,.15)*(.36+.72*dust);
    vec3 sky=vec3(.012,.017,.052)+haze*vec3(.03,.064,.136);
    sky+=vec3(.72,.83,.99)*(.66*stars(r,78.)+.41*stars(r,118.)+.23*stars(r,210.));
    sky+=vec3(.26,.084,.044)*streak;
    sky+=vec3(.112,.082,.18)*glow(r.y-.94+.17*dust,.13)*haze;
    if(v.z<.49) return sky;
    vec2 p=v.xy/v.z;
    float open=smoothstep(4.,7.,seconds);
    float hot=(.93+.045*sin(3.14*seconds))*(1.-.93*smoothstep(10.5,12.5,seconds));
    float fade=smoothstep(.0,.7,seconds)*(1.-smoothstep(13.5,15.4,seconds));
    float d=length(p*vec2(.90,1.12));
    sky+=vec3(.28,.086,.027)*glow(d,.38)*(.18+hot*.82)*fade;
    // Eleven distant closed units, descending to either side.
    if(abs(p.x)>.352 && abs(p.x)<1.14) {
        vec2 grid=vec2((abs(p.x)-.352)/.258,(p.y+.30)/.48);
        vec2 index=floor(grid);
        if(index.x<3. && index.y>=0. && index.y<2. && !(p.x<0. && index.x>1. && index.y>0.)) {
            float k=index.x+index.y*3.+step(0.,p.x)*6.;
            float angle=k*5.7;
            vec2 center=vec2(.49+.126*sin(angle),.47+.18*cos(angle)-.017*(seconds-7.));
            vec2 delta=(fract(grid)-center)*vec2(.258,.48);
            float span=.094+.029*sin(1.34+angle);
            vec2 q=delta/span;
            float y=clamp(abs(q.y)/.36,0.,1.);
            float radius=.107*sqrt((1.-y)*(1.-.34*y));
            float dist=length(vec2(max(0.,abs(q.x)-radius),max(0.,abs(q.y)-.36)));
            float visibility=1.-smoothstep(.046,.071,length(delta));
            float rib=clamp(q.x/max(.008,radius),-1.,1.);
            float band=.36+.45*glow(rib+.49,.39)+.24*glow(y,.17);
            vec3 shadow=mix(vec3(.51,.235,.102),vec3(1.,.85,.47),band);
            vec3 halo=vec3(1.,.39,.09)*(.18*glow(dist,.24)+.34*glow(dist,.068));
            sky+=mix(halo,shadow+.32*halo,1.-smoothstep(.0,.022,dist))*fade*visibility;
        }
    }
    float inside=1.-smoothstep(.36,.465,length(p));
    if(inside>0.)sky=mix(sky,spindleAt(sky,p,open,hot,seconds),inside*fade);
    return sky;
}

uniform float Menu;
// Fourth dream, chapters 858 and 860. The view travels. The sleepers never open or move.
vec2 dreamUV(vec3 v) {
    vec3 oct=v/max(1.e-6,abs(v.x)+abs(v.y)+abs(v.z));
    if(oct.z<0.)oct.xy=(1.-abs(oct.yx))*sign(oct.xy+vec2(1.e-7));
    return clamp(.5+.5*oct.xy,.001,.999);
}
vec4 dreamSample(vec2 uv) {
    vec2 ij=uv*512.-.5;
    ivec2 a=ivec2(floor(ij));
    vec2 f=fract(ij);
    vec4 lo=mix(texelFetch(Sampler4,a,0),texelFetch(Sampler4,a+ivec2(1,0),0),f.x);
    vec4 hi=mix(texelFetch(Sampler4,a+ivec2(0,1),0),texelFetch(Sampler4,a+ivec2(1,1),0),f.x);
    return mix(lo,hi,f.y);
}

vec3 dreamBody(vec3 back,vec2 p,mat3 basis,float pool,float scale,float clarity,float exposure) {
    float impact=dot(p,p);
    if(impact>1.32) return back;
    vec3 eye=basis[2];
    vec3 foot=basis*vec3(p,0.);
    float z=sqrt(max(0.,1.30-impact));
    float edge=1.;
    vec3 nearest=foot;
    for(int i=0;i<21;i++){
        vec3 hit=foot+z*eye;
        float radius=(60.+150.*dreamSample(dreamUV(hit)).a)/173.5;
        float gap=length(hit)-radius;
        if(gap<edge){edge=gap;nearest=hit;}
        if(gap<.0015 || z<-.52)break;
        z-=max(gap*.76,.008);
    }
    if(edge>.08)return back;
    vec4 tile=dreamSample(dreamUV(nearest));
    vec3 n=normalize(tile.rgb*2.-1.);
    vec3 s=normalize(nearest);
    vec3 up=basis[1],across=basis[0];
    // Fine ridges in the continuous shell. The projected lines follow the same surface at every camera angle.
    vec2 lens=vec2((s.z-.14)*1.96,(s.y+.057)*3.18);
    lens.y+=.18*lens.x-.21*lens.x*lens.x;
    float bezel=length(lens);
    float gate=smoothstep(.42,.76,abs(s.x));
    float shell=glow(bezel-.92,.075)*gate;
    n=normalize(n+.23*shell*vec3(0.,lens.y,lens.x));
    float nearSide=clamp(dot(n,eye),0.,1.);
    float grazing=1.-nearSide;
    vec3 key=normalize(vec3(-.13,.76,.44));
    vec3 cold=normalize(.46*across+.58*up-.66*eye);
    vec3 warm=normalize(-.74*across-.34*up-.43*eye);
    float lit=dot(n,key);
    float rim=pow(grazing,3.);
    float wave=s.y+.14*s.z-.09*sin(4.*s.z+s.x);
    float eddy=sin(8.*wave+2.1*s.x+.74*sin(pool))*.017+.024*cos(s.z*11.+pool);
    float warp=cloud(s*3.9+vec3(s.y,.0,.58*sin(pool)));
    float fluid=wave+.095*(warp-.5)+eddy;
    float pearly=.5+.5*cos(21.*fluid+2.5*warp+1.45*s.z+.92*sin(pool-.37));
    float cap=smoothstep(.34,.85,s.y-.13*s.x);
    float equator=glow(fluid-.15,.093);
    float grain=valueNoise(94.*nearest+vec3(3.*warp));
    float ribbon=.5+.5*sin(82.*fluid+3.4*warp+1.8*sin(14.*s.z+pool));
    float pattern=mix(.57,.33+.34*grain+.33*ribbon,smoothstep(.09,.40,clarity));
    vec3 pigment=mix(vec3(.10,.116,.224),vec3(.36,.52,.63),.24+.62*cap+.10*equator);
    pigment=mix(pigment,vec3(.11,.34,.42),.39*pearly);
    vec3 paint=pigment*(.33+.79*max(lit,0.))*(.76+.38*pattern);
    vec3 reflected=reflect(-eye,n);
    float reflection=dot(reflected,key);
    float crescent=max(.0,dot(n,cold));
    float underlight=max(.0,dot(n,warm));
    float sheen=.82*glow(reflection-1.,.057)+.18*glow(reflection-.75,.15);
    float lake=dot(reflected,up)+.19*dot(reflected,across)+.034*sin(s.z*16.+pool);
    paint+=vec3(.43,.70,.83)*(sheen+.42*glow(lake-.36,.11)*(.34+.66*pearly))*(.73+.35*pattern);
    paint+=vec3(.6,.95,1.)*(.29*pow(crescent,2.)+.74*pow(crescent,6.));
    paint+=vec3(.97,.53,.30)*(.18*underlight+.62*pow(underlight,3.));
    paint+=vec3(.25,.58,.82)*rim*(.26+.68*max(dot(n,up),0.));
    float vein=glow(fluid-.147,.012)+.59*glow(fluid-.185,.005);
    vec3 top=vec3(s.x+.18,s.y-1.,s.z-.2);
    float crest=exp(-5.4*dot(top,top));
    float side=smoothstep(.41,.96,s.x)*glow(fluid+.055,.11);
    float inlay=gate*(1.-smoothstep(.78,1.07,bezel));
    float lacuna=glow(bezel-.68,.015)+.64*glow(bezel-.96,.021)+.37*glow(bezel-1.05,.014);
    float stripe=glow(lens.y-.035*sin(7.*lens.x+pool),.076)*glow(lens.x,.49);
    float pupil=glow(length(lens*vec2(.71,1.56)),.26);
    float frost=glow(bezel-.33,.067)+.54*glow(bezel-.45,.014);
    paint=mix(paint,vec3(.016,.052,.117)+paint*.27,inlay*.81);
    paint+=gate*(.31*lacuna+.18*shell)*vec3(.6,.97,1.);
    paint+=inlay*(.77*stripe+.53*pupil+.24*frost)*vec3(.31,.96,1.);
    paint+=inlay*vec3(.59,.93,.88)*glow(lens.y,.017)*glow(lens.x,.44);
    float tracing=wave-.17+.046*cos(5.*s.z);
    float ribbonGlow=glow(tracing,.005)+.7*glow(tracing-.029,.0035);
    float bow=abs(s.x)+.065*sin(s.z*8.2)-.22-.24*s.z;
    float lattice=glow(bow,.022)+.49*glow(bow-.09,.014)+.28*glow(bow-.15,.007);
    paint+=vec3(.14,.72,.81)*(.32*crest+.17*side+.11*vein+.074*pearly*pearly*crest);
    paint+=vec3(.31,.84,.99)*(.39*ribbonGlow*(1.-inlay)*(.68+.32*cos(9.*s.z-pool))+.6*cap*lattice);
    paint+=vec3(.83,.58,.37)*(.046+.26*glow(wave+.41,.014))*(.57+.43*cos(6.*s.z+1.7*s.x));
    paint+=vec3(.36,.63,.91)*glow(nearSide,.18)*.31;
    vec3 luster=mix(vec3(.09,.26,.42),vec3(.8,.47,.27),underlight);
    float boundary=1.-smoothstep(.001,.012+scale,edge);
    back+=luster*glow(edge,.022)*(.06+.27*crescent);
    return mix(back,paint*exposure,boundary);
}

vec3 dreamPlanet(vec3 sky,vec2 rel,float r,bool frozen,float swing) {
    vec2 o=rel/r;
    float l=length(o);
    if(l>1.69)return sky;
    vec3 n=vec3(o,sqrt(max(0.,1.-l*l)));
    float light=clamp(dot(n,normalize(vec3(-.84,.41,-.045))),0.,1.);
    vec3 halo=frozen?vec3(.12,.53,.80):vec3(.39,.22,.16);
    vec3 atm=halo*glow(l-1.,.049)*(.12+light);
    if(l>1.003)return sky+atm;
    vec3 rock=n;rock.xz=spin(-.22*swing)*rock.xz;
    float warp=cloud(rock*5.7);
    float mantle=cloud(rock*9.7+.72*warp);
    float line=valueNoise(rock*31.+1.8*mantle);
    vec3 globe=vec3(.016,.034,.060);
    if(frozen) {
        float split=abs(warp-.51+.06*mantle);
        float lace=glow(split,.033);
        float field=smoothstep(.27,.83,mantle+.19*line-.1*lace);
        globe+=mix(vec3(.19,.344,.47),vec3(.77,.94,.99),field)*light*(.55+.32*line+.17*lace);
        globe+=halo*(.063+.25*light)*pow(l,7.);
    } else {
        globe=vec3(.035,.027,.046)+vec3(.72,.57,.51)*light*(.13+.55*warp+.37*line);
    }
    return mix(globe,sky,smoothstep(.992,1.003,l))+atm;
}

vec3 fourthDream(vec3 ray) {
    vec3 axis=vec3(ray.x,.74314483*ray.y-.66913061*ray.z,.66913061*ray.y+.74314483*ray.z);
    float sec=mod(t,36.);
    float pool=sec*.1745329252;
    float closeup=smoothstep(0.,7.,sec)*(1.-smoothstep(8.,15.,sec));
    float distanceMix=smoothstep(14.,25.,sec)*(1.-smoothstep(27.,36.,sec));
    float swing=sin(pool);
    float cloudiness=cloud(ray*3.7+vec3(1.,2.8,.15*swing));
    float ridge=axis.y-.43*axis.x-.19+.41*(cloudiness-.46);
    float dust=cloud(ray*13.+vec3(2.1*cloudiness));
    float band=glow(ridge,.16)*smoothstep(.23,.71,dust+.13*cloudiness);
    vec3 sky=vec3(.006,.010,.032)+vec3(.027,.035,.071)*cloudiness;
    sky+=mix(vec3(.11,.10,.24),vec3(.06,.27,.42),cloudiness)*band;
    sky+=vec3(.41,.20,.10)*glow(ridge+.12,.053)*band*smoothstep(.38,.88,dust);
    sky+=vec3(.72,.86,1.)*(stars(ray,46.)+.94*stars(ray,89.)+.49*stars(ray,179.));
    if(axis.z<.27)return sky;
    vec2 q=axis.xy/axis.z;
    vec2 flare=q-vec2(.65+.035*swing,.24-.12*cos(pool));
    vec3 radiance=vec3(.34,.62,.83)*glow(length(flare),.11);
    radiance+=vec3(.89,.99,1.)*glow(length(flare),.021);
    radiance+=vec3(.11,.36,.62)*glow(flare.y,.0024)*glow(flare.x,.29);
    sky+=radiance;
    float bound=smoothstep(.27,.49,axis.z);
    vec2 moon=q-vec2(.635+.146*swing,.365+.055*cos(pool));
    sky=dreamPlanet(sky,moon,.334,true,swing);
    sky=dreamPlanet(sky,q-vec2(-.77+.058*swing,-.218+.11*cos(pool)),.167,false,swing);
    float range=mix(756.,Menu>.5?460.:332.,closeup)*exp(2.62*distanceMix);
    float slope=.29*cos(pool+.19)-.025;
    float view=1.-slope*q.x+.17*q.y;
    if(view<.31) return sky;
    vec2 plane=spin(-.14-.145*sin(pool-.85))*q*range/view;
    vec2 pitch=vec2(532.,478.);
    vec2 index=floor(plane/pitch+.5);
    vec2 local=plane-index*pitch;
    float f=smoothstep(.31,.76,view)*bound;
    float farFade=smoothstep(.47,.90,distanceMix);
    vec2 footprint=local/pitch;
    float spot=dot(footprint,footprint);
    float reflectance=glow(q.y+.3*q.x-.04+.12*sin(3.*q.x+.5*pool),.14);
    if(distanceMix>.33) {
        vec3 silver=mix(vec3(.21,.37,.51),vec3(.76,.79,.75),reflectance*.62+.18*cloudiness+.13*dust);
        float veil=smoothstep(.33,.83,distanceMix)*(1.-smoothstep(.63,1.82,length(q)));
        sky=mix(sky,silver,f*veil);
    }
    if(farFade>.99) {
        float mark=1.-smoothstep(.008,.101,spot);
        float taper=1.-smoothstep(.68,1.82,length(q));
        return mix(sky,vec3(.022,.034,.072),mark*.89*f*taper);
    }
    float depth=dot(index,index);
    float flank=smoothstep(.3,.88,depth);
    float film=1.-smoothstep(.008,.101,spot);
    float exposure=1.-flank*(.33-.14*distanceMix);
    vec2 hit=local/173.5;
    float turn=.83+.79*sin(pool-.39);
    float rise=.29+.43*cos(pool+.84);
    vec3 sight=vec3(sin(turn)*cos(rise),sin(rise),cos(turn)*cos(rise));
    vec3 across=vec3(cos(turn),0.,-sin(turn));
    mat3 basis=mat3(across,cross(sight,across),sight);
    float smoothness=clamp(range*.0000045,.003,.035);
    vec3 image=dreamBody(sky,hit,basis,pool,smoothness,765./range,exposure);
    image=mix(image,mix(sky,vec3(.022,.034,.072),film*.89),farFade);
    return mix(sky,image,f);
}

// Ch.340. The upper and lower joints clamp the entire screen of crystal.
// Two records share a field of view, but only one observer passes inside the wall.
vec3 prismView(vec3 ray,bool inside) {
    vec3 d=vec3(ray.x,.74314483*ray.y-.66913061*ray.z,.66913061*ray.y+.74314483*ray.z);
    if(Menu>.5) {
        d=ray;
        d.xz=spin(-.29)*d.xz;
        d.yz=spin(.533)*d.yz;
        d.xy*=1.39;
    }
    float h=length(d.xz);
    float u=atan(d.x,d.z+.000001);
    float slope=d.y/max(.001,h);
    float sec=abs(slope);
    float clock=6.2831853*fract(t/24.);
    float r=.474;
    // A dark continuous domed chamber. No exterior star field in the hall.
    float side=sin(u);
    float proj=sqrt(max(0.,r*r-side*side));
    float front=cos(u)-proj;
    float wall=inside?1.26:front;
    float limit=inside?.87:.346;
    float y=slope*wall/limit;
    float yabs=abs(y);
    if(inside || (d.z>0. && abs(side)<r)) {
        if(yabs<=1.) {
            float a=inside?u:atan(side*wall,1.-wall*cos(u));
            vec2 coord=vec2(fract(a*.15915494+.5),.5-.498*y);
            vec3 cut=textureLod(Sampler5,vec2((coord.x+(inside?1.:0.))*.5,coord.y),0.).rgb;
            float foot=1.-smoothstep(.77,1.,yabs);
            if(!inside) {
                // Only the refraction moves. The facets belong to the solid outer wall.
                float edge=sqrt(max(0.,1.-side*side/(r*r)));
                float gleam=sin(5.*a+clock*2.+y*1.35)+.51*sin(11.*a+clock*3.-y*3.);
                float band=glow(y-.321-.063*sin(3.1*a+clock),.171);
                float jewel=sin(28.*a+3.*clock+8.*y+cut.b*14.);
                float flash=smoothstep(.5,1.44,gleam+.31*jewel);
                vec3 flare=.58+.42*cos(vec3(-.32,1.96,3.76)+5.*a+clock*2.+8.*y+cut.b*10.);
                vec3 c=cut*(.56+.45*edge+.38*band+.34*flash);
                c+=vec3(.33,.37,.45)*glow(jewel+.08,.20)*(.11+.68*flash+.55*band);
                c+=flare*max(0.,cut.g-.27)*(.74*flash+.41*band);
                c+=vec3(1.,.94,.87)*band*(.24+.41*flash)*(.26+cut.g);
                c+=vec3(.12,.34,.47)*pow(1.-edge,3.);
                c*=.44+.56*foot;
                return c;
            }
            // The faint, spent filaments are on the far wall, not attached to a core.
            float rim=smoothstep(.10,.87,abs(sin(u))+.44*yabs);
            vec3 c=cut*(.085+.38*rim)*(.65+.35*foot)+vec3(.012,.018,.048);
            if (d.z<=0. || abs(u)>.44)return c;
            vec2 q=d.xy/d.z;
            if(q.y<=.002 || q.y>.692)return c;
            float depth=clamp(q.y/.6904762,0.,1.);
            float neck=smoothstep(0.,.49,depth);
            float width=.0036+.0098*depth;
            float radius=.155*(.6*neck+.4*depth);
            float angle=(1.-depth)*12.56637;
            float offset=radius*cos(angle);
            float z=sin(angle);
            vec2 dist=abs(q.x-vec2(offset,-offset));
            vec2 edgeWidth=width*(1.+vec2(z,-z)*.22);
            vec2 lines=1.-smoothstep(edgeWidth*.50,edgeWidth*1.29,dist);
            vec2 fall=dist/(width*2.8);
            vec2 bloom=1./(1.+fall*fall);
            vec2 pulse=.79+.21*cos(vec2(0.,2.36)+depth*42.+clock*30.);
            vec2 level=(.82+.18*vec2(z,-z))*pulse;
            vec3 gold=vec3(1.,.57,.22),silver=vec3(.38,.84,1.);
            vec3 light=bloom.x*level.x*gold+bloom.y*level.y*silver;
            vec3 line=lines.x*level.x*mix(gold,vec3(1.),.64)+lines.y*level.y*mix(silver,vec3(1.),.63);
            float fade=smoothstep(.002,.024,q.y);
            return c+fade*(light*.54+line*.88);
        }
    }
    // Broad contacts on floor and vault. No controls or extra machine.
    float depth=limit/max(.0001,sec);
    float ring=inside?depth/1.26:length(vec2(side*depth,cos(u)*depth-1.))/r;
    float delta=abs(ring-1.);
    float a=inside?u:atan(side*depth,1.-cos(u)*depth);
    float radius=fract(min(ring,3.)*7.);
    float cut=abs(fract(a*10.185916)-.5);
    float shade=.56+.12*cos(floor(a*10.185916)*26.);
    vec3 trim=vec3(.05,.105,.185)*shade;
    float line=glow(delta-.042,.012)+.55*glow(delta-.155,.008);
    float band=1.-smoothstep(.12,.36,delta);
    float rib=(1.-smoothstep(.0,.031,cut))*smoothstep(.04,.13,delta);
    vec3 dim=vec3(.01,.017,.039)+trim*(.25+.55*glow(delta,.52)+.37*band+.31*radius);
    dim+=vec3(.042,.142,.21)*(line+rib*.34+band*.44);
    dim+=vec3(.058,.109,.162)*glow(delta,.51)*max(0.,cos(a*5.+clock*2.));
    if(inside && d.y>0.) {
        vec2 p=d.xz/max(.0001,d.y);
        vec2 dr=vec2(abs(p.x)-.2245,p.y-1.448);
        float dist=length(dr);
        dim+=vec3(.17,.31,.38)*glow(dist-.056,.008);
        dim+=mix(vec3(.32,.79,1.),vec3(1.,.51,.18),step(0.,p.x))*glow(dist,.026);
    }
    return dim;
}

vec3 subseaPrism(vec3 ray) {
    float phase=mod(t,32.);
    float dissolve=smoothstep(9.,12.,phase)*(1.-smoothstep(25.,28.,phase));
    if(dissolve<=0.)return prismView(ray,false);
    if(dissolve>=1.)return prismView(ray,true);
    return mix(prismView(ray,false),prismView(ray,true),dissolve);
}

// Chapters 1391–1392. The blue-white stars are being stripped. The later positions are readings only.
vec4 positionSample(vec2 uv,float frame) {
    vec2 ij=fract(uv+vec2(.023*cos(frame),.019*sin(frame)))*1024.-.5;
    vec2 f=fract(ij);
    ivec2 a=ivec2(floor(ij))+ivec2(1024);
    vec4 lo=mix(texelFetch(Sampler6,a%1024,0),texelFetch(Sampler6,(a+ivec2(1,0))%1024,0),f.x);
    vec4 hi=mix(texelFetch(Sampler6,(a+ivec2(0,1))%1024,0),texelFetch(Sampler6,(a+ivec2(1,1))%1024,0),f.x);
    return mix(lo,hi,f.y);
}
vec3 silentPositions(vec3 r) {
    float age=mod(t,16.);
    float loop=age*.392699082;
    float rise=smoothstep(.05,.68,age);
    float vanish=1.-smoothstep(4.86,5.92,age);
    float yarn=rise*vanish;
    float spread=smoothstep(5.6,7.5,age)*(1.-smoothstep(14.,16.,age));
    vec3 v=vec3(-r.x,.77714596*r.y-.62932039*r.z,.62932039*r.y+.77714596*r.z);
    vec2 sky=vec2(v.x+.275*v.z,v.y-.21*v.x+.18*v.z);
    float k=length(v.xy);
    float point=smoothstep(.05,.6,v.z);
    float center=point*glow(k,.34);
    vec2 arc=spin(.46)*sky;
    vec4 wind=positionSample(arc*.43+vec2(.28,.61),loop);
    vec4 hydrogen=positionSample((sky+.08*wind.rg)*vec2(.57,.55)+vec2(.52,.17),loop+.58);
    vec4 ash=positionSample(spin(-.38)*arc*.76+.037*hydrogen.rg,loop*2.-.3);
    float stroke=v.y-.36*v.x+.13*v.z+.56*(wind.r-.45)+.29*(hydrogen.g-.46);
    float fold=glow(stroke,.235);
    float body=smoothstep(.15,.83,.46*wind.r+.47*hydrogen.g+.21*ash.b);
    vec3 sea=mix(vec3(.022,.031,.086),vec3(.091,.072,.171),body);
    vec3 deep=vec3(.09,.284,.48);
    vec3 copper=vec3(.71,.194,.083);
    vec3 mist=mix(copper,deep,smoothstep(-.1,.43,v.y-.39*v.x+.37*ash.r));
    sea+=mist*fold*body*(.24+.61*hydrogen.r+.2*ash.g);
    sea+=vec3(.81,.46,.28)*smoothstep(.47,.87,hydrogen.r)*glow(stroke+.026,.041)*fold*.41;
    float dust=1.-.78*smoothstep(.49,.85,wind.g+hydrogen.b*.17)*glow(stroke+.03,.096);
    sea*=dust;
    sea+=vec3(.78,.89,1.)*(.79*stars(r,59.)+.61*stars(r,126.));
    sea+=vec3(.93,.83,.66)*stars(r,31.)*.68;
    // Broad, depth-separated strands in the existing hydrogen cloud wrap across the hemisphere.
    vec3 gas=vec3(0.);
    for(int j=0;j<3;j++){
        float h=float(j);
        float roll=loop*(h+1.);
        float line=v.y+.21*v.x-.19*v.z+.114*sin(v.x*5.+roll)+.17*(h-1.);
        float curtain=glow(line+.16*(ash.g-.5),.086+.036*h);
        vec2 a=vec2(v.x+.45*v.z+.15*h,.7*line-.095*wind.r+.17*h);
        vec4 m=positionSample(a*vec2(.39+.16*h,.92)+vec2(.36,.42),roll-.52);
        float vapor=curtain*(.17+.77*m.r)*(.27+.81*m.g)*(.43+.66*m.b);
        vec3 tint=mix(vec3(.15,.32,.86),vec3(.16,.81,.82),h*.39);
        gas+=tint*vapor*(.43+.17*ash.b);
        gas+=vec3(.35,.78,.95)*glow(line-.15*(m.g-.5),.006)*curtain*m.r*.24;
    }
    sea+=gas*(.28+.76*spread);
    if(v.z>.08 && age<5.92){
        float theta=.16+.73*age+.079*age*age;
        float end=smoothstep(3.4,5.9,age);
        float stretch=1.-.53*end;
        float span=.376*stretch;
        vec2 p=spin(-.28)*v.xy;
        p.y*=1.73;
        vec2 orbit=spin(-theta)*p;
        float spreadRing=length(p)-span;
        float sweep=atan(orbit.y,orbit.x+1.e-7);
        float sheen=glow(spreadRing,.036+.04*end)*(.44+.48*cos(2.*sweep-.7));
        vec3 plume=vec3(.26,.102,.078)*sheen*(.52+hydrogen.r);
        for(int i=0;i<2;i++) {
            float side=i==0?-1.:1.;
            vec2 h=orbit*side;
            float a=atan(-h.y,h.x+1.e-6);
            float behind=max(0.,a);
            float b=length(h);
            float support=smoothstep(-.21,.06,a)*(1.-smoothstep(1.3,2.68,a));
            float displace=(.009+.033*behind)*(wind.b-.34+.51*sin(behind*5.-age*4.+side));
            float ring=b-span-.058*behind*behind-displace;
            float cone=(.033+.037*behind)*stretch;
            float core=glow(ring,cone)*support;
            float flame=glow(ring+.023*behind,cone*.42)*support;
            vec4 spray=positionSample(vec2(ring*1.07,.23*behind-.32*age)+.17*side,loop);
            float scatter=.13+1.17*spray.r*spray.g+.41*ash.b;
            vec3 trail=mix(vec3(.98,.128,.051),vec3(.67,.32,.53),smoothstep(.26,2.2,behind)*spray.b);
            plume+=trail*core*scatter*(1.21-.35*behind)+vec3(1.,.55,.15)*flame*spray.g*.64;
            plume+=vec3(.61,.19,.084)*glow(ring,.15)*support*spray.r*.59;
            vec2 knot=(h-vec2(span,0.))*vec2(1.3,.76);
            float jitter=.92+.15*spray.b+.12*spray.g;
            float bright=length(knot)/(.065*stretch*jitter);
            float lit=1.-smoothstep(.85,1.03,bright);
            float corona=glow(bright,.71);
            vec3 hot=mix(vec3(1.,.23,.049),vec3(.24,.69,1.),smoothstep(-.046,.007,knot.y));
            plume+=hot*(lit+1.23*corona+.47*glow(bright,2.56))*(.42+.81*spray.b);
            plume+=vec3(.67,.83,1.)*glow(bright,.69);
        }
        vec2 pin=spin(.98)*v.xy;
        float spindle=length(pin*vec2(1.,4.3));
        float beacon=glow(spindle,.021)+glow(k,.034);
        plume+=vec3(.88,.94,1.)*beacon;
        plume+=vec3(.19,.5,.99)*glow(pin.y,.0025)*glow(pin.x,.13);
        plume+=vec3(.19,.32,.8)*glow(k,.15);
        sea+=plume*point*yarn;
    }
    if(spread>0.) {
        // A hole in the readings at the old position. No luminous live atom is drawn.
        float gap=length(v.xy);
        float absence=1.-point*(1.-smoothstep(.077,.245,gap));
        sea*=1.-.66*center*spread;
        float scatter=0.;
        for(int i=0;i<3;i++){
            float j=float(i);
            // Use three orthogonal tangent projections. Suppress foreshortened points at glancing angles.
            vec2 skyFace=i==0?v.xy:i==1?v.yz:v.zx;
            float facing=i==0?abs(v.z):i==1?abs(v.x):abs(v.y);
            vec2 lattice=spin(.86*j)*skyFace+j*.4;
            lattice*=.43+.21*j;
            vec4 data=positionSample(lattice,0.);
            float seed=valueNoise(vec3(lattice*13.,j+.16));
            float flash=sin(6.283185*seed+loop*(11.+3.*j))+cos(loop*7.+19.*data.r);
            float pulse=smoothstep(-.39,1.69,flash);
            scatter+=data.a*(.12+pulse*1.51)*(.68+.59*data.g)*smoothstep(.19,.68,facing)*1.66;
        }
        vec3 light=mix(vec3(.32,.64,1.),vec3(.51,1.,.81),smoothstep(.23,.62,wind.b));
        float spreadNoise=positionSample(sky*.32+.25*wind.rg,loop).r;
        float dusting=glow(stroke-.23,.19)*spreadNoise+.23;
        sea+=light*spread*absence*(scatter+.23*gas)*(.44+1.03*dusting);
    }
    return 1.-exp(-sea*1.38);
}

vec3 terminalCosmos(vec3 r) {
    vec3 sky=galaxy(r);
    float k=dot(r,vec3(0.,.66913061,.74314483));
    if (k<.66 || r.y<=0.) return sky;
    vec2 p=vec2(r.x,.74314483*r.y-.66913061*r.z)/k;
    float x=length(p);
    if (x>1.1) return sky;
    float s=t;
    float shroud=1.-smoothstep(.72,1.09,x);
    vec3 c=sky;
    vec3 fog=vec3(0.);
    float veil=0.;
    vec2 q=p+vec2(.052*sin(.26*s),.034*cos(.31*s));
    // Four depth slabs sampled from the 21 planes of the all-around cloud.
    vec2 uv=spin(.19-.063*s)*q;
    vec2 drift=vec2(cloud(vec3(uv*3.5,.113*s)),cloud(vec3(uv*4.8,6.3-.141*s)))-.5;
    for (int i=0;i<4;i++) {
        float h=float(i);
        vec2 band=spin(.19*h+.048*s*(h-1.65))*uv;
        band.y*=1.13+.09*sin(.7*h+.6*s);
        band+=drift*(.33+.06*h);
        band.x+=.038*sin(h*2.3+.52*s);
        vec2 coord=band*.565+.5;
        vec2 cell=vec2(i%2,i/2);
        vec4 dust=textureLod(Sampler7,.5*(clamp(coord,.001,.999)+cell),0.);
        float w=cloud(vec3(band*11.5+drift*2.,.14*s+h));
        float a=dust.a*smoothstep(.17,.86,w+.18*dust.a);
        float thread=glow(w+dust.a*.2-.73,.047);
        float ion=smoothstep(.43,.63,w+.22*sin(h*.5+band.x*4.-s*.55));
        vec3 tint=mix(vec3(.065,.31,.99),vec3(.04,.90,.42),ion);
        tint=mix(tint,vec3(.90,.98,1.),smoothstep(.31,.93,cos(.86*s+band.x*3.+h*.65)+thread*.21));
        fog+=tint*(dust.rgb*.6+.54)*a*(.66+.72*thread);
        veil+=a;
    }
    c+=shroud*(fog*.54+vec3(.019,.05,.09)*veil);
    return mix(sky,c,smoothstep(.02,.17,r.y));
}

vec3 photonRings(vec3 r) {
    vec3 sky=galaxy(r);
    float k=dot(r,vec3(0.,.66913061,.74314483));
    if (k<.66 || r.y<=0.) return sky;
    vec2 p=vec2(r.x,.74314483*r.y-.66913061*r.z)/k;
    float x=length(p);
    if (x>1.1) return sky;
    float s=6.45+mod(t+5.,17.09);
    float shrink=smoothstep(20.75,23.35,s);
    float lit=1.-smoothstep(22.55,23.54,s);
    float theta=atan(p.y,p.x+1.e-7);
    vec3 c=sky;
    if (s>6.45 && s<23.54) {
        float size=mix(.46,.004,shrink);
        float radius=x/size;
        if (radius<1.38) {
            float reveal=smoothstep(6.45,8.05,s)*lit;
            float lead=clamp((s-8.25)*.895,-1.5,7.4);
            float sweep=1.-.127*lead;
            vec3 rings=vec3(0.);
            float inner=smoothstep(14.82,15.71,s)*(1.-smoothstep(20.06,20.95,s));
            float angle=theta-.28*s;
            c*=1.-.73*(1.-smoothstep(.7,1.34,radius))*reveal;
            // Equal hue, staggered activation and moving specular marks on the photon rings.
            for(int i=0;i<7;i++) {
                float n=float(i);
                float a=angle+.48*n+.015*n*s;
                float d=(radius-(1.-.127*n))*size;
                float w=.0012+size*(.003+.003*mod(n,3.));
                float blaze=smoothstep(n-.26,n+.22,lead);
                float streak=glow(sin(.5*a),.22)+.57*glow(cos(a*1.5+.37),.19);
                float cogs=smoothstep(.62,.8,cos((64.-6.*n)*a));
                float facet=.55+.29*sin(a*7.)+.22*cos(a*15.+n)+.48*streak;
                vec3 metal=mix(vec3(.70,.335,.056),vec3(1.,.795,.33),clamp(facet,0.,1.));
                vec3 gold=metal*(.90+.48*streak)+vec3(.68,.59,.42)*streak;
                vec3 cold=vec3(.23,.28,.46)*(.37+.19*n);
                rings+=mix(cold,gold,blaze)*glow(d,w)*1.21;
                rings+=blaze*(vec3(.96,.49,.10)*.19*glow(d,4.6*w)
                         +vec3(.96,.88,.55)*glow(d-w*.77,w*.36)*(.29+.54*streak)
                         +metal*.74*cogs*glow(d+w*1.8,w*.56));
            }
            float arcAngle=theta-(2.51+.38*(s-8.25));
            float approach=glow(sin(.5*arcAngle),.145);
            float flash=glow(radius-sweep+.028*sin(arcAngle*2.),.021)*approach;
            rings+=vec3(.67,.89,1.)*flash*(.82+.79*smoothstep(-.41,.32,cos(26.*arcAngle)))*smoothstep(7.25,8.3,s)*(1.-smoothstep(15.2,15.95,s));
            float rim=.117+.014*cos(5.*angle)+.024*sin(3.*theta+.56*s)+.011*sin(8.*theta-1.27*s);
            float edge=radius-rim;
            vec3 neon=.57+.43*cos(vec3(.25,2.51,4.48)+angle*2.-1.41*s+radius*14.);
            // Keep the brightest neon inside the innermost band so all seven gold edges remain legible.
            float beyond=1.-smoothstep(.169,.227,radius);
            rings+=beyond*inner*(neon*(.79*glow(edge,.083)+.81*glow(edge,.022))
                       +vec3(.56,.79,1.)*glow(edge,.007)+vec3(.51,.074,.31)*glow(edge,.24));
            c+=rings*reveal;
        }
    }
    return mix(sky,c,smoothstep(.02,.17,r.y));
}

// The linked spheres of Watermoon surround the ocean satellite.
// Positions follow the historical study, with the stand and supports omitted.
const vec4 wmOrb[14]=vec4[](
    vec4(10,32,32,4.0),vec4(11,46,32,4.65),vec4(21,51,37,5.1),
    vec4(34,49,42,4.7),vec4(45,43,39,4.35),vec4(51,32,31,3.45),
    vec4(46,23,21,3.75),vec4(29,17,30,3.65),vec4(19,23,26,4.6),
    vec4(16,37.5,45,2.85),vec4(25,38,23,4.1),vec4(31,29,14,4.0),
    vec4(33,40,39,3.55),vec4(39,32,26,2.8));
const vec3 wmHue[14]=vec3[](
    vec3(.95,.74,.19),vec3(.65,.21,.98),vec3(1.,.31,.18),
    vec3(.07,.97,.71),vec3(.24,.42,1.),vec3(1.,.18,.51),
    vec3(.04,.67,1.),vec3(.09,.91,.55),vec3(.11,.76,.89),
    vec3(.96,.22,.62),vec3(1.,.57,.19),vec3(.5,.27,1.),
    vec3(.14,.82,1.),vec3(.17,.45,.99));
const int wmNext[14]=int[](1,2,3,4,5,6,7,8,0,12,11,13,3,4);
vec4 wmTrace(vec3 ro,vec3 rd,float stop,inout vec3 aura) {
    vec3 col=vec3(0.);
    float nearest=stop;
    int pick=-1;
    for(int i=0;i<14;i++){
        vec3 a=wmOrb[i].xyz-ro;
        float z=dot(a,rd),dist=length(a-z*rd),s=wmOrb[i].w;
        float edge=dist-s;
        if(z<stop) aura+=wmHue[i]*(.19*exp(-abs(edge)*1.84)+.105*exp(-abs(edge)*.42));
        if(edge<0.){
            float front=z-sqrt(max(0.,s*s-dist*dist));
            if(front<nearest){nearest=front;pick=i;}
        }
    }
    for(int i=0;i<14;i++){
        vec3 a=wmOrb[i].xyz-ro;
        // A fine strand with a travelling reflection, clipped by the nearest surface
        vec3 b=wmOrb[wmNext[i]].xyz-wmOrb[i].xyz;
        vec3 proj=b-rd*dot(b,rd);
        float h=clamp(-dot(a,proj)/max(.00001,dot(proj,proj)),0.,1.);
        vec3 link=a+h*b;
        float at=dot(link,rd);
        float gap=length(link-at*rd);
        if(at<nearest && gap<2.5){
            vec3 tint=mix(wmHue[i],wmHue[wmNext[i]],h);
            float spark=pow(.5+.5*cos(6.283*h-1.571*t+float(i)),12.);
            float shine=.62*exp(-gap*gap*47.)+.3*exp(-gap*3.);
            aura+=mix(tint,vec3(1.),.55)*shine*(.85+spark);
        }
    }
    if(pick<0)return vec4(0.);
    vec3 n=normalize(rd*nearest+ro-wmOrb[pick].xyz);
    vec3 hue=wmHue[pick];
    float facing=max(0.,-dot(rd,n));
    vec3 sun=normalize(vec3(.48,.72,.55));
    vec2 uv=n.xy*.165+.043*n.z+float(pick)*.091;
    uv=spin(float(pick)+.09*sin(t*.26179939))*uv;
    vec3 inner=texture(Sampler8,fract(uv+.5)).rgb;
    vec3 silk=texture(Sampler8,fract(uv*.83+inner.rg*.076+.29)).rgb;
    float band=sin(n.y*12.+inner.r*6.+silk.g*2.8);
    float rim=pow(1.-facing,2.);
    float spec=max(0.,dot(normalize(sun-rd),n));
    float light=clamp(.37+.62*dot(sun,n),0.,1.);
    float milk=smoothstep(.32,.93,silk.r*.72+inner.g*.34+.14*band);
    col=hue*(.12+.63*light+.33*milk);
    col+=mix(hue,vec3(.79,.94,1.),.56)*(.45*milk+.35*pow(facing,6.));
    col+=vec3(.64,.86,1.)*(.21*pow(spec,9.)+.85*pow(spec,104.));
    col+=mix(hue,vec3(1.),.64)*(.77*rim+.21*pow(1.-abs(facing-.36),16.));
    aura*=.42;
    return vec4(col,nearest);
}
vec3 watermoonOrbit(vec3 r) {
    vec3 sky=galaxy(r);
    float k=dot(r,vec3(0.,.66913061,.74314483));
    if(k<.65 || r.y<0.)return sky;
    vec2 p=vec2(r.x,.74314483*r.y-.66913061*r.z)/k;
    if(abs(p.x)>.73 || p.y<-.46 || p.y>.85)return sky;
    float seconds=mod(t,24.);
    float theta=seconds*.26179939;
    vec3 eye=vec3(0.,0.,55.5);
    vec3 ray=normalize(vec3(p,-1.));
    mat2 turn=spin(.157*sin(theta));
    eye.xz=turn*eye.xz;
    ray.xz=turn*ray.xz;
    vec3 origin=vec3(29.5,29.5,34.5);
    float size=8.13;
    float projection=-dot(eye,ray);
    float radius=length(eye+projection*ray);
    float hit=projection-sqrt(max(0.,size*size-radius*radius));
    bool ocean=radius<size;
    vec3 aura=vec3(0.);
    vec4 body=wmTrace(eye+origin,ray,ocean?hit:115.,aura);
    float open=smoothstep(1.4,4.5,seconds)*(1.-smoothstep(20.,22.8,seconds));
    float reach=smoothstep(9.0,13.1,seconds)*(1.-smoothstep(18.1,20.,seconds));
    vec3 col=sky;
    if(body.a>0.)col=body.rgb;
    else {
        col+=vec3(.08,.28,.49)*exp(-max(0.,radius-size)*1.08);
        if(ocean) {
            vec3 w=(eye+ray*hit)/size;
            vec3 sun=normalize(vec3(.73,.41,.48));
            float light=max(0.,dot(sun,w));
            float glint=pow(max(0.,dot(normalize(sun-ray),w)),56.);
            vec3 q=w; q.xz=spin(theta)*q.xz;
            float wind=cloud(q*5.);
            q.xz=spin(.82*wind+q.y)*q.xz;
            float billow=cloud(q*11.+.83*wind);
            float drift=cloud(q*vec3(14.,41.,15.)+3.*billow);
            float gap=abs(w.x-.112*w.y-.1*(billow-.5));
            float veil=smoothstep(.012,.215,gap-.64*open);
            float icecap=.31+.57*billow+.15*drift;
            vec3 blue=mix(vec3(.013,.036,.21),vec3(.021,.55,.67),wind*.85);
            blue+=vec3(.05,.29,.36)*drift+vec3(1.,.96,.75)*glint;
            vec3 cloudCover=mix(vec3(.22,.51,.67),vec3(.81,.97,1.),icecap);
            col=mix(blue,cloudCover,veil);
            col*=.19+.96*light;
            col+=vec3(.1,.24,.44)*smoothstep(.0,.92,light);
            col+=vec3(.24,.67,.94)*pow(1.-clamp(dot(w,-ray),0.,1.),3.);
        }
    }
    col+=aura;
    if(reach>.001 && length(p)<.37) {
        // Root lies inside the front orb. The tip stays above the ocean.
        vec3 anchor=vec3(5.,10.,8.);
        vec3 end=vec3(0.,4.1,7.7);
        vec3 last=anchor;
        float gap=1.;
        for(int j=1;j<=7;j++) {
            float beta=reach*float(j)/7.;
            vec3 tip=mix(anchor,end,beta);
            tip.x+=sin(beta*3.141593)*(.69+.26*sin(theta*3.));
            tip.z+=sin(beta*3.141593)*1.51;
            vec3 a=last-eye, b=tip-eye, axis=b-a;
            vec3 projected=axis-ray*dot(axis,ray);
            float h=clamp(-dot(projected,a)/max(.00001,dot(projected,projected)),0.,1.);
            vec3 nearest=a+axis*h;
            float depth=dot(ray,nearest);
            if((body.a==0. || body.a>depth) && (!ocean || hit>depth))
                gap=min(gap,length(nearest-depth*ray));
            last=tip;
        }
        vec3 endpoint=last-eye;
        float depth=dot(ray,endpoint);
        float point=length(endpoint-depth*ray);
        if((body.a==0. || body.a>depth) && (!ocean || hit>depth)) {
            col+=vec3(1.,.83,.49)*glow(point,.28)*reach;
            col+=vec3(1.,.79,.32)*glow(point,.69)*.37*reach;
        }
        col=mix(col,vec3(1.,.91,.67),min(1.,1.26*glow(gap,.113))*reach*(1.-smoothstep(.25,.36,length(p))));
    }
    return col;
}

vec3 memory(int scene,vec3 r) {
    if(scene==23) return watermoonOrbit(r);
    if(scene==22) return terminalCosmos(r);
    if(scene==21) return silentPositions(r);
    if(scene==20) return subseaPrism(r);
    if(scene==19) return photonRings(r);
    if(scene==18) return fourthDream(r);
    if(scene==17) return spindleBloom(r);
    if(scene==16) return fastLane(r);
    if(scene==15) return sporePalette(r);
    if(scene==14) return canopyPassage(r);
    if(scene==13) return quietFlyby(r);
    if(scene==12) return stellarCountdown(r);
    if(scene==11) return pulsarView(r);
    if(scene==10) return starlock(r);
    if(scene==0) return giant(r);
    if(scene==1) return moon(r);
    if(scene==2) return station(r);
    if(scene==3) return web(r);
    if(scene==4) return rings(r);
    if(scene==5) return blooms(r);
    if(scene==6) return scope(r);
    if(scene==7) return attractor(r);
    if(scene==8) return blackMountainSection(r,oldSky(r));
    return refuge(r);
}

// 把起伏的极光收在封闭的圆柱上，方位跨过正北仍然连续
vec3 boundary(vec3 r,vec3 c) {
    if(r.y>.61) return c;
    vec2 az=normalize(r.xz);
    float fold=cloud(vec3(az*4.,.055*t));
    float rib=valueNoise(vec3(az*23.,.067*t));
    float silk=valueNoise(vec3(az*147.,.12*t));
    float front=.015+.105*fold+.028*rib;
    float wave=r.y-front;
    float rise=.12+.24*fold*fold+.103*rib;
    float shade=1.-smoothstep(.0,rise,wave);
    float edge=glow(wave,.008)+.33*glow(wave-.032*rib,.006);
    float beam=(.27+.62*silk+.66*rib)*shade*smoothstep(-.035,.01,wave);
    vec3 blue=mix(vec3(.052,.28,.6),vec3(.10,.045,.33),smoothstep(0.,.27,r.y));
    // 裂缝只在光幕上方可见，沿起伏的亮边完全遮住下方镜像
    float opening=smoothstep(0.,.035,wave)*(1.-.88*shade);
    return mix(blue,c,opening)+ice*(.68*edge+.41*beam+.16*glow(r.y,.031));
}
// 星点以连续的海面坐标取样，远景按像素覆盖范围柔化
vec3 sparks(vec2 uv,float footprint) {
    vec2 cell=floor(uv);
    vec3 hash=fract(vec3(cell.xyx)*vec3(.1031,.1030,.0973));
    hash+=dot(hash,hash.yzx+33.33);
    vec3 seed=fract((hash.xxy+hash.yzz)*hash.zyx);
    vec2 delta=fract(uv)-.5-.78*(seed.xy-.5);
    float size=.015+.023*pow(seed.z,6.);
    float variance=size*size+.32*footprint*footprint;
    float light=exp(-dot(delta,delta)/variance)*size*size/variance;
    light+=.09*exp(-dot(delta,delta)*62.)*seed.z;
    vec3 tone=mix(vec3(.36,.65,1.),vec3(1.,.86,.66),seed.x);
    return tone*light*(.7+.3*cos(seed.y*23.+t*(.4+seed.z)))*smoothstep(.24,.85,seed.z);
}

// 上涌的光幕向天顶收拢，最浓的一刻在幕后更换记忆
vec3 storm(vec3 r,vec3 sky) {
    float lift=smoothstep(0.,.46,Surge)*(1.-smoothstep(.55,1.,Surge));
    // 上涌的相位只取本次七秒光幕，避免用存档累计秒数计算高频细节
    float age=Surge*7.;
    vec3 q=vec3(r.xz*4.2,r.y*3.2-1.25*age);
    float billow=cloud(q);
    float roll=cloud(q*2.11+vec3(billow*3.,billow,.64*age));
    float high=1.53*lift-.19+.36*(billow-.5)+.21*(roll-.5);
    float edge=high-r.y;
    float cover=smoothstep(-.085,.105,edge);
    vec3 strand=vec3(r.xz*vec2(38.,26.),2.1*r.y-2.*age)+vec3(roll*2.+r.y*5.);
    float beam=valueNoise(strand);
    float curl=glow(roll+.3*billow-.71,.045);
    vec3 wave=mix(vec3(.009,.044,.22),vec3(.056,.47,.86),billow*.56+roll*.37);
    wave+=ice*(.11+beam*.48)*(.31+curl*.86)+vec3(.19,.42,.66)*glow(edge,.045);
    wave+=vec3(.32,.68,.9)*glow(billow+roll*.44-.8,.022)*beam;
    return mix(sky,wave,cover*smoothstep(.0,.12,lift));
}

void main() {
    vec3 r=normalize(worldRay);
    bool sea=r.y<0.;
    vec2 p=Eye.xz+r.xz*max(.1,Eye.y)/max(.009,-r.y);
    float footprint=length(fwidth(p));
    float ripple=0.;
    vec2 swell=vec2(0.);
    float nearWater=smoothstep(.02,.18,-r.y);
    if(sea) {
        // 几股波列在同一海平面上交错，风纹只扰动倒影和星尘，不抬升岸线
        vec2 wind=spin(.37)*p;
        float slow=cloud(vec3(wind*vec2(.095,.23),t*.054));
        float wave=sin(wind.y*2.4+.54*t+slow*5.+.43*sin(wind.x*.74+.24*t));
        float fine=sin(dot(wind,vec2(.84,-4.1))+.82*t+slow*7.);
        ripple=(slow-.5)*.9+(.15*wave+.075*fine)*(1.-smoothstep(.18,.82,footprint));
        swell=vec2(.23*wave+slow,.76*ripple)*nearWater;
        r.y=abs(r.y);
        r=normalize(r+vec3(.014*swell.x,.091*swell.y,.012*swell.x));
    }
    int index=int(Clock.y);
    vec3 c=vec3(.012,.029,.09);
    if(!sea) {
        c=memory(index,r);
        if(Clock.z>.933333)
            c=mix(c,memory((index+1)%24,r),smoothstep(.933333,1.,Clock.z));
    }
    c=boundary(r,c);
    if (Surge>0.) c=storm(r,c);
    if(sea) {
        vec2 drift=spin(-.59)*(p+swell)+vec2(.099,-.049)*t;
        vec3 q=vec3(drift*vec2(.047,.086),.013*t);
        float stream=cloud(q*.82+vec3(3.7,.7,.006*t));
        q.xy+=vec2(stream*1.05,stream*1.48);
        float mist=cloud(q);
        float dust=cloud(3.15*q+.74*mist);
        vec3 haze=mix(vec3(.18,.058,.43),vec3(.026,.46,.79),smoothstep(.37,.63,stream));
        vec3 ocean=vec3(.008,.018,.069)+haze*smoothstep(.18,.78,mist)*(.53+.76*dust);
        ocean+=vec3(.29,.68,.89)*glow(mist-.65,.075)*smoothstep(.48,.72,dust)*.52;
        vec2 field=drift*.91+vec2(stream,mist)*.36;
        vec3 points=sparks(field,footprint)+.72*sparks(spin(1.71)*field*2.31+5.7,footprint*2.31);
        ocean+=points*(1.5+mist)*(1.-smoothstep(.24,1.5,footprint));
        float edge=smoothstep(0.,.14,r.y);
        float reflection=mix(.64,.19,smoothstep(.025,.65,r.y));
        c=mix(c*.76,c*reflection+ocean*(.92+.22*ripple),edge);
    }
    fragColor=vec4(c,1.);
}
