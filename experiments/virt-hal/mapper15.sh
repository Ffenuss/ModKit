set -euo pipefail
cp unique_fd.h platform/android-base/
stable=hal-src/graphics/mapper/stable-c
src=gbm/cros_gralloc/mapper_stablec/Mapper.cpp
sha256sum "$src" "$stable"/include/android/hardware/graphics/mapper/IMapper.h
"$cxx" "${flags[@]}" -std=c++20 -fPIC -Igbm -Igbm/cros_gralloc -Iplatform -Ihdr -I"$stable/include" -I"$stable/implutils/include" -MD -MF service-mapper-deps.txt -c "$src" -o Mapper.o
echo '{ global: AIMapper_loadIMapper; ANDROID_HAL_MAPPER_VERSION; local: *; };' > public.map
"$cxx" "${flags[@]}" -std=c++17 -fPIC -Ihdr -nostdlib++ -shared -Wl,-soname,mapper.minigbm.so,--version-script=public.map,--no-undefined-version,-z,defs,--no-allow-shlib-undefined Mapper.o "${core[@]}" cros_gralloc_*.o CrosGralloc4Utils.o NativeHandle.o $(find gen -name '*.cpp' | LC_ALL=C sort) "${libs[@]}" ref/system/system/lib64/libc++.so -o mapper.minigbm.so
sha256sum Mapper.o mapper.minigbm.so
readelf -h -d -W --dyn-syms mapper.minigbm.so >service-mapper.txt
grep -E 'Machine:|SONAME|NEEDED|AIMapper_loadIMapper|ANDROID_HAL_MAPPER_VERSION' service-mapper.txt

python3 audit.py
grep -nE 'DRM_FORMAT_(ABGR8888|MOD_LINEAR)|format_modifier|pixel_format_modifier|PixelFormatModifier|convertToCrosDescriptor|cros_gralloc_convert_handle' gbm/cros_gralloc/{mapper_stablec/Mapper.cpp,aidl/Allocator.cpp,cros_gralloc_driver.cc,gralloc4/CrosGralloc4Utils.cc} gbm/virtgpu*.c | tee service-formats.txt
