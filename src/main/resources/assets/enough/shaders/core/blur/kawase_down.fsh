#version 150

in vec2 TexCoord;

uniform sampler2D Sampler0;
uniform vec2 Resolution;
uniform float Offset;

out vec4 fragColor;

void main() {
    // Hardware bilinear-paired 7-tap Gaussian (equivalent to 11-tap kernel)
    vec2 stepUv = vec2(Resolution.x * Offset, 0.0);
    vec3 color = texture(Sampler0, TexCoord).rgb * 0.1668305005;
    color += (texture(Sampler0, TexCoord - stepUv * 1.4378235).rgb
            + texture(Sampler0, TexCoord + stepUv * 1.4378235).rgb) * 0.2730307473;
    color += (texture(Sampler0, TexCoord - stepUv * 3.3581660).rgb
            + texture(Sampler0, TexCoord + stepUv * 3.3581660).rgb) * 0.1227811909;
    color += (texture(Sampler0, TexCoord - stepUv * 5.0).rgb
            + texture(Sampler0, TexCoord + stepUv * 5.0).rgb) * 0.0207728116;
    fragColor = vec4(color, 1.0);
}
