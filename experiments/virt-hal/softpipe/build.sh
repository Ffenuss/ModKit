set -eu
base=https://android.googlesource.com/platform
git -c http.version=HTTP/1.1 clone -q --depth=1 -b android-15.0.0_r1 "$base/external/mesa3d" mesa
cd mesa
git rev-parse HEAD
test "$(git rev-parse HEAD)" = 943e5e6813ddadf746cf4276c2593079a0cfd8f8
cat src/meson.build | head -150
grep -nE 'with_gallium =|with_gallium_softpipe|with_gallium_swrast|with_any_opengl|with_glsl' meson.build
grep -nE 'if |subdir' src/compiler/meson.build