#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
precision highp samplerCube;
precision highp sampler2DArray;
precision highp sampler2DShadow;
precision highp usampler2D;
out vec4 warsmashFragColor;

    #define EMITTER_RIBBON 1.0
    uniform sampler2D u_texture;
    uniform mediump float u_emitter;
    uniform float u_filterMode;
    in vec2 v_texcoord;
    in vec4 v_color;
    uniform bool u_unfogged;
    uniform vec4 u_fogColor;
    uniform vec4 u_fogParams;
    void main() {
      vec4 texel = texture(u_texture, v_texcoord);
      vec4 color = texel * v_color;
      // 1bit Alpha, used by ribbon emitters.
      if (u_emitter == EMITTER_RIBBON && u_filterMode == 1.0 && color.a < 0.75) {
        discard;
      }
      if(!u_unfogged && u_fogParams.x > 0.5 && u_fogParams.z > u_fogParams.y) {
        float fogAmount = clamp(((1.0 / gl_FragCoord.w) - u_fogParams.y) / (u_fogParams.z - u_fogParams.y), 0.0, 1.0);
        if ((u_filterMode != 1.0 && u_filterMode != 4.0 && u_emitter != EMITTER_RIBBON) || ((u_filterMode < 3.0 || u_filterMode > 4.0) && u_emitter == EMITTER_RIBBON)) {
          color.rgb = color.rgb * (1.0 - fogAmount) + u_fogColor.rgb * fogAmount;
        } else {
          color.rgb = color.rgb * (vec3(1.0 - fogAmount) + u_fogColor.rgb * fogAmount);
        }
      }
      warsmashFragColor = color;
    }
