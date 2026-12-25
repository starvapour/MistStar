#version 150
uniform sampler2D Sampler0;
uniform vec4 Area;
uniform float Phase;
in vec2 local;
in vec2 screen;
out vec4 fragColor;

void main() {
    float r=length(local);
    if (r>=1.) discard;
    // 围绕视界球外缘的广域爱因斯坦引力透镜折射：将后方方块、天空与星光沿切向与径向弯曲拉伸
    float wave=dot(local,vec2(cos(Phase),sin(Phase)));
    float orbit=dot(local,vec2(-sin(Phase),cos(Phase)));
    float well=exp(-pow((r-.36)/.28,2.))*(1.-smoothstep(.74,1.,r));
    float ring=r-.40-.014*wave-.012*sin(2.*Phase);
    float einstein=exp(-ring*ring*85.)*(1.-smoothstep(.76,1.,r));
    vec2 dir=r>1e-4?local/r:vec2(0.);
    vec2 tang=vec2(-dir.y,dir.x);
    vec2 shift=(dir*(.26*well+.14*einstein)+tang*(.065*orbit*well))*Area.zw;
    vec2 margin=.5/vec2(textureSize(Sampler0,0));
    vec3 col=vec3(texture(Sampler0,clamp(screen-shift*.93,margin,1.-margin)).r,
                  texture(Sampler0,clamp(screen-shift,margin,1.-margin)).g,
                  texture(Sampler0,clamp(screen-shift*1.07,margin,1.-margin)).b);
    // 暖金与淡青相对论焦散微辉，强化空间曲率边界感且边缘平滑回归正常画面
    float arc=pow(clamp(abs(wave)*1.25,0.,1.),2.5);
    float caustic=exp(-abs(ring)*72.)+.45*exp(-abs(ring+.065)*98.);
    col*=1.-.18*einstein;
    col+=mix(vec3(1.,.78,.46),vec3(.62,.88,1.),.35+.35*wave)*(.10*einstein+caustic*(.10+.45*arc))*(1.-smoothstep(.78,1.,r));
    fragColor=vec4(col,1.);
}
