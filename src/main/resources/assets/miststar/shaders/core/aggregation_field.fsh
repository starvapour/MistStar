#version 150

uniform sampler2D Sampler0;
uniform vec2 Radius;
uniform float Phase;
uniform int Kind;
uniform int Capture;
in vec2 local;
out vec4 fragColor;

const float PI=3.14159265359;
float pixel;

float sat(float x) { return clamp(x,0.,1.); }
float sq(float x) { return x*x; }
float angle(vec2 p) { return atan(p.y,p.x==0. ? 1.e-7 : p.x); }
vec2 perp(vec2 p) { return vec2(-p.y,p.x); }
vec2 spin(vec2 p,float a) { return cos(a)*p+sin(a)*perp(p); }

// 四组格点一起散列，沿三个轴作平滑插值
vec4 noiseCells(vec4 a) {
    a=fract(a*.1031);
    a*=a+33.33;
    return fract(a*(a+a));
}

float n3(vec3 p) {
    vec3 f=fract(p);
    f=f*f*(3.-2.*f);
    float a=dot(floor(p),vec3(1.,37.,127.));
    vec4 corner=a+vec4(0.,1.,37.,38.);
    vec4 h=mix(noiseCells(corner),noiseCells(corner+127.),f.z);
    vec2 row=mix(h.xz,h.yw,f.x);
    return mix(row.x,row.y,f.y);
}

float mist(vec2 p,float t) {
    float s=sin(t), c=cos(t);
    vec2 uv=2.45*p+.29*vec2(s,c);
    float q=n3(vec3(uv+.8*vec2(s,c),1.8*c));
    float l=n3(vec3(uv.y-.7*c,2.*s,uv.x+1.62*q));
    uv+=vec2(1.8*l-.96,1.61*q-.86);
    return .47*n3(vec3(uv,4.+s))+.29*n3(vec3(2.15*uv.yx,2.8*c+2.*q))
          +.16*n3(vec3(4.6*uv.x,1.8*s,4.6*uv.y))+.08*n3(vec3(10.*uv.yx,4.*c));
}

// 屏幕空间向下为正，抓屏纹理向上为正
vec3 rear(vec2 delta,vec2 spread) {
    if (Capture==0) return vec3(0.);
    vec2 texel=1./vec2(textureSize(Sampler0,0));
    vec2 scale=Radius*vec2(1.,-1.);
    vec2 p=gl_FragCoord.xy*texel+delta*scale;
    vec2 lo=.5*texel, hi=1.-lo;
    vec3 rgb=texture(Sampler0,clamp(p,lo,hi)).rgb;
    if (Kind==2 || Kind==3) {
        rgb.r=texture(Sampler0,clamp(p-spread*scale,lo,hi)).r;
        rgb.b=texture(Sampler0,clamp(p+spread*scale,lo,hi)).b;
    }
    return rgb;
}

// 每个像素只检查所在格的尘点，尘点到格边前柔和淡出
float spark(vec2 field,float t,float scale,float seed,float strength,bool beams) {
    vec2 cell=field*scale+seed;
    vec4 rnd=noiseCells(dot(floor(cell),vec2(1.,173.))+vec4(0.,19.,46.,87.));
    float a=6.2831853*rnd.z;
    float lum=sq(.5+.5*sin(t+a));
    vec2 center=.22+.56*rnd.xy+.068*vec2(cos(t+a),sin(a-t));
    vec2 p=fract(cell)-center;
    float size=.009+.019*lum;
    float w=max(size,.52*pixel);
    vec2 d=p/(w*scale);
    float r=dot(d,d);
    float light=.34*exp(-.39*r)+1.3*exp(-5.3*r);
    if (beams && lum>.84)
        light+=.5*(exp(-.71*abs(d.x)-22.*abs(d.y))+exp(-1.08*abs(d.y)-15.*abs(d.x)));
    vec2 margin=abs(fract(cell)-.5);
    return light*lum*strength*size/w*(.65+.7*rnd.w)*(1.-smoothstep(.39,.5,max(margin.x,margin.y)));
}

// 双层光幕与近、中、远三层曲面空间架
vec3 lattice(vec2 p,float r,float t,out float opacity) {
    vec2 uv=spin(p,-.17*sin(2.*t)-.27);
    float u=uv.x,v=uv.y+.19*sin(4.*u+2.*t)+.06*sin(9.*u-3.*t)-.16*u;
    float beam=0.,edge=0.,mesh=0.;
    float mask=pow(sat((1.-r)*4.),1.4);
    for (int i=0;i<2;++i) {
        float h=float(i);
        float q=u+.065*sin(6.*v-3.*t+h)+v*.095;
        float curtain=v+.09*sin(6.*q+3.*t+h)+.16*h-.055;
        float rib=.5+.34*sin(29.*q+5.*t+1.6*sin(13.*q-4.*t))+.16*sin(62.*q-7.*t);
        float silk=.5+.5*sin(141.*q-9.*t+2.9*rib);
        edge+=(.4+.6*rib)*(1.45*exp(-83.*abs(curtain))+.29*exp(-66.*abs(curtain-.042)));
        beam+=exp(-abs(curtain)*(curtain<0.?2.7:12.))*(.19+.5*rib+.23*silk);
    }
    float dz=.104*sin(3.*u+2.*t)+.056*cos(4.*v-2.*t);
    for (int i=0;i<3;++i) {
        float h=float(i);
        float z=.34-.34*h+dz;
        float x=u*(1.+.123*h)+h*.046*sin(2.*t+v*2.6+.45*h)+.054*z*sin(v*5.+t);
        float y=v*(1.+.088*h)+h*.068*cos(t+u*2.3-.27*h)+.063*z*cos(u*5.-2.*t);
        vec2 q=vec2(.76*x+.51*y+.033*sin(y*7.+3.*t),.82*y-.52*x+.038*sin(5.*x-2.*t));
        vec2 d=abs(fract(4.*q+.5+vec2(.12*sin(t),-.15*cos(t)))-.5);
        float width=48.-8.*h;
        float chain=exp(-width*d.x)+exp(-width*d.y)+2.*exp(-156.*dot(d,d));
        mesh+=chain*(.56+.3*cos(7.*x-4.*t))*(i==0?1.:i==1?.38:.18)*(.89+.22*(.34+z));
    }
    float dust=spark(spin(p,.6*sin(t)),5.*t,6.3,3.,1.,true)
              +spark(spin(p,.54*cos(t)),5.*t,4.65,18.,1.,true);
    opacity=.42*mask;
    return mask*(vec3(.11,.59,1.)*(beam+.2)+vec3(.71,.93,1.)*.88235*(edge+mesh))
           +vec3(.68,.91,1.)*dust*(1.-smoothstep(.82,.9,r));
}

// 收束与弥漫各占两秒，雾的密度同步改变红移和折射
vec3 redCloud(vec2 p,float r,float t,out float opacity) {
    float scale=.725-.239*cos(3.*t+.72);
    vec2 uv=p/scale;
    float turbulence=mist(uv,t);
    float gas=r/scale+.54*(.54-turbulence);
    float taper=sat((1.-r)*6.);
    float alpha=pow(sat((1.03-gas)*1.82),1.24)*taper;
    float haze=(.22+1.83*sq(turbulence))*alpha;
    float fleck=.5+.5*sin(26.*turbulence+4.*gas-3.*t);
    float radiance=.79*exp(-27.*gas*gas)+.16*fleck*fleck*fleck;
    float bend=exp(-10.*sq(gas-.63))*taper;
    vec2 shift=.206*bend*p;
    float twist=.089*bend*sin(2.*t+angle(p));
    opacity=.83*alpha;
    vec3 bg=rear(shift+twist*perp(p),.048*shift)*(1.-opacity)*(1.-vec3(0.,.28,.32)*bend);
    float heat=max(0.,turbulence-.54)*3.8;
    float dust=spark(spin(uv,-t),4.*t,6.,41.,.53,false)+spark(spin(uv,-2.*t),4.*t,5.,72.,.53,false);
    return bg+(vec3(246,10,31)*1.08*haze+vec3(103,20,42)*haze*heat*heat
               +vec3(102,43,51)*radiance*alpha+vec3(64,0,9)*bend)/255.
           +vec3(1.,.16,.14)*dust*sq(sin(PI*sat((r/scale-.09)/.871)));
}

// 四维晶体由独立几何层绘制，此处只处理背后的蓝移透镜
vec3 blueLens(vec2 p,float r,float t,out float opacity) {
    float a=angle(p);
    float dr=r-.692-.058*cos(3.*t+2.*a);
    float bend=exp(-33.*dr*dr)*sat((1.-r)*9.);
    vec2 shift=-.27*bend*p;
    opacity=.24*bend;
    return rear(shift+.083*bend*sin(a-2.*t)*perp(p),.048*shift)*(1.-opacity)
           +vec3(17,70,237)*(.45*bend+.16*exp(-3.*r*r))/255.;
}

// 两翼共享一个连续的投影逆变换，盘面绕竖轴公转，视界只轻微浮动
vec3 horizon(vec2 p,float t,out float opacity) {
    vec2 q=p-vec2(.048*sin(2.*t),.083*cos(2.*t));
    float rad=length(q), arg=angle(q);
    float rim=rad-.292-.012*sin(4.*t);
    if (rim<0.) {
        opacity=1.;
        return vec3(.8/255.);
    }
    float arch=exp(-8.6*sq(q.x));
    float middle=-.08*arch+.011*sin(3.*t+9.*q.x)+.006*cos(8.*q.x-4.*t);
    vec2 plane=vec2(q.x,(q.y-middle)/(.294+.319*arch));
    float well=exp(-sq((rad-.405)/.216));
    float einstein=exp(-sq((rim-.047)/.068));
    float shift=(.192*well+.127*einstein)/rad;
    float orbit=.058*well*sin(2.*t+4.*q.x);
    float flick=.47+.53*sq(.5+.5*cos(2.*arg+.34*sin(3.*t)));
    float ray=exp(-147.*abs(rim-.005))+(.23+.27*flick)*exp(-186.*abs(rim-.039));
    float rr=length(plane), back=0., absorb=0.;
    if (rr<1.2) {
        float az=angle(plane)-2.*t;
        float z=rr-.042*sin(3.*az)-.022*cos(5.*az-t)-.013*sin(8.*az+t);
        float glow=exp(-sq((z-.643)/.234));
        for (int i=0;i<6;++i) {
            float strand=float(i);
            float dist=z-.45-strand*.075-.021*sin(2.*az-t+strand*2.1);
            float width=.025+.012*sin(3.*az+2.*strand);
            absorb=max(absorb,sat(.5+min(58.,.9/pixel)*(width-abs(dist))));
        }
        float hot=pow(max(0.,.5+.5*cos(az+rr*1.7)),9.);
        back=glow*(.62+.24*cos(4.*az)+.86*hot)*sat((1.2-rr)*6.);
    }
    vec3 tint=vec3(.9,.94,1.)+vec3(.1,.015,-.21)*cos(arg+.16*sin(2.*t));
    vec3 col=rear(p*shift+perp(p)*orbit,vec2(0.))*(1.-.56*well);
    col+=tint*(144.*back+119.*exp(-10.*abs(rim))+373.*ray*flick)/255.;
    col=col*(1.-.99*absorb)+absorb*vec3(2,3,4)/255.;
    col+=tint*exp(-118.*abs(rim-.016))*(130./255.);
    opacity=1.-(1.-.56*well)*(1.-.99*absorb);
    return col;
}

// 每次仅占据一条轨道。两点在同一刻跃迁，不在离开的轨道保留影像。
float orbitalRadius(float t) {
    float tick=t*(120./PI);
    return .486+.128*smoothstep(18.,19.,tick)-.206*smoothstep(51.,52.,tick)
               +.122*smoothstep(77.,78.,tick)-.099*smoothstep(96.,97.,tick)
               +.178*smoothstep(131.,132.,tick)-.191*smoothstep(152.,153.,tick)
               +.146*smoothstep(187.,188.,tick)-.078*smoothstep(219.,220.,tick);
}

// 俯角与原来的水平公转不变。微扰只改变当下的投影，双核仍分列竖轴两侧。
vec3 twin(float t,float side,float radius) {
    float a=.36+2.*t;
    vec2 xz=radius*side*vec2(cos(a),sin(a));
    xz+=.011*vec2(sin(43.*t+side+sin(11.*t)),cos(31.*t-side+sin(17.*t)));
    return vec3(xz.x,.42262*xz.y,.91)*(3.2/(3.2-xz.y*.9063));
}

vec3 pulseCore(vec2 p,vec3 center,float t,float side,float pulse) {
    vec2 q=(p-center.xy)/center.z;
    // 六次同步呼吸上叠加两组错相的短促明暗变化。所有衰减都以光点中心为峰值。
    float flicker=.88+.095*sin(37.*t+1.8*sin(9.*t)+side)
                     +.065*cos(53.*t+1.3*cos(17.*t)-side*1.6);
    float width=max(.070+.018*pulse,min(.15,.68*pixel/center.z));
    float d2=dot(q,q)/sq(width);
    vec3 core=vec3(.82,.46,.98)*exp(-d2);
    vec3 halo=vec3(.49,.078,1.)*(.56*exp(-.25*d2)+.17*exp(-.085*d2));
    return (core+halo)*flicker*(.85+.28*pulse);
}

vec2 kink(float stepNo,float strand,float phase,vec2 axis,float t) {
    float s=stepNo/22., wave=sin(s*PI);
    float wobble=wave*(.066*sin(stepNo*12.51+t*11.+strand)+.054*sin(stepNo*6.81-t*17.+strand*2.));
    return axis.yx*wobble+vec2(.021*sin(2.31*stepNo+13.*t+strand),
            .019*cos(2.719*stepNo-18.*t)+.045*sin(s*9.+phase)*wave)*min(stepNo,1.);
}

// 只求靠近当前片元的放电段，避免逐像素遍历整条折线
vec3 arcs(vec2 p,vec2 left,vec2 right,float t) {
    vec3 col=vec3(0.);
    float width=max(.008,pixel*.6);
    for (int i=0;i<14;++i) {
        float h=float(i), phase=h*4.51+t*(11.+h);
        float glow=cos(phase);
        if (glow<-.8) continue;
        float a=h*2.399+t*float(1+i%3)+.4*glow;
        vec2 axis=vec2(cos(a),sin(a));
        vec2 start=i%2==0?right:left;
        vec2 delta=(.65+.18*sin(t*2.+h))*axis-start;
        float d2=max(dot(delta,delta),.0001);
        vec2 q=p-start;
        float s=sat(dot(q,delta)/d2);
        vec2 offset=q-s*delta;
        if (dot(offset,offset)>.052) continue;
        vec2 n=perp(delta)*inversesqrt(d2);
        float k=s*22., j=min(floor(k),21.);
        vec2 a0=kink(j,h,phase,axis,t);
        vec2 a1=kink(j+1.,h,phase,axis,t);
        vec2 bend=mix(a0,a1,k-j);
        // 把位移投影至放电方向的法线，折线在每个分段接点连续
        float dist=length(offset-n*dot(n,bend));
        float energy=pow(.5+.5*glow,1.6)*(1.-s*s)*(.38+.54*min(1.,s*5.));
        float white=exp(-sq(dist/width)*1.8);
        float violet=exp(-sq(dist/(width+.013)));
        float branch=fract(k*.2);
        float trail=exp(-sq((dist-.065*branch)/width)*2.)*sq(1.-branch);
        col+=energy*(.008/width)*(vec3(.75,.63,.91)*white+vec3(.27,.115,.45)*(violet+.5*trail));
    }
    return col;
}

vec3 polar(vec2 p,float r,float t) {
    float haze=.51+.18*sin(p.x*10.+t*2.+sin(p.y*8.-t*4.))+.16*sin(p.y*13.-p.x*9.-t*3.)
              +.1*sin(31.*p.x+21.*p.y+t*5.)+.05*sin(51.*p.x-53.*p.y-t*3.);
    float cloud=1.15*sq(haze+.55*mist(p,t)-.18)*exp(-2.8*r*r)*(1.-sq(r*r));
    float radius=orbitalRadius(t);
    vec3 a=twin(t,-1.,radius), b=twin(t,1.,radius);
    float pulse=pow(max(0.,.5+.5*cos(t*6.)),3.);
    vec2 dust=p*vec2(1.,1.48);
    float specks=spark(spin(dust,-t),3.*t,14.,12.,.54,false)
                +spark(spin(dust,-2.*t),-3.*t,11.,31.,.41,false)
                +spark(spin(dust,t),2.*t,8.,45.,.38,false);
    vec3 light=vec3(.408,.059,1.)*cloud+vec3(.59,.23,1.)*specks*(1.-smoothstep(.45,.91,length(dust)));
    return light+pulseCore(p,a,t,-1.,pulse)+pulseCore(p,b,t,1.,pulse)+arcs(p,a.xy,b.xy,t);
}

void main() {
    pixel=max(.0001,max(length(dFdx(local)),length(dFdy(local))));
    float r=length(local);
    if (r>=1. || Kind<1 || Kind>5) discard;
    float fade=sat((1.-r)*(Kind==4?6.:10.));
    float opacity=0.;
    vec3 color;
    if (Kind==1) {
        color=lattice(local,r,Phase,opacity);
        color+=rear(vec2(0.),vec2(0.))*(1.-opacity);
    } else if (Kind==2) {
        color=redCloud(local,r,Phase,opacity);
    } else if (Kind==3) {
        color=blueLens(local,r,Phase,opacity);
    } else if (Kind==4) {
        color=horizon(local,Phase,opacity);
    } else {
        color=polar(local,r,Phase)+rear(vec2(0.),vec2(0.));
    }
    // 未抓屏时把发光和消光统一换算为常规直通 alpha，避免绘出黑色底盘
    if (Capture==0) {
        float alpha=sat(max(opacity,max(color.r,max(color.g,color.b))));
        if (alpha<.001) discard;
        fragColor=vec4(color/alpha,alpha*fade);
    } else {
        fragColor=vec4(color,fade);
    }
}
