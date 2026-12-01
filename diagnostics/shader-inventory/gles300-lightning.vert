#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
precision highp samplerCube;
precision highp sampler2DArray;
precision highp sampler2DShadow;
precision highp usampler2D;

    uniform mat4 u_VP;
    in vec3 a_position;
    in vec2 a_uv;
    in float a_outwardHeight;
    in vec4 a_color;
    uniform vec3 u_cameraZ;
    out vec2 v_uv;
    out vec4 v_color;
    void main() {
      v_uv = a_uv;
      v_color = a_color;
      gl_Position = u_VP * vec4(a_position, 1.0);
    }

