#version 150

in vec3 Position;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Origin;
uniform float Age;
uniform float Layer;
out vec3 local;
out vec3 outward;
out vec3 flow;
const float TAU = 6.28318530718;
const float R = 8.3;

mat2 turn(float a) {
    return mat2(cos(a),sin(a),-sin(a),cos(a));
}

// 三股相邻磁力线共享一对足点，在拱顶向不同侧面分开
void loopTube(float id,float u,float v,float pixel) {
    float group=floor(id/3.0), strand=mod(id,3.0)-1.0;
    float angle=group*2.39996323+Age*.037;
    float y=(group+.5)/12.0-1.0;
    float r=sqrt(1.0-y*y);
    vec3 n=vec3(cos(angle)*r,y,sin(angle)*r);
    vec3 east=vec3(-sin(angle),0.0,cos(angle));
    float skew=group*4.31+Age*.075;
    vec3 side=cos(skew)*east+sin(skew)*cross(n,east);
    vec3 across=cross(n,side);
    float phase=group*3.711+.64*Age;
    float h=(1.08+.61*sin(phase*.43)+.73*cos(group*5.1))+.51+.18*strand;
    float spread=1.53+.67*cos(phase*.51)+.10*strand;
    float a=u*TAU*.5, s=sin(a), c=cos(a);
    float winding=.24*sin(phase+u*7.0)+.145*strand+.085*sin(u*17.0-phase*1.3+strand*2.0);
    vec3 axis=normalize(n*R-side*(c*spread)+across*s*winding);
    float kink=.08*sin(u*21.0+phase*.43)*sin(u*13.0+phase+strand*3.1);
    vec3 center=axis*(R-.135+(h+.19*c+kink)*s);
    vec3 tangent=normalize(side*spread*s+n*h*c+across*(winding*c+.38*s*cos(phase+7.0*u)));
    vec3 radial=normalize(cross(across,tangent));
    outward=cos(v)*radial+sin(v)*cross(tangent,radial);
    float width=(strand==0.0?.068:.030)*(.57+.42*s+.14*sin(phase+u*21.0));
    float tube=max(width,pixel);
    local=center+outward*(tube*3.1+.05);
    flow=vec3(u,group+strand*.15,(width/tube)*(.65+.35*sin(phase*.8)));
}

// 三个不同倾角的闭合轨道，粒子脉冲沿管线运行
void ringTube(float i,float u,float v,float pixel) {
    float a=TAU*u;
    vec3 n=vec3(cos(a),0.0,sin(a));
    outward=n*cos(v)+vec3(0.0,sin(v),0.0);
    float width=i==0.0?.060:.035;
    float tube=max(width,pixel);
    local=n*(10.05+i*.64)+outward*tube*2.45;
    mat2 incline=turn(.35+i*.59);
    mat2 roll=turn(i*2.09+Age*(.032+.012*i));
    local.yz=incline*local.yz;
    outward.yz=incline*outward.yz;
    local.xz=roll*local.xz;
    outward.xz=roll*outward.xz;
    flow=vec3(u,i+30.0,width/tube);
}

void main() {
    float u=Position.x;
    float v=TAU*Position.y;
    if (Layer<1.5) {
        float a=u*TAU,b=(Position.y-.5)*TAU*.5;
        outward=vec3(cos(b)*cos(a),sin(b),cos(b)*sin(a));
        local=outward*(Layer<.5?R:13.2);
        flow=vec3(0.0);
    } else {
        float pixel=length(Origin)*.00089;
        if (Position.z<72.0) loopTube(Position.z,u,v,pixel);
        else ringTube(Position.z-72.0,u,v,pixel);
    }
    gl_Position=ProjMat*ModelViewMat*vec4(Origin+local,1.0);
}
