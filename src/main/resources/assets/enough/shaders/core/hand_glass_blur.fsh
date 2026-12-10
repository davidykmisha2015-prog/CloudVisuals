#version 150

uniform sampler2D Sampler0;
uniform vec2 TexelSize;
uniform vec2 Direction;
uniform float Radius;

in vec2 TexCoord;
out vec4 OutColor;

// Hardware bilinear-paired 9-tap Gaussian (mathematically equivalent to 15-tap kernel)
const float W0 = 0.1345983481;
const float WA = 0.2351025136;
const float WB = 0.1369730601;
const float WC = 0.0517783010;
const float W7 = 0.0088469514;

void main() {
    if (Radius < 0.01) {
        OutColor = texture(Sampler0, TexCoord);
        return;
    }

    vec4 color = texture(Sampler0, TexCoord) * W0;
    vec2 baseStep = Direction * TexelSize * max(Radius / 7.0, 0.42);

    vec2 dA = baseStep * 1.4584295;
    color += (texture(Sampler0, TexCoord + dA) + texture(Sampler0, TexCoord - dA)) * WA;

    vec2 dB = baseStep * 3.4039848;
    color += (texture(Sampler0, TexCoord + dB) + texture(Sampler0, TexCoord - dB)) * WB;

    vec2 dC = baseStep * 5.3518058;
    color += (texture(Sampler0, TexCoord + dC) + texture(Sampler0, TexCoord - dC)) * WC;

    vec2 d7 = baseStep * 7.0;
    color += (texture(Sampler0, TexCoord + d7) + texture(Sampler0, TexCoord - d7)) * W7;

    OutColor = color;
}
