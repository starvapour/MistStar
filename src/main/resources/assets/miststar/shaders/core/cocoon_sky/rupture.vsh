#version 150
in vec3 Position;
uniform vec4 Area;
out vec2 local;
out vec2 screen;

void main() {
    local=Position.xy;
    gl_Position=vec4(Area.xy+Position.xy*Area.zw,Position.z,1.);
    screen=gl_Position.xy*.5+.5;
}
