#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
precision highp samplerCube;
precision highp sampler2DArray;
precision highp sampler2DShadow;
precision highp usampler2D;

in vec2 vPosition;

uniform sampler2D water_height_texture;
uniform sampler2D ground_height_texture;
uniform sampler2D water_exists_texture;
uniform float centerOffsetX;
uniform float centerOffsetY;

uniform mat4 MVP;
uniform vec4 shallow_color_min;
uniform vec4 shallow_color_max;
uniform vec4 deep_color_min;
uniform vec4 deep_color_max;
uniform float water_offset;
uniform sampler2D lightTexture;
uniform float lightCount;
uniform float lightTextureHeight;

out vec2 UV;
out vec4 vertexColor;
out vec2 position;
out vec3 shadeColor;
out vec2 v_suv;

const float min_depth = 10.0 / 128.0;
const float deeplevel = 64.0 / 128.0;
const float maxdepth = 72.0 / 128.0;

void main() { 
	ivec2 size = textureSize(water_height_texture, 0) - 1;
	ivec2 pos = ivec2(gl_InstanceID % size.x, gl_InstanceID / size.x);
	ivec2 height_pos = ivec2(vPosition + vec2(pos));
	float water_height = texelFetch(water_height_texture, height_pos, 0).r + water_offset;

	bool is_water = texelFetch(water_exists_texture, pos, 0).r > 0.0
	 || texelFetch(water_exists_texture, pos + ivec2(1, 0), 0).r > 0.0
	 || texelFetch(water_exists_texture, pos + ivec2(1, 1), 0).r > 0.0
	 || texelFetch(water_exists_texture, pos + ivec2(0, 1), 0).r > 0.0;

   position = vec2((vPosition.x + float(pos.x))*128.0 + centerOffsetX, (vPosition.y + float(pos.y))*128.0 + centerOffsetY);
   vec4 myposition = vec4(position.xy, water_height*128.0, 1);
   vec3 Normal = vec3(0,0,1);
	gl_Position = is_water ? MVP * myposition : vec4(2.0, 0.0, 0.0, 1.0);

	UV = vec2((vPosition.x + float(pos.x%2))/2.0, (vPosition.y + float(pos.y%2))/2.0);

	float ground_height = texelFetch(ground_height_texture, height_pos, 0).r;
	float value = clamp(water_height - ground_height, 0.f, 1.f);
	if (value <= deeplevel) {
		value = max(0.f, value - min_depth) / (deeplevel - min_depth);
		vertexColor = shallow_color_min * (1.f - value) + shallow_color_max * value;
	} else {
		value = clamp(value - deeplevel, 0.f, maxdepth - deeplevel) / (maxdepth - deeplevel);
		vertexColor = deep_color_min * (1.f - value) + deep_color_max * value;
	}
        vec3 lightFactor = vec3(0.0,0.0,0.0);
        for(float lightIndex = 0.5; lightIndex < lightCount; lightIndex += 1.0) {
          float rowPos = (lightIndex) / lightTextureHeight;
          vec4 lightPosition = texture(lightTexture, vec2(0.125, rowPos));
          vec3 lightExtra = texture(lightTexture, vec2(0.375, rowPos)).xyz;
          vec4 lightColor = texture(lightTexture, vec2(0.625, rowPos));
          vec4 lightAmbColor = texture(lightTexture, vec2(0.875, rowPos));
          if(lightExtra.x > 1.5) {
            // Ambient light;
            float dist = length(myposition.xyz - vec3(lightPosition.xyw));
            float attenuationStart = lightExtra.y;
            float attenuationEnd = lightExtra.z;
            if( dist <= attenuationEnd ) {
              float attenuationDist = clamp((dist-attenuationStart), 0.001, (attenuationEnd-attenuationStart));
              float attenuationFactor = 1.0/(attenuationDist);
              lightFactor += attenuationFactor * lightAmbColor.a * lightAmbColor.rgb;
              
            }
          } else if(lightExtra.x > 0.5) {
            // Directional (sun) light;
            vec3 lightDirection = vec3(lightPosition.xyz);
            vec3 lightFactorContribution = lightColor.a * lightColor.rgb * clamp(dot(Normal, lightDirection), 0.0, 1.0);
            if(lightFactorContribution.r > 1.0 || lightFactorContribution.g > 1.0 || lightFactorContribution.b > 1.0) {
              lightFactorContribution = clamp(lightFactorContribution, 0.0, 1.0);
            }
            lightFactor += lightFactorContribution + lightAmbColor.a * lightAmbColor.rgb;
          } else {
            // Omnidirectional light;
            vec3 deltaBtwn = myposition.xyz - lightPosition.xyz;
            float dist = length(myposition.xyz - vec3(lightPosition.xyz)) / 64.0 + 1.0;
            vec3 lightDirection = normalize(-deltaBtwn);
            vec3 lightFactorContribution = (lightColor.a/(pow(dist, 2.0))) * lightColor.rgb * clamp(dot(Normal, lightDirection), 0.0, 1.0);
            if(lightFactorContribution.r > 1.0 || lightFactorContribution.g > 1.0 || lightFactorContribution.b > 1.0) {
              lightFactorContribution = clamp(lightFactorContribution, 0.0, 1.0);
            }
            lightFactor += lightFactorContribution + (lightAmbColor.a/(pow(dist, 2.0))) * lightAmbColor.rgb;
          }
        }

        shadeColor = clamp(lightFactor, 0.0, 1.0);
        v_suv = (vPosition + vec2(pos)) / vec2(size);
 }
