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
    float wave=dot(local,vec2(cos(Phase),sin(Phase)));
    float orbit=dot(local,vec2(-sin(Phase),cos(Phase)));
    float ring=r-.715-.022*wave-.024*sin(2.*Phase);
    float bend=exp(-ring*ring*68.)*(1.-smoothstep(.83,1.,r));
    vec2 shift=(local*(.155+.028*sin(Phase*2.))+
                vec2(-local.y,local.x)*(.036*orbit))*Area.zw*bend;
    vec2 margin=.5/vec2(textureSize(Sampler0,0));
    vec3 col=vec3(texture(Sampler0,clamp(screen-shift*.94,margin,1.-margin)).r,
                  texture(Sampler0,clamp(screen-shift,margin,1.-margin)).g,
                  texture(Sampler0,clamp(screen-shift*1.06,margin,1.-margin)).b);
    // 两段沿折射带移动的焦散，纯色天空和暗处也看得见。
    float arc=pow(clamp(abs(wave)*1.32,0.,1.),3.);
    float line=exp(-abs(ring)*65.)+.52*exp(-abs(ring+.083)*96.);
    col*=1.-.26*bend;
    col+=mix(vec3(.38,.36,1.),vec3(.27,.91,1.),.5+.5*wave)
        *(.16*bend+line*(.16+.94*arc));
    fragColor=vec4(col,1.);
}
