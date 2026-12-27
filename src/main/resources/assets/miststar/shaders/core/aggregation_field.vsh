#version 150
in vec3 Position;
uniform vec4 Area;
out vec2 local;

void main() {
    local=vec2(Position.x,-Position.y);
    gl_Position=vec4(Area.xy+Position.xy*Area.zw,Position.z,1.);
}
