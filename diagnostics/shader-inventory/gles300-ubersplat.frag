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
    uniform sampler2D u_shadowMap;
    uniform sampler2D u_fogOfWarMap;
    uniform vec4 u_color;
    uniform bool u_show_lighting;
    uniform bool u_unfogged;
    uniform vec4 u_fogColor;
    uniform vec4 u_fogParams;
    in vec2 v_uv;
    in vec2 v_suv;
    in vec3 v_normal;
    in float a_positionHeight;
    in vec3 shadeColor;
    void main() {
      if (any(bvec4(lessThan(v_uv, vec2(0.0)), greaterThan(v_uv, vec2(1.0))))) {
        discard;
      }
      vec4 color = texture(u_texture, clamp(v_uv, 0.0, 1.0)).rgba * u_color;
      float shadow = texture(u_shadowMap, v_suv).r;
      float fogOfWarData = texture(u_fogOfWarMap, v_suv).r;
      shadow = clamp(shadow + fogOfWarData, 0.0, 1.0);
      if (a_positionHeight <= 4.0) {;
        color.xyz *= 1.0 - shadow;
      };
      if (u_show_lighting) {;
        color.xyz *= shadeColor;
      };
      if(u_fogParams.x > 0.5 && u_fogParams.z > u_fogParams.y) {
        float fogAmount = clamp(((1.0 / gl_FragCoord.w) - u_fogParams.y) / (u_fogParams.z - u_fogParams.y), 0.0, 1.0);
        color.rgb = color.rgb * (1.0 - fogAmount) + u_fogColor.rgb * fogAmount;
      }
      warsmashFragColor = color;
    }
  
