// WebGL 1 uses the same GLSL ES 1.00 programs as Android UniverseRenderer.
const SKY_VERTEX = `
attribute vec2 corner;
uniform mediump vec4 aperture;
varying mediump vec2 uv;
void main() {
    uv = corner * aperture.xy;
    gl_Position = vec4(corner, 0.0, 1.0);
}
`;

const SKY_FRAGMENT = `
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
`;

const STAR_VERTEX = `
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
`;

const STAR_FRAGMENT = `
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
`;

let geometry: Promise<ArrayBuffer> | undefined;

export function loadStars() {
  geometry ??= new Promise<ArrayBuffer>((resolve, reject) => {
    const worker = new Worker(new URL('./universe.worker.ts', import.meta.url), {type:'module'});
    const done = () => { worker.terminate(); clearTimeout(timeout); };
    const failed = () => { done(); reject(new Error('Universe unavailable')); };
    const timeout = setTimeout(failed, 10000);
    worker.onmessage = e => {
      if (!(e.data instanceof ArrayBuffer) || e.data.byteLength !== 48000 * 48) return failed();
      done();
      resolve(e.data);
    };
    worker.onmessageerror = worker.onerror = failed;
  }).catch(error => { geometry = undefined; throw error; });
  return geometry;
}

const shell = 2.35 * 1.015;
const focal = Math.sqrt(7.6**2 - shell**2) / shell;
const refDiameter = 844 / (Math.tan(Math.PI * 22 / 180) * focal);
const ringSin = Math.sin(Math.PI * .42), ringCos = Math.cos(Math.PI * .42);

export function renderer(gl: WebGLRenderingContext, data: ArrayBuffer) {
  function program<U extends string>(vertex: string, fragment: string, attrs: string[], uniformNames: U[]) {
    const id = gl.createProgram();
    if (!id) throw new Error('Unavailable GL program');
    function shader(stage: number, source: string) {
      const part = gl.createShader(stage);
      if (!part) throw new Error('Unavailable GL shader');
      gl.shaderSource(part, source);
      gl.compileShader(part);
      gl.attachShader(id, part);
      gl.deleteShader(part);
    }
    shader(gl.VERTEX_SHADER, vertex);
    shader(gl.FRAGMENT_SHADER, fragment);
    attrs.forEach((a,i) => gl.bindAttribLocation(id, i, a));
    gl.linkProgram(id);
    if (!gl.getProgramParameter(id, gl.LINK_STATUS)) throw new Error('GL link failed');
    const u = {} as Record<U,WebGLUniformLocation>;
    for (const name of uniformNames) {
      const loc = gl.getUniformLocation(id, name);
      if (loc === null) throw new Error('Missing universe uniform');
      u[name] = loc;
    }
    return { id, u };
  }

  function upload(bytes: ArrayBuffer | Int8Array) {
    const id = gl.createBuffer();
    if (!id) throw new Error('Unavailable GL buffer');
    gl.bindBuffer(gl.ARRAY_BUFFER, id);
    gl.bufferData(gl.ARRAY_BUFFER, bytes, gl.STATIC_DRAW);
    return id;
  }

  const sky = program(SKY_VERTEX, SKY_FRAGMENT, ['corner'],
    ['aperture','horizon','blue','gold','rose','ringNormal']);
  const stars = program(STAR_VERTEX, STAR_FRAGMENT, ['p0','p1','p2','p3','c0','c1','c2','c3'],
    ['weights','basis','camera','state','touch']);
  const triangle = upload(new Int8Array([-1,-1, 3,-1, -1,3]));
  const particles = upload(data);
  for (let i = 0; i < 4; i++) {
    gl.enableVertexAttribArray(i);
    gl.enableVertexAttribArray(4 + i);
    gl.vertexAttribPointer(i, 4, gl.SHORT, true, 48, i * 8);
    gl.vertexAttribPointer(4 + i, 3, gl.UNSIGNED_BYTE, true, 48, 32 + i * 4);
  }
  gl.blendFunc(gl.DST_ALPHA, gl.ONE);
  if (gl.getError() !== gl.NO_ERROR) throw new Error('GL setup failed');

  let cx = 1, sx = 0, cy = 1, sy = 0, zoom = 7.6;
  function planet(location: WebGLUniformLocation, phase: number, orbit: number, tilt: number, size: number) {
    const x = Math.cos(phase) * orbit, z = Math.sin(phase) * orbit;
    const y = z * tilt, z1 = cy * z - sy * x, z2 = sx * y + cx * z1;
    const scale = focal / (zoom - z2);
    gl.uniform3f(location, (cy * x + sy * z) * scale,
      (cx * y - sx * z1 - .12 * z2 / zoom) * scale, size * scale);
  }

  return function draw(time: number, w: Float32Array, level: number, x: number, y: number,
                       distance: number, u: number, v: number, strength: number, ignition: number) {
    const size = gl.drawingBufferWidth;
    const radius = size * .44;
    cx = Math.cos(x); sx = Math.sin(x); cy = Math.cos(y); sy = Math.sin(y); zoom = distance;
    const hole = .46 * w[1], ring = w[1] * focal / zoom;
    gl.viewport(0,0,size,size);
    gl.disable(gl.BLEND);
    gl.useProgram(sky.id);
    gl.uniform4f(sky.u.aperture, 1/.88, 1/.88, .8 / radius, ignition * (.34 + .25 * level));
    gl.uniform3f(sky.u.horizon, hole * focal / Math.sqrt(zoom**2 - hole**2), .495 * ring, .03 * ring);
    planet(sky.u.blue, time * .45, 1.05 * w[0], .25, .055 * w[0]);
    planet(sky.u.gold, time * .28 + 2.1, 1.55 * w[0], -.32, .082 * w[0]);
    planet(sky.u.rose, time * .19 + 4.2, 1.92 * w[0], .18, .045 * w[0]);
    gl.uniform3f(sky.u.ringNormal, sy * ringCos, -cx * ringSin - sx * cy * ringCos,
      -sx * ringSin + cx * cy * ringCos);
    gl.bindBuffer(gl.ARRAY_BUFFER, triangle);
    gl.vertexAttribPointer(0, 2, gl.BYTE, false, 0, 0);
    gl.drawArrays(gl.TRIANGLES, 0, 3);

    const count = Math.max(1800, Math.min(48000, Math.floor(.68 * radius * radius)));
    const pixelRatio = (2 * radius / refDiameter) * Math.sqrt(48000 / count);
    gl.enable(gl.BLEND);
    gl.useProgram(stars.id);
    gl.uniform4fv(stars.u.weights, w);
    gl.uniform4f(stars.u.basis, cx, sx, cy, sy);
    gl.uniform4f(stars.u.camera, .88*focal, .88*focal, zoom, 14.5 * pixelRatio);
    gl.uniform4f(stars.u.state, time, ignition, level, hole);
    gl.uniform3f(stars.u.touch, u, v, strength);
    gl.bindBuffer(gl.ARRAY_BUFFER, particles);
    gl.vertexAttribPointer(0, 4, gl.SHORT, true, 48, 0);
    gl.drawArrays(gl.POINTS, 0, count);
  };
}
