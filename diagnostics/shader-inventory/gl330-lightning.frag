#version 330 core
out vec4 warsmashFragColor;

    uniform sampler2D u_texture;
    in vec2 v_uv;
    in vec4 v_color;
    void main() {
      vec4 color = texture(u_texture, v_uv);
      warsmashFragColor = color * v_color;
    }

