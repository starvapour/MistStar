#version 150
in vec3 Position;
uniform mat4 SkyView;
uniform mat4 ProjMat;
out vec3 worldRay;

void main() {
    worldRay=Position;
    gl_Position=ProjMat*vec4(mat3(SkyView)*Position,1.);
    gl_Position.z-=.000003*gl_Position.w;
}
