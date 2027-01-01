#version 150

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform sampler2D Sampler0;

flat out vec3 eye;
out vec3 plane;
flat out float seconds;
flat out float activity;
flat out int kind;
flat out vec3 tint;
flat out vec2 centerUV;
flat out vec2 tileSize;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    eye = vec3(UV1, UV2.x) / 32.0;
    seconds = float(UV2.y) * 0.005;
    int state = int(round(255.0*Color.a));
    kind = state & 7;
    activity = float(state >> 3) / 31.;
    tint = Color.rgb;
    centerUV = UV0;
    if (kind == 2 || kind == 3) {
        // 法线通道记录内胆的角点和上下沿，光程从实际朝向相机的罐壁开始
        vec2 corner = sign(Normal.xy) * mix(vec2(2.46), vec2(4.46), greaterThan(abs(Normal.xy),vec2(.75)));
        plane = vec3(corner.x, Normal.z < 0. ? -5. : (kind == 3 ? 2.5 : 4.), corner.y);
        tileSize = exp2(round(abs(Normal.z)*16.0)-1.) / vec2(textureSize(Sampler0,0));
    } else {
        vec3 forward = normalize(eye);
        vec3 up = eye.x == 0.0 && eye.z == 0.0 ? vec3(0,0,1) : vec3(0,1,0);
        vec3 right = normalize(cross(up,forward));
        plane = 8.0 * (right*Normal.x + cross(forward,right)*Normal.y);
        tileSize = vec2(0.);
    }
}
