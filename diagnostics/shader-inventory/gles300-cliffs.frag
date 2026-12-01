#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
precision highp samplerCube;
precision highp sampler2DArray;
precision highp sampler2DShadow;
precision highp usampler2D;

uniform sampler2DArray cliff_textures;
uniform sampler2D shadowMap;
uniform sampler2D fogOfWarMap;

uniform bool show_lighting;
    uniform vec4 u_fogColor;
    uniform vec4 u_fogParams;

in vec3 UV;
in vec3 Normal;
in vec2 pathing_map_uv;
in vec3 position;
in vec2 v_suv;
in vec3 shadeColor;

out vec4 color;

void main() {
	color = texture(cliff_textures, UV);

   float shadow = texture(shadowMap, v_suv).r;
   float fogOfWarData = texture(fogOfWarMap, v_suv).r;
   shadow = clamp(shadow + fogOfWarData, 0.0, 1.0);
   color.rgb *= (1.0 - shadow);
	if (show_lighting) {
		color.rgb *=  shadeColor;
	}
      if(u_fogParams.x > 0.5 && u_fogParams.z > u_fogParams.y) {
        float fogAmount = clamp(((1.0 / gl_FragCoord.w) - u_fogParams.y) / (u_fogParams.z - u_fogParams.y), 0.0, 1.0);
        color.rgb = color.rgb * (1.0 - fogAmount) + u_fogColor.rgb * fogAmount;
      }

}
