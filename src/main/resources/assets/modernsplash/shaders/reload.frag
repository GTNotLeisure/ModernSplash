#version 330 core
uniform sampler2D scene;
uniform sampler2D logo;
uniform vec2 size;
uniform float aspect;
uniform float pixel;
uniform float fade;
uniform float progress;
uniform vec3 background;
uniform vec3 tint;
uniform vec3 border;
uniform vec3 track;
uniform vec3 fill;
out vec4 color;

void main() {
    vec2 position = vec2(gl_FragCoord.x, size.y - gl_FragCoord.y);
    float span = min(size.x * 0.75, size.y);
    vec3 rgb = background;
    if (fade < 1.0) {
        rgb = mix(texture(scene, gl_FragCoord.xy / size).rgb, background, max(0.15, fade));
    }
    float width = min(span, span * aspect * 0.25);
    vec2 uv = (position - 0.5 * size) / vec2(width, width / aspect) + 0.5;
    if (all(greaterThanEqual(uv, vec2(0))) && all(lessThan(uv, vec2(1)))) {
        vec4 artwork = texture(logo, uv);
        rgb = mix(rgb, artwork.rgb * tint, artwork.a * fade);
    }
    vec2 bar = position - vec2((size.x - span) * 0.5, round(size.y * 0.8325) - 5.0 * pixel);
    vec2 edge = min(bar, vec2(span, 10.0 * pixel) - bar);
    if (min(edge.x, edge.y) >= 0.0) {
        rgb = min(edge.x, edge.y) < pixel ? border : track;
        if (min(edge.x, edge.y) >= 2.0 * pixel && bar.x <= 2.0 * pixel + (span - 4.0 * pixel) * progress) rgb = fill;
    }
    color = vec4(rgb, 1.0);
}
