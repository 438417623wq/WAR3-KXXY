#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
precision highp samplerCube;
precision highp sampler2DArray;
precision highp sampler2DShadow;
precision highp usampler2D;
out vec4 warsmashFragColor;

    precision highp float;
    uniform sampler2D u_texture;
    uniform float u_filterMode;
    in vec2 v_uv;
    void main() {
      vec4 color = texture(u_texture, v_uv);
      // 1bit Alpha
      if (u_filterMode == 1.0 && color.a < 0.75) {
        discard;
      }
      warsmashFragColor = color;
    }

