set -euo pipefail
for project in hardware/interfaces build system/libvintf external/swiftshader system/sepolicy; do
  d=${project##*/}
  git -c http.version=HTTP/1.1 clone -q --depth 1 --filter=blob:none --no-checkout -b android-15.0.0_r1 https://android.googlesource.com/platform/$project "$d"
  echo PROJECT "$project" "$(git -C "$d" rev-parse HEAD)"
  git -C "$d" ls-tree -r --name-only HEAD | grep -E 'compatibility_matrix.device|device_compatibility_matrix|vintf.*\.mk|^compatibility_matrix.xml|^Android.bp$|^vendor/hal_graphics|^private/hal_graphics|^target/board/.*/compatibility_matrix' | head -35 || true
done
git -C swiftshader show HEAD:Android.bp | grep -E 'name:|vulkan' | head -40 || true
git -C build grep -nE 'DEVICE_MATRIX_FILE|DEVICE_COMPATIBILITY_MATRIX_FILE|DEVICE_MATRIX' HEAD -- core | head -20 || true
git -C interfaces show HEAD:compatibility_matrices/Android.bp | grep -C5 'device\|vendor' | head -70 || true
git -C libvintf grep -nE 'DEVICE_MATRIX_FILE|device_matrix|vendor_compatibility_matrix' HEAD -- '*.bp' '*.mk' '*.go' | head -30 || true
git -C swiftshader ls-tree -r --name-only HEAD | grep 'Android.bp' | head -25
git -C sepolicy grep -nE 'graphics.allocator|composer.hwc3' HEAD -- private/file_contexts vendor/file_contexts | head -12 || true
