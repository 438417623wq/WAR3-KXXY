#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
precision highp samplerCube;
precision highp sampler2DArray;
precision highp sampler2DShadow;
precision highp usampler2D;

uniform sampler2DArray water_textures;
uniform sampler2D water_exists_texture;
uniform sampler2D fogOfWarMap;


uniform int current_texture;
uniform vec4 mapBounds;
    uniform vec4 u_fogColor;
    uniform vec4 u_fogParams;

in vec2 UV;
in vec4 vertexColor;
in vec2 position;
in vec3 shadeColor;
in vec2 v_suv;

out vec4 color;

void main() {
   vec2 d2 = min(position - mapBounds.xy, mapBounds.zw - position);
   float d1 = clamp(min(d2.x, d2.y) / 64.0 + 1.0, 0.0, 1.0) * 0.8 + 0.2;;
   float fogOfWarData = texture(fogOfWarMap, v_suv).r;
	color = texture(water_textures, vec3(UV, current_texture)) * vec4(vertexColor.rgb * d1 * shadeColor * (1.0 - fogOfWarData), vertexColor.a);
      if(u_fogParams.x > 0.5 && u_fogParams.z > u_fogParams.y) {
        float fogAmount = clamp(((1.0 / gl_FragCoord.w) - u_fogParams.y) / (u_fogParams.z - u_fogParams.y), 0.0, 1.0);
        color.rgb = color.rgb * (1.0 - fogAmount) + u_fogColor.rgb * fogAmount;
      }
}
