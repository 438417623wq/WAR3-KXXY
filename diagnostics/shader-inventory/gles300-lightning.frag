#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
precision highp samplerCube;
precision highp sampler2DArray;
precision highp sampler2DShadow;
precision highp usampler2D;
out vec4 warsmashFragColor;

    uniform sampler2D u_texture;
    in vec2 v_uv;
    in vec4 v_color;
    void main() {
      vec4 color = texture(u_texture, v_uv);
      warsmashFragColor = color * v_color;
    }

