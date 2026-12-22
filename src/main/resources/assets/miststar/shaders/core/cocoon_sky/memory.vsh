#version 150
in vec3 Position;
uniform mat4 SkyView;
uniform mat4 ProjMat;
uniform float Menu;
out vec3 worldRay;

void main() {
    gl_Position=vec4(Position.xy,.999999,1.);
    // 标题界面使用正交投影，直接按菜单镜头的视锥构造天空射线
    if (Menu>.5) {
        worldRay=mat3(SkyView)*vec3(Position.xy,1.);
        return;
    }
    vec3 viewRay=(inverse(ProjMat)*vec4(Position.xy,1.,1.)).xyz;
    worldRay=inverse(mat3(SkyView))*viewRay;
}
