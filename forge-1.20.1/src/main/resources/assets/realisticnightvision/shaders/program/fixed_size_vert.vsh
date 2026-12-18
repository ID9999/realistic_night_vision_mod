#version 150

// For passes into a small target of their own size (the automatic brightness control's 4 x 1 levels): the post
// chain's projection matrix is made for the screen's size, so its quad would cover no pixel of such a target. This one
// always covers the whole target.

in vec4 Position;

uniform vec2 InSize;
uniform vec2 OutSize;

out vec2 texCoord;
out vec2 oneTexel;

void main(){
    texCoord = Position.xy / OutSize;
    gl_Position = vec4(texCoord * 2.0 - 1.0, 0.2, 1.0);

    oneTexel = 1.0 / InSize;
}
