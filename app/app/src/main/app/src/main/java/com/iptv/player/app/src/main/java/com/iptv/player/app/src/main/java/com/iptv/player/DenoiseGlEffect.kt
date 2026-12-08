package com.iptv.player
import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

@UnstableApi
class DenoiseGlEffect(private val strength: Float = 0.15f) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return DenoiseShaderProgram(useHdr, strength)
    }
}

@UnstableApi
private class DenoiseShaderProgram(
    useHdr: Boolean,
    private val strength: Float
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram

    init {
        val vertexShader = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
            }
        """.trimIndent()

        // Fragment Shader: Filtro Bilateral simplificado para remover blocos de compressão
        val fragmentShader = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelSize;
            uniform float uStrength;
            varying vec2 vTexSamplingCoord;

            void main() {
                vec4 center = texture2D(uTexSampler, vTexSamplingCoord);
                vec3 sum = center.rgb;
                float weightSum = 1.0;

                // Amostra os 4 vizinhos imediatos para máxima velocidade em smartphone
                vec2 offsets[4];
                offsets[0] = vec2(-uTexelSize.x, 0.0);
                offsets[1] = vec2(uTexelSize.x, 0.0);
                offsets[2] = vec2(0.0, -uTexelSize.y);
                offsets[3] = vec2(0.0, uTexelSize.y);

                for (int i = 0; i < 4; i++) {
                    vec3 sampleColor = texture2D(uTexSampler, vTexSamplingCoord + offsets[i]).rgb;
                    float diff = distance(center.rgb, sampleColor);
                    // Se a diferença de cor for menor que o limite (ruído), suaviza
                    float weight = exp(-(diff * diff) / (2.0 * uStrength * uStrength));
                    sum += sampleColor * weight;
                    weightSum += weight;
                }

                gl_FragColor = vec4(sum / weightSum, center.a);
            }
        """.trimIndent()

        glProgram = GlProgram(vertexShader, fragmentShader)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        glProgram.setFloatsUniform("uTexelSize", floatArrayOf(1.0f / inputWidth, 1.0f / inputHeight))
        glProgram.setFloatUniform("uStrength", strength)
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        glProgram.use()
        glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
        glProgram.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()
    }

    override fun release() {
        super.release()
        glProgram.delete()
    }
}
