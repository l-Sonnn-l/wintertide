package dev.sonnn.wintertide.mixin.voxy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Optional Voxy LOD integration: injects Wintertide's live snow-cover, foliage-frost, and winter-water
 * uniforms into Voxy's quads.frag shader (both standard Voxy and Voxy+Iris pipelines) so distant Voxy
 * chunks out to the horizon seamlessly match the full-world client snow cover at 0 FPS cost.
 */
@Mixin(targets = "me.cortex.voxy.client.core.gl.shader.ShaderLoader", remap = false)
public abstract class VoxyShaderLoaderMixin {
    @Unique
    private static final Logger WT_VOXY_LOG = LoggerFactory.getLogger("Wintertide/Voxy");

    @Unique
    private static final String UNIFORM_DECL =
            "\nuniform float u_WintertideSnow;\nuniform float u_WintertideFoliage;\nuniform float u_WintertideShoreIce;\n";

    @Unique
    private static final String NORMAL_SNOW_SNIPPET = """
                #ifndef TRANSLUCENT
                if (u_WintertideSnow > 0.5) {
                    uint wtFace = getFace();
                    vec4 wtLight = uint2vec4RGBA(interData.y);
                    float wtLuma = max(wtLight.r, max(wtLight.g, wtLight.b));
                    if (wtFace == 1u && wtLuma > 0.11) {
                        float wtDrift = 0.94 + 0.06 * sin(texturePos.x * 1800.0 + texturePos.y * 1600.0);
                        colour.rgb = mix(colour.rgb, vec3(0.95, 0.97, 1.0) * wtDrift, 0.92);
                    } else if (doTint && u_WintertideFoliage > 0.5 && wtLuma > 0.11) {
                        colour.rgb = mix(colour.rgb, vec3(0.84, 0.90, 0.96), 0.72);
                    }
                }
                #else
                if (u_WintertideSnow > 0.5 && u_WintertideShoreIce > 0.5 && getFace() == 1u) {
                    colour.rgb = mix(colour.rgb, vec3(0.76, 0.88, 0.98), 0.24);
                }
                #endif
            """;

    @Unique
    private static final String IRIS_SNOW_SNIPPET = """
                #ifndef TRANSLUCENT
                if (u_WintertideSnow > 0.5) {
                    vec2 wtLm = getLightmapUv(interData.y);
                    if (wtLm.y > 0.58) {
                        if (face == 1u) {
                            float wtDrift = 0.94 + 0.06 * sin(tile.x * 1.7 + tile.y * 2.3);
                            colour.rgb = mix(colour.rgb, vec3(0.95, 0.97, 1.0) * wtDrift, 0.92);
                            tint = vec4(1.0);
                        } else if (doTint && u_WintertideFoliage > 0.5) {
                            tint.rgb = mix(tint.rgb, vec3(0.84, 0.90, 0.96), 0.72);
                        }
                    }
                }
                #else
                if (u_WintertideSnow > 0.5 && u_WintertideShoreIce > 0.5 && face == 1u) {
                    colour.rgb = mix(colour.rgb, vec3(0.76, 0.88, 0.98), 0.24);
                }
                #endif
            """;

    @Inject(method = "parse(Ljava/lang/String;)Ljava/lang/String;", at = @At("RETURN"), cancellable = true)
    private static void wintertide$patchVoxyQuadFragmentShader(String id, CallbackInfoReturnable<String> cir) {
        if (id == null || !id.contains("quads.frag")) return;
        String src = cir.getReturnValue();
        if (src == null || src.contains("u_WintertideSnow")) return;

        String anchorUniform = "vec4 uint2vec4RGBA(uint colour)";
        String anchorNormal = "return (colour * uint2vec4RGBA(interData.y))";
        String anchorIris = "voxy_emitFragment(VoxyFragmentParameters(";

        if (!src.contains(anchorUniform)) return;

        String patched = src.replace(anchorUniform, UNIFORM_DECL + anchorUniform);
        boolean anyPatched = false;
        if (patched.contains(anchorNormal)) {
            patched = patched.replace(anchorNormal, NORMAL_SNOW_SNIPPET + "    " + anchorNormal);
            anyPatched = true;
        }
        if (patched.contains(anchorIris)) {
            patched = patched.replace(anchorIris, IRIS_SNOW_SNIPPET + "    " + anchorIris);
            anyPatched = true;
        }

        if (anyPatched) {
            WT_VOXY_LOG.info("Wintertide full-world snow cover integrated into Voxy LOD shader ({})", id);
            cir.setReturnValue(patched);
        }
    }
}
