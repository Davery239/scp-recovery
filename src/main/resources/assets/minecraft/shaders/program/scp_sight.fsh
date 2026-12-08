#version 150

// SCP: Recovery - the red-dot sight's glass, seen while aiming down it.
// Inside the lens circle the picture stays sharp in the middle; towards the rim it bends (barrel warp), splits slightly
// into red and blue (chromatic aberration), picks up the lens coating's tint and darkens into the tube. A soft reflection
// streak slides across the glass with the gun's sway. Outside the circle the frame is untouched.

uniform sampler2D DiffuseSampler;
uniform vec2 InSize;
uniform vec2 Center;     // lens centre, 0..1 screen coordinates (y up)
uniform float Radius;    // lens radius, in screen heights
uniform float Strength;  // 0 = off (not aiming), 1 = full
uniform vec2 Glint;      // reflection offset, in lens radii

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 base = texture(DiffuseSampler, texCoord);
    if (Strength <= 0.001 || Radius <= 0.0) { fragColor = base; return; }

    float aspect = InSize.x / InSize.y;
    vec2 d = texCoord - Center;
    d.x *= aspect;                               // now in screen heights, so the lens is round
    float r = length(d) / Radius;                // 0 at the centre, 1 at the rim
    if (r >= 1.0) { fragColor = base; return; }

    // warp: the outer part of the glass bends the view, the middle stays true
    float edge = smoothstep(0.45, 1.0, r);
    float bend = 1.0 - 0.12 * edge * edge * Strength;
    vec2 dir = d * bend;
    vec2 back = vec2(dir.x / aspect, dir.y);

    // colour fringing grows towards the rim
    float split = 0.014 * edge * edge * Strength;
    float cr = texture(DiffuseSampler, Center + back * (1.0 + split)).r;
    float cg = texture(DiffuseSampler, Center + back).g;
    float cb = texture(DiffuseSampler, Center + back * (1.0 - split)).b;
    vec3 col = vec3(cr, cg, cb);

    // lens coating: a faint cool tint that only shows near the rim
    col = mix(col, col * vec3(0.86, 0.96, 1.06), edge * 0.55 * Strength);
    // the inside of the tube: a soft dark ring right at the edge
    col *= 1.0 - 0.6 * smoothstep(0.80, 1.0, r) * Strength;

    // reflection: a soft diagonal streak that drifts with the sway, strongest in the upper left of the glass
    vec2 g = d / Radius - (vec2(-0.35, 0.35) + Glint);
    float streak = exp(-pow(dot(g, normalize(vec2(1.0, 1.0))), 2.0) / 0.012) * exp(-dot(g, g) / 0.35);
    col += vec3(0.10, 0.12, 0.13) * streak * Strength;

    fragColor = vec4(mix(base.rgb, col, Strength), 1.0);
}
