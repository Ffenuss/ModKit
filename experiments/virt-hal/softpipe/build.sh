set -eu
base=https://android.googlesource.com/platform
git -c http.version=HTTP/1.1 clone -q --depth=1 -b android-15.0.0_r1 "$base/external/mesa3d" mesa
cd mesa
git rev-parse HEAD
test "$(git rev-parse HEAD)" = 943e5e6813ddadf746cf4276c2593079a0cfd8f8
git grep -n 'ir_expression_operation_h\|subdir(.glsl.\|with_gallium =' -- '*meson.build'
cat src/compiler/meson.build | tail -60
sed -n '424,459p' src/mesa/meson.build
grep -nE 'glsl|with_gallium|with_dri|with_glapi' meson.build | tail -65
ls src/compiler/glsl
git status -sb