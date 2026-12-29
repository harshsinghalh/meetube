package com.newtube.mobile.ui.hable;

import java.nio.ByteBuffer;

import static android.opengl.GLES20.*;

/**
 * Cosmos Orb on an RGBA8888 surface. The host owns a dedicated EGL context.
 * Only uniforms change during animation. The shell and small opaque bodies
 * are analytic projections, so the transparent surface needs no depth buffer.
 */
final class UniverseRenderer {
    private static final float SHELL = (float) (UniverseParticles.RADIUS * 1.015);
    // The reference camera at 7.6 fits exactly inside the circular aperture.
    private static final float FOCAL = (float) Math.sqrt(7.6 * 7.6 - SHELL * SHELL) / SHELL;
    // A 44° camera in the 844 CSS-pixel mobile view. Device pixel ratio
    // cancels because the HTML scales both viewport and sprites by it.
    private static final float REFERENCE_DIAMETER = (float) (844 / (Math.tan(Math.toRadians(22)) * FOCAL));
    private static final float RING_SIN = (float) Math.sin(Math.PI * .42);
    private static final float RING_COS = (float) Math.cos(Math.PI * .42);

    private static final String SKY_VERTEX = """
            attribute vec2 corner;
            uniform mediump vec4 aperture;
            varying mediump vec2 uv;
            void main() {
                uv = corner * aperture.xy;
                gl_Position = vec4(corner, 0.0, 1.0);
            }
            """;

    private static final String SKY_FRAGMENT = """
            precision mediump float;
            uniform mediump vec4 aperture;
            uniform vec3 horizon;
            uniform vec3 blue, gold, rose, ringNormal;
            varying mediump vec2 uv;

            float disc(float r, float d) {
                return 1.0 - smoothstep(r - aperture.z, r + aperture.z, d);
            }

            void main() {
                float d = length(uv);
                float alpha = disc(1.0, d);
                vec3 c = mix(vec3(11.,18.,32.), vec3(6.,9.,19.), smoothstep(0.,.65,d));
                c = mix(c, vec3(3.,4.,12.), smoothstep(.65,1.,d)) / 255.;

                if (horizon.x > 0.0) {
                    c *= 1.0 - disc(horizon.x, d);
                    float ring = disc(horizon.z, abs(d - horizon.y));
                    c += vec3(.92 * ring * min(1.0, horizon.z / aperture.z));
                }

                if (gold.z > 0.0) {
                    vec3 amber = vec3(1.,.820,.4);
                    vec2 delta = uv - gold.xy;
                    float plane = dot(delta, ringNormal.xy);
                    float radial = length(vec3(delta, plane / max(.075, abs(ringNormal.z))));
                    float band = disc(.35 * gold.z, abs(radial - 1.75 * gold.z));
                    float visibility = min(1., gold.z / aperture.z);
                    c = mix(c, vec3(.376,.647,.98), disc(blue.z, length(uv - blue.xy)) * visibility);
                    c = mix(c, amber, disc(gold.z, length(delta)) * visibility);
                    c = mix(c, amber, band * .45 * visibility);
                    c = mix(c, vec3(.925,.282,.6), disc(rose.z, length(uv - rose.xy)) * visibility);
                }

                // Dot of view ray and normal at the first sphere intersection.
                float incidence = sqrt(max(0., (1. - d*d) / (1. + .1095*d*d)));
                float fresnel = pow(max(0.,1. - incidence), 4.2);
                c += vec3(.0437,.2232,.9216) * fresnel * aperture.w;
                gl_FragColor = vec4(min(c, vec3(1.)) * alpha, alpha);
            }
            """;

    private static final String STAR_VERTEX = """
            attribute vec4 p0, p1, p2, p3;
            attribute vec3 c0, c1, c2, c3;
            uniform vec4 weights, basis, camera, state;
            uniform vec3 touch;
            varying mediump vec4 star;

            void main() {
                float time = state.x;
                float ignition = state.y;
                float level = state.z;
                float phase = p1.w * 6.2831853;
                vec3 p = 4.0 * (p0.xyz*weights.x + p1.xyz*weights.y
                              + p2.xyz*weights.z + p3.xyz*weights.w);
                vec3 rgb = c0*weights.x + c1*weights.y + c2*weights.z + c3*weights.w;
                float angle = time * (p2.w + weights.y * .55) * .65;
                float s = sin(angle), c = cos(angle);
                p.xz = mat2(c, -s, s, c) * p.xz;

                float breath = sin(time*.7 + phase + length(p)*1.4) * .032;
                p += normalize(p + vec3(.0001)) * breath;
                p *= 1.0 + sin(time*1.35 + phase*.25) * .045 * weights.w;
                if (touch.z > .001) {
                    vec3 delta = vec3(touch.xy, .4) - p;
                    float influence = exp(-length(delta)*1.35) * touch.z;
                    vec3 dir = normalize(delta + vec3(.001));
                    vec3 swirl = cross(dir, vec3(0.,1.,0.));
                    p += (dir*.24 + swirl*.18) * influence;
                    rgb = mix(rgb, vec3(.38,.65,.98), influence*.55);
                }
                float doppler = clamp(1.0 - p.x*.65, .45, 2.2);
                rgb *= mix(1.0, doppler, weights.y);
                p *= (.15 + .85*ignition) * (1.0 + level*.038);

                // Three.js XYZ rotation with zero roll, then perspective.
                p.xz = mat2(basis.z, -basis.w, basis.w, basis.z) * p.xz;
                p.yz = mat2(basis.x, basis.y, -basis.y, basis.x) * p.yz;
                float depth = max(.8, camera.z - p.z);
                p.y -= .12 * p.z / camera.z;
                gl_Position = vec4(p.xy * camera.xy, 0., depth);

                float twinkle = .78 + .22 * sin(time*2.4 + phase*6.0);
                float diameter = p0.w * 5.2 * camera.w * twinkle * (1. + level*.15) / depth;
                // Preserve energy for subpixel stars instead of letting the
                // hardware round them up to a hard, flickering single pixel.
                gl_PointSize = max(2., diameter);
                float coverage = diameter / gl_PointSize;
                float fade = 1. - smoothstep(.75,1.18, length(p) / 2.35);
                float horizon = state.w;
                if (horizon > 0.) {
                    float front = sqrt(max(0., horizon*horizon - dot(p.xy,p.xy)));
                    if (p.z < front && length(p.xy)*camera.z < horizon*depth) fade = 0.;
                }
                star = vec4(rgb, fade*twinkle*ignition*.88*coverage*coverage);
            }
            """;

    private static final String STAR_FRAGMENT = """
            precision mediump float;
            varying mediump vec4 star;
            void main() {
                vec2 uv = gl_PointCoord - vec2(.5);
                float d2 = dot(uv,uv);
                float core = exp(-18.*d2);
                float halo = (1. - smoothstep(0.,.5,sqrt(d2))) * .45;
                vec3 c = min(vec3(1.), star.rgb * (.9 + core*.7));
                float light = min(1., (core + halo)*star.a) * (1. - step(.25,d2));
                gl_FragColor = vec4(c * light, 0.);
            }
            """;

    private final int[] buffers = new int[2];
    private final int[] status = new int[1];
    private int sky, stars, aperture, horizon, blue, gold, rose, ringNormal;
    private int shape, basis, camera, state, touch;

    void init() {
        sky = program(SKY_VERTEX, SKY_FRAGMENT, "corner");
        aperture = uniform(sky, "aperture");
        horizon = uniform(sky, "horizon");
        blue = uniform(sky, "blue");
        gold = uniform(sky, "gold");
        rose = uniform(sky, "rose");
        ringNormal = uniform(sky, "ringNormal");

        stars = program(STAR_VERTEX, STAR_FRAGMENT, "p0", "p1", "p2", "p3", "c0", "c1", "c2", "c3");
        shape = uniform(stars, "weights");
        basis = uniform(stars, "basis");
        camera = uniform(stars, "camera");
        state = uniform(stars, "state");
        touch = uniform(stars, "touch");

        glGenBuffers(2, buffers, 0);
        ByteBuffer triangle = ByteBuffer.allocateDirect(6);
        triangle.put(new byte[]{-1,-1, 3,-1, -1,3}).rewind();
        upload(buffers[0], triangle);
        upload(buffers[1], UniverseParticles.data());
        // Eight attributes fit even the ES 2.0 minimum. Only binding 0 is
        // reused by the backdrop. Other attributes stay bound to this VBO.
        for (int i = 0; i < 4; i++) {
            glEnableVertexAttribArray(i);
            glEnableVertexAttribArray(4 + i);
            glVertexAttribPointer(i, 4, GL_SHORT, true, UniverseParticles.STRIDE, i * 8);
            glVertexAttribPointer(4 + i, 3, GL_UNSIGNED_BYTE, true, UniverseParticles.STRIDE, 32 + i * 4);
        }
        glDisable(GL_DEPTH_TEST);
        glClearColor(0, 0, 0, 0);
        glBlendFunc(GL_DST_ALPHA, GL_ONE);
        int error = glGetError();
        if (error != GL_NO_ERROR) throw new IllegalStateException("Universe GL setup " + error);
    }

    private static void upload(int id, ByteBuffer buffer) {
        glBindBuffer(GL_ARRAY_BUFFER, id);
        glBufferData(GL_ARRAY_BUFFER, buffer.remaining(), buffer, GL_STATIC_DRAW);
    }

    private int shader(int type, String source) {
        int id = glCreateShader(type);
        glShaderSource(id, source);
        glCompileShader(id);
        glGetShaderiv(id, GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) throw new IllegalStateException("Universe shader " + glGetShaderInfoLog(id));
        return id;
    }

    private int program(String vertex, String fragment, String... names) {
        int id = glCreateProgram();
        int v = shader(GL_VERTEX_SHADER, vertex), f = shader(GL_FRAGMENT_SHADER, fragment);
        glAttachShader(id, v);
        glAttachShader(id, f);
        glDeleteShader(v);
        glDeleteShader(f);
        for (int i = 0; i < names.length; i++) glBindAttribLocation(id, i, names[i]);
        glLinkProgram(id);
        glGetProgramiv(id, GL_LINK_STATUS, status, 0);
        if (status[0] == 0) throw new IllegalStateException("Universe link " + glGetProgramInfoLog(id));
        return id;
    }

    private static int uniform(int program, String name) {
        int location = glGetUniformLocation(program, name);
        if (location < 0) throw new IllegalStateException("Missing Universe uniform " + name);
        return location;
    }

    float density=1f;

    void draw(int width, int height, float seconds, float[] weights, float level,
              float rotationX, float rotationY, float zoom, float pointerX, float pointerY,
              float pointerStrength, float ignition) {
        if (width <= 0 || height <= 0) return;
        float radius = .44f * Math.min(width, height);
        float cx = (float) Math.cos(rotationX), sx = (float) Math.sin(rotationX);
        float cy = (float) Math.cos(rotationY), sy = (float) Math.sin(rotationY);
        float hole = .46f * weights[1], ringScale = weights[1] * FOCAL / zoom;
        glViewport(0, 0, width, height);
        glClear(GL_COLOR_BUFFER_BIT);
        glDisable(GL_BLEND);
        glUseProgram(sky);
        glUniform4f(aperture, width / (2 * radius), height / (2 * radius),
                .8f / radius, ignition * (.34f + .25f * level));
        glUniform3f(horizon, hole * FOCAL / (float) Math.sqrt(zoom * zoom - hole * hole),
                .495f * ringScale, .03f * ringScale);
        float visible = weights[0];
        planet(blue, seconds * .45, 1.05f * visible, .25f, .055f * visible, cx, sx, cy, sy, zoom);
        planet(gold, seconds * .28 + 2.1, 1.55f * visible, -.32f, .082f * visible, cx, sx, cy, sy, zoom);
        planet(rose, seconds * .19 + 4.2, 1.92f * visible, .18f, .045f * visible, cx, sx, cy, sy, zoom);
        glUniform3f(ringNormal, sy * RING_COS, -cx * RING_SIN - sx * cy * RING_COS,
                -sx * RING_SIN + cx * cy * RING_COS);
        glBindBuffer(GL_ARRAY_BUFFER, buffers[0]);
        glVertexAttribPointer(0, 2, GL_BYTE, false, 0, 0);
        glDrawArrays(GL_TRIANGLES, 0, 3);

        // A small orb needs fewer samples. Increase diameter by the square
        // root of the density ratio so total light stays stable on resize.
        int samples = Math.max(1800, Math.min(UniverseParticles.COUNT, (int) (.68f * radius * radius)));
        int count = Math.round(samples * density);
        float pixelRatio = (2 * radius / REFERENCE_DIAMETER)
                * (float) Math.sqrt((double) UniverseParticles.COUNT / count);
        glEnable(GL_BLEND);
        glUseProgram(stars);
        glUniform4f(shape, weights[0], weights[1], weights[2], weights[3]);
        glUniform4f(basis, cx, sx, cy, sy);
        glUniform4f(camera, 2 * radius * FOCAL / width, 2 * radius * FOCAL / height, zoom, 14.5f * pixelRatio);
        glUniform4f(state, seconds, ignition, level, hole);
        glUniform3f(touch, pointerX, pointerY, pointerStrength);
        glBindBuffer(GL_ARRAY_BUFFER, buffers[1]);
        glVertexAttribPointer(0, 4, GL_SHORT, true, UniverseParticles.STRIDE, 0);
        glDrawArrays(GL_POINTS, 0, count);
    }

    private static void planet(int location, double phase, float orbit, float tilt, float size,
                               float cx, float sx, float cy, float sy, float zoom) {
        float x = (float) Math.cos(phase) * orbit, z = (float) Math.sin(phase) * orbit;
        float y = z * tilt, z1 = cy * z - sy * x, z2 = sx * y + cx * z1;
        float scale = FOCAL / (zoom - z2);
        glUniform3f(location, (cy * x + sy * z) * scale,
                (cx * y - sx * z1 - .12f * z2 / zoom) * scale, size * scale);
    }
}
