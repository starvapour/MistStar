#version 150
in vec3 Position;
uniform mat4 SkyView;
uniform mat4 ProjMat;
out vec3 worldRay;

void main() {
    gl_Position = vec4(Position.xy, 0.0, 1.0);
    vec3 viewRay = (inverse(ProjMat) * vec4(Position.xy, 1.0, 1.0)).xyz;
    worldRay = inverse(mat3(SkyView)) * viewRay;
}
