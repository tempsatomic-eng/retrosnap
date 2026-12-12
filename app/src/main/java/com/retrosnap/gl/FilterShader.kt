package com.retrosnap.gl

/**
 * GLSL ES 2.0 shader sources shared by the preview and the offscreen
 * full-resolution renderer. The colour math is intentionally identical in both
 * paths so the JPEG matches the viewfinder.
 */
object FilterShader {

    const val PREVIEW_VERTEX = """
        attribute vec2 aPosition;
        attribute vec2 aTexCoord;
        uniform vec2 uScale;
        varying vec2 vUv;
        void main() {
            vUv = aTexCoord;
            gl_Position = vec4(aPosition * uScale, 0.0, 1.0);
        }
    """

    const val OFFSCREEN_VERTEX = """
        attribute vec2 aPosition;
        attribute vec2 aTexCoord;
        varying vec2 vUv;
        void main() {
            vUv = aTexCoord;
            gl_Position = vec4(aPosition, 0.0, 1.0);
        }
    """

    private const val FILTER_HELPERS = """
        float retroHash(vec2 p) {
            p = fract(p * vec2(123.34, 456.21));
            p += dot(p, p + 45.32);
            return fract(p.x * p.y);
        }

        float lfHash(vec2 p, float seed) {
            return retroHash(p + vec2(seed * 37.1, seed * 17.7));
        }

        float lfNoise(vec2 p, float seed) {
            vec2 i = floor(p);
            vec2 f = fract(p);
            f = f * f * (3.0 - 2.0 * f);
            float a = lfHash(i, seed);
            float b = lfHash(i + vec2(1.0, 0.0), seed);
            float c = lfHash(i + vec2(0.0, 1.0), seed);
            float d = lfHash(i + vec2(1.0, 1.0), seed);
            return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
        }

        float lfFbm(vec2 p, float seed) {
            float value = 0.0;
            float amplitude = 0.5;
            for (int i = 0; i < 3; i++) {
                value += amplitude * lfNoise(p, seed + float(i) * 3.7);
                p *= 2.03;
                amplitude *= 0.5;
            }
            return value;
        }

        float lfR2(vec2 uv, float aspect) {
            vec2 p = (uv - 0.5) * vec2(aspect, 1.0);
            return dot(p, p) / max(0.25 * (aspect * aspect + 1.0), 0.0001);
        }

        vec2 lfWarp(vec2 uv, float aspect, float amount) {
            if (abs(amount) < 0.0001) return uv;
            float r2 = lfR2(uv, aspect);
            float k = amount * 0.32 * r2;
            return 0.5 + (uv - 0.5) * (1.0 - k);
        }

        vec2 rotateUv(vec2 uv, float degrees) {
            float a = radians(degrees);
            float s = sin(a);
            float c = cos(a);
            vec2 p = uv - 0.5;
            return vec2(c * p.x - s * p.y, s * p.x + c * p.y) + 0.5;
        }

        vec3 applyLargeFormat(vec3 c, vec2 uv) {
            if (uPlateParams.x < 0.5) return c;
            float seed = uSeed.x + uSeed.y * 1.7;
            float aspect = uPlateParams.z;

            if (uPlateA.y > 0.001) {
                vec2 p = (uv - 0.5) * vec2(aspect, 1.0) * 3.0 + vec2(4.7, 9.1);
                float n = lfFbm(p, seed);
                float n2 = lfFbm(p * 2.7 + vec2(19.0, 3.0), seed + 4.0);
                float s = smoothstep(0.52, 0.86, n * 0.7 + n2 * 0.3) * uPlateA.y;
                c = mix(c, c * vec3(0.90, 0.84, 0.70) + vec3(0.018, 0.012, 0.004), s);
            }

            if (uPlateA.x > 0.001) {
                vec2 p = (uv - 0.5) * vec2(aspect, 1.0) * 26.0 + vec2(7.7, 1.3);
                c *= 1.0 + (lfFbm(p, seed + 2.0) - 0.5) * 0.10 * uPlateA.x;
            }

            if (uPlateC.z > 0.001) {
                // A few long, soft folds; no torn edges or noisy overlay.
                vec2 p = uv - 0.5;
                float folds = 0.0;
                for (int i = 0; i < 3; i++) {
                    float fi = float(i);
                    float h = lfHash(vec2(fi * 7.3, 2.1), seed + 3.0);
                    float angle = (h - 0.5) * 1.15;
                    vec2 dir = vec2(cos(angle), sin(angle));
                    vec2 normal = vec2(-dir.y, dir.x);
                    float wobble = (lfNoise(
                        vec2(dot(p, dir) * 4.0 + fi, 1.0),
                        seed + fi
                    ) - 0.5) * 0.025;
                    float d = abs(dot(p, normal) + wobble);
                    float width = max(0.0008, uPlateParams.w * 0.55);
                    float line = 1.0 - smoothstep(width, width * 3.8, d);
                    float edge = 1.0 - smoothstep(
                        width * 2.2,
                        width * 6.0,
                        abs(d - width * 1.8)
                    );
                    folds += line * 0.55 + edge * 0.18;
                }
                float amount = folds * uPlateC.z;
                c *= 1.0 - amount * 0.075;
                c += amount * 0.026 * vec3(1.0, 0.96, 0.86);
            }

            if (uPlateC.w > 0.001) {
                // Delicate scuffs concentrated near corners/edges.
                float edge = smoothstep(0.30, 1.0, lfR2(uv, aspect));
                float n = lfFbm(
                    (uv - 0.5) * vec2(aspect, 1.0) * 17.0 + vec2(4.0, 11.0),
                    seed + 12.0
                );
                float scuff = smoothstep(0.55, 0.84, n) * edge;
                c = mix(
                    c,
                    c * vec3(0.90, 0.87, 0.80) + vec3(0.020),
                    scuff * uPlateC.w * 0.42
                );
            }

            if (uPlateB.x > 0.001) {
                float edge = smoothstep(0.25, 1.0, lfR2(uv, aspect));
                float clump = lfNoise((uv - 0.5) * vec2(aspect, 1.0) * 12.0 + vec2(31.0, 5.0), seed + 7.0);
                float sv = uPlateB.x * edge * (0.55 + 0.45 * clump);
                c = mix(c, c * vec3(0.70, 0.66, 0.60) + vec3(0.012), sv);
            }

            if (uPlateA.z > 0.001) {
                float acc = 0.0;
                for (int i = 0; i < 3; i++) {
                    float fi = float(i);
                    float h = lfHash(vec2(fi * 17.0, 3.0), seed);
                    float cx = 0.06 + 0.88 * h;
                    float wob = (lfNoise(vec2(uv.y * 3.0 + fi * 9.0, 1.0), seed + fi) - 0.5) * 0.05;
                    float d = abs(uv.x - cx - wob) * aspect;
                    float w = max(0.0006 + 0.0012 * h, uPlateParams.w * 0.75);
                    float ln = 1.0 - smoothstep(w * 0.5, w, d);
                    float fd = smoothstep(0.0, 0.10, uv.y) * smoothstep(0.0, 0.10, 1.0 - uv.y);
                    float br = step(0.35, lfNoise(vec2(uv.y * 18.0 + fi * 5.0, fi), seed + fi));
                    acc += ln * fd * br * (0.35 + 0.65 * h);
                }
                c = mix(c, vec3(0.92, 0.90, 0.84), acc * 0.5 * uPlateA.z * 0.55);
            }

            if (uPlateA.w > 0.001) {
                vec2 g = uv * vec2(aspect, 1.0) * 140.0;
                vec2 cell = floor(g);
                vec2 f = fract(g) - 0.5;
                vec2 j = (vec2(lfHash(cell + 1.7, seed), lfHash(cell + 4.3, seed)) - 0.5) * 0.7;
                float r = max(0.10 + 0.22 * lfHash(cell + 7.9, seed), 1.2 * uPlateParams.w * 140.0);
                float sp = 1.0 - smoothstep(r * 0.5, r, length(f - j));
                float pr = step(1.0 - uPlateA.w * 0.5, lfHash(cell + 9.1, seed));
                c = mix(c, vec3(0.06, 0.05, 0.04), sp * pr * (0.3 + 0.7 * lfHash(cell + 2.2, seed)) * 0.7);
            }

            if (uPlateB.y > 0.001) {
                float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
                float sweep = 0.5 + 0.5 * sin((uv.x * 1.6 - uv.y * 1.1 + 0.2) * 6.28318);
                float mask = smoothstep(0.50, 0.95, l) * (0.30 + 0.70 * sweep);
                vec3 metal = mix(vec3(0.80, 0.84, 0.93), vec3(1.0, 0.97, 0.88), l);
                c = mix(c, c * metal + vec3(0.025, 0.02, 0.015) * mask, uPlateB.y * mask);
            }

            if (uTlrA.y > 0.001) {
                float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
                vec3 shadows = c * vec3(0.92, 0.86, 1.12) + vec3(0.0, 0.004, 0.018);
                vec3 highlights = c * vec3(1.09, 0.99, 0.84) + vec3(0.018, 0.004, 0.0);
                vec3 shifted = mix(
                    shadows,
                    highlights,
                    smoothstep(0.22, 0.82, l)
                );
                shifted = (shifted - 0.5) * (1.0 + 0.18 * uTlrA.y) + 0.5;
                c = mix(c, shifted, uTlrA.y);
            }

            if (uTlrA.z > 0.001) {
                float l = clamp(dot(c, vec3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
                vec3 navy = vec3(0.012, 0.055, 0.145);
                vec3 mid = vec3(0.16, 0.42, 0.68);
                vec3 pale = vec3(0.78, 0.90, 0.97);
                vec3 blue = mix(navy, mid, smoothstep(0.0, 0.58, l));
                blue = mix(blue, pale, smoothstep(0.58, 1.0, l));
                c = mix(c, blue, uTlrA.z);
            }

            if (uTlrA.w > 0.001) {
                float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
                vec3 pastel = mix(vec3(l), c, 0.58);
                pastel = pastel * vec3(1.04, 0.99, 0.94) + vec3(0.025);
                vec2 raster = floor(uv * vec2(uPlateParams.z, 1.0) * 180.0);
                float rasterGrain = retroHash(raster + uSeed * 37.0) - 0.5;
                c = mix(c, pastel + rasterGrain * 0.035, uTlrA.w);
            }

            if (uTlrA.x > 0.001) {
                float edge = smoothstep(
                    0.35,
                    1.0,
                    uv.x + (1.0 - uv.y) * 0.55 + (uSeed.x - 0.5) * 0.12
                );
                c += vec3(1.0, 0.38, 0.12) * edge * uTlrA.x * 0.55;
            }

            return c;
        }

        vec3 applyRetroLook(
            vec3 color,
            vec2 vignetteUv,
            vec2 grainPixel
        ) {
            color *= exp2(uExposure);

            color.r *= 1.0 + uWarmth * 0.20;
            color.b *= 1.0 - uWarmth * 0.18;
            color.g *= 1.0 + uTint * 0.10;

            color = (color - 0.5) * uContrast + 0.5;

            if (uPlateParams.x > 0.5 && uPlateC.y > 0.001) {
                vec3 monoWeights = mix(
                    vec3(0.2126, 0.7152, 0.0722),
                    vec3(0.05, 0.62, 0.33),
                    uPlateB.w
                );
                color = mix(color, vec3(dot(color, monoWeights)), uPlateC.y);
            }

            float luma = dot(color, vec3(0.2126, 0.7152, 0.0722));
            color = mix(vec3(luma), color, uSaturation);

            vec3 sepiaColor = vec3(
                dot(color, vec3(0.393, 0.769, 0.189)),
                dot(color, vec3(0.349, 0.686, 0.168)),
                dot(color, vec3(0.272, 0.534, 0.131))
            );
            color = mix(color, sepiaColor, uSepia);

            float highlightMask = smoothstep(0.42, 1.0, luma);
            color.r += uHighlightWarmth * highlightMask * 0.09;
            color.g += uHighlightWarmth * highlightMask * 0.035;

            float shadowMask = 1.0 - smoothstep(0.0, 0.56, luma);
            color = mix(color, color * uShadowColor, shadowMask * uShadowStrength);

            color = color * (1.0 - uFade * 0.26) + uFade * 0.115;

            vec2 d = vignetteUv - 0.5;
            float radius = dot(d, d);
            float vignette = 1.0 - smoothstep(0.06, 0.68, radius) * uVignette;
            color *= vignette;

            // A tiled noise texture instead of a procedural hash: the old
            // hash produced a visible herringbone lattice on flat surfaces.
            vec2 noiseUv = (grainPixel + uSeed * 37.0) /
                max(uNoiseSize, 1.0);
            float noise = texture2D(uNoiseTexture, noiseUv).r - 0.5;
            float grainLuma = clamp(luma, 0.0, 1.0);
            color += noise * uGrain * (0.38 + 0.55 * (1.0 - grainLuma));

            return clamp(color, 0.0, 1.0);
        }
    """

    val PREVIEW_FRAGMENT = """
        #extension GL_OES_EGL_image_external : require
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif

        uniform samplerExternalOES uTexture;
        uniform sampler2D uNoiseTexture;
        uniform float uNoiseSize;
        uniform mat4 uTexMatrix;
        uniform vec2 uResolution;
        uniform vec2 uViewportOrigin;
        uniform float uRotation;
        uniform float uMirror;
        uniform vec2 uShake;
        uniform float uTime;

        uniform float uExposure;
        uniform float uContrast;
        uniform float uSaturation;
        uniform float uWarmth;
        uniform float uTint;
        uniform float uFade;
        uniform float uVignette;
        uniform float uGrain;
        uniform float uSoftFocus;
        uniform float uSepia;
        uniform vec3 uShadowColor;
        uniform float uShadowStrength;
        uniform float uHighlightWarmth;
        uniform float uHalation;
        uniform float uAberration;
        uniform float uFlash;
        uniform vec4 uPlateA;
        uniform vec4 uPlateB;
        uniform vec4 uPlateC;
        uniform vec4 uPlateParams;
        uniform vec4 uTlrA;
        uniform vec2 uSeed;

        varying vec2 vUv;

        $FILTER_HELPERS

        vec2 orientedSourceUv(vec2 uv) {
            vec2 p = uv;
            if (uMirror > 0.5) {
                p.x = 1.0 - p.x;
            }
            p = rotateUv(p, uRotation);
            return (uTexMatrix * vec4(p, 0.0, 1.0)).xy;
        }

        vec3 samplePreview(vec2 uv) {
            vec2 p = uv + uShake;
            p = lfWarp(p, uPlateParams.y, uPlateC.x);
            return texture2D(uTexture, orientedSourceUv(p)).rgb;
        }

        vec3 samplePreviewAberrated(vec2 uv) {
            if (uAberration <= 0.001) {
                return samplePreview(uv);
            }
            vec2 delta = (uv - 0.5) * (0.0035 * uAberration);
            vec3 color = samplePreview(uv);
            color.r = samplePreview(uv + delta).r;
            color.b = samplePreview(uv - delta).b;
            return color;
        }

        vec3 softPreview(vec2 uv, vec2 pixel) {
            vec3 sum = samplePreview(uv);
            sum += samplePreview(uv + vec2(pixel.x, 0.0));
            sum += samplePreview(uv - vec2(pixel.x, 0.0));
            sum += samplePreview(uv + vec2(0.0, pixel.y));
            sum += samplePreview(uv - vec2(0.0, pixel.y));
            sum += samplePreview(uv + pixel);
            sum += samplePreview(uv - pixel);
            return sum / 7.0;
        }

        vec3 fieldPreview(vec2 uv, vec2 plateUv) {
            float weight = smoothstep(
                0.35, 1.0, lfR2(plateUv, uPlateParams.z)
            ) * uPlateB.z;
            if (weight < 0.002) return samplePreview(uv);
            float radius = 0.010 * weight;
            vec2 ax = vec2(radius / max(uPlateParams.z, 0.5), 0.0);
            vec2 ay = vec2(0.0, radius);
            vec3 sum = samplePreview(uv) * 2.0;
            sum += samplePreview(uv + ax);
            sum += samplePreview(uv - ax);
            sum += samplePreview(uv + ay);
            sum += samplePreview(uv - ay);
            sum += samplePreview(uv + ax + ay);
            sum += samplePreview(uv - ax - ay);
            sum += samplePreview(uv + ax - ay);
            sum += samplePreview(uv - ax + ay);
            return sum / 10.0;
        }

        void main() {
            vec3 color = samplePreviewAberrated(vUv);
            if (uSoftFocus > 0.001) {
                vec2 softPx = vec2(2.0 / 768.0, 2.0 / 768.0);
                color = mix(color, softPreview(vUv, softPx), uSoftFocus);
            }
            vec2 screenUv =
                (gl_FragCoord.xy - uViewportOrigin) / max(uResolution, vec2(1.0));
            if (uPlateParams.x > 0.5) {
                color = fieldPreview(vUv, screenUv);
            }

            vec2 grainPixel = gl_FragCoord.xy;
            if (uPlateParams.x < 0.5) {
                grainPixel += vec2(uTime * 37.0, uTime * 17.0);
            }
            vec3 graded = applyRetroLook(color, screenUv, grainPixel);

            if (uHalation > 0.001) {
                vec3 halo = softPreview(vUv, vec2(4.0 / 768.0, 4.0 / 768.0));
                float haloLuma = dot(halo, vec3(0.2126, 0.7152, 0.0722));
                float haloMask = smoothstep(0.55, 0.96, haloLuma);
                graded += vec3(1.0, 0.11, 0.045) * haloMask * uHalation * 0.55;
            }
            if (uFlash > 0.001) {
                float flashMask = 1.0 - smoothstep(0.04, 0.62, length(vUv - 0.5));
                graded = mix(
                    graded,
                    min(graded * 1.18 + vec3(0.055, 0.048, 0.035), vec3(1.0)),
                    flashMask * uFlash * 0.50
                );
            }
            graded = applyLargeFormat(graded, screenUv);

            gl_FragColor = vec4(clamp(graded, 0.0, 1.0), 1.0);
        }
    """

    val OFFSCREEN_FRAGMENT = """
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif

        uniform sampler2D uTexture;
        uniform sampler2D uNoiseTexture;
        uniform float uNoiseSize;
        uniform vec2 uFullSize;
        uniform vec2 uTileOrigin;
        uniform vec2 uTileSize;

        uniform float uExposure;
        uniform float uContrast;
        uniform float uSaturation;
        uniform float uWarmth;
        uniform float uTint;
        uniform float uFade;
        uniform float uVignette;
        uniform float uGrain;
        uniform float uSoftFocus;
        uniform float uSepia;
        uniform vec3 uShadowColor;
        uniform float uShadowStrength;
        uniform float uHighlightWarmth;
        uniform float uHalation;
        uniform float uAberration;
        uniform float uFlash;
        uniform vec4 uPlateA;
        uniform vec4 uPlateB;
        uniform vec4 uPlateC;
        uniform vec4 uPlateParams;
        uniform vec4 uTlrA;
        uniform vec2 uSeed;

        varying vec2 vUv;

        $FILTER_HELPERS

        vec3 sampleOffscreen(vec2 uv) {
            return texture2D(uTexture, uv).rgb;
        }

        vec3 sampleOffscreenAberrated(vec2 uv) {
            if (uAberration <= 0.001) {
                return sampleOffscreen(uv);
            }
            vec2 delta = (uv - 0.5) * (0.0035 * uAberration);
            vec3 color = sampleOffscreen(uv);
            color.r = sampleOffscreen(uv + delta).r;
            color.b = sampleOffscreen(uv - delta).b;
            return color;
        }

        vec3 softOffscreen(vec2 uv, vec2 pixel) {
            vec3 sum = sampleOffscreen(uv);
            sum += sampleOffscreen(uv + vec2(pixel.x, 0.0));
            sum += sampleOffscreen(uv - vec2(pixel.x, 0.0));
            sum += sampleOffscreen(uv + vec2(0.0, pixel.y));
            sum += sampleOffscreen(uv - vec2(0.0, pixel.y));
            sum += sampleOffscreen(uv + pixel);
            sum += sampleOffscreen(uv - pixel);
            return sum / 7.0;
        }

        vec3 sampleOffscreenGlobal(vec2 globalUv) {
            vec2 uv = (globalUv * uFullSize - uTileOrigin) / max(uTileSize, vec2(1.0));
            return texture2D(uTexture, uv).rgb;
        }

        vec3 fieldOffscreen(vec2 globalUv) {
            float weight = smoothstep(
                0.35, 1.0, lfR2(globalUv, uPlateParams.z)
            ) * uPlateB.z;
            if (weight < 0.002) return sampleOffscreenGlobal(globalUv);
            float radius = 0.010 * weight;
            vec2 ax = vec2(radius / max(uPlateParams.z, 0.5), 0.0);
            vec2 ay = vec2(0.0, radius);
            vec3 sum = sampleOffscreenGlobal(globalUv) * 2.0;
            sum += sampleOffscreenGlobal(globalUv + ax);
            sum += sampleOffscreenGlobal(globalUv - ax);
            sum += sampleOffscreenGlobal(globalUv + ay);
            sum += sampleOffscreenGlobal(globalUv - ay);
            sum += sampleOffscreenGlobal(globalUv + ax + ay);
            sum += sampleOffscreenGlobal(globalUv - ax - ay);
            sum += sampleOffscreenGlobal(globalUv + ax - ay);
            sum += sampleOffscreenGlobal(globalUv - ax + ay);
            return sum / 10.0;
        }

        void main() {
            vec2 globalUv = (uTileOrigin + vUv * uTileSize) / max(uFullSize, vec2(1.0));
            vec2 warpedGlobal = lfWarp(globalUv, uPlateParams.y, uPlateC.x);
            vec2 tileUv = (warpedGlobal * uFullSize - uTileOrigin) / max(uTileSize, vec2(1.0));
            vec3 color = sampleOffscreenAberrated(tileUv);
            if (uSoftFocus > 0.001) {
                vec2 softPx = vec2(2.0 / 768.0, 2.0 / 768.0);
                color = mix(color, softOffscreen(tileUv, softPx), uSoftFocus);
            }
            if (uPlateParams.x > 0.5) {
                color = fieldOffscreen(warpedGlobal);
            }

            vec2 grainPixel = uTileOrigin + vUv * uTileSize;
            vec3 graded = applyRetroLook(color, globalUv, grainPixel);

            if (uHalation > 0.001) {
                vec3 halo = softOffscreen(vUv, vec2(4.0 / 768.0, 4.0 / 768.0));
                float haloLuma = dot(halo, vec3(0.2126, 0.7152, 0.0722));
                float haloMask = smoothstep(0.55, 0.96, haloLuma);
                graded += vec3(1.0, 0.11, 0.045) * haloMask * uHalation * 0.55;
            }
            if (uFlash > 0.001) {
                float flashMask = 1.0 - smoothstep(0.04, 0.62, length(vUv - 0.5));
                graded = mix(
                    graded,
                    min(graded * 1.18 + vec3(0.055, 0.048, 0.035), vec3(1.0)),
                    flashMask * uFlash * 0.50
                );
            }
            graded = applyLargeFormat(graded, globalUv);

            gl_FragColor = vec4(clamp(graded, 0.0, 1.0), 1.0);
        }
    """
}
