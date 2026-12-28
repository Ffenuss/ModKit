"""NDK-only selection of upstream EGL-to-EGL instead of desktop X11/GLX."""
from pathlib import Path

def edit(path, before, after):
    p = Path("gfxstream") / path
    s = p.read_text()
    assert s.count(before) == 1, (path, before)
    p.write_text(s.replace(before, after))

edit('CMakeLists.txt', 'elseif(UNIX)\n    # Use X11', 'elseif(ANDROID)\n    add_compile_definitions(VK_USE_PLATFORM_ANDROID_KHR)\nelseif(UNIX)\n    # Use X11')
egl='host/gl/glestranslator/egl/'
edit(egl+'CMakeLists.txt', 'elseif(UNIX)', 'elseif(UNIX AND NOT ANDROID)')
edit(egl+'CMakeLists.txt', 'elseif (QNX)\n    add_library(', '''elseif (ANDROID)
    add_library(EGL_translator_static ${egl-translator-common-sources} egl_os_api_egl.cpp)
elseif (QNX)
    add_library(''')
edit(egl+'egl_os_api_egl.cpp', '}  // namespace EglOS', '''#ifdef __ANDROID__
Engine* Engine::createHostInstance() { return getEgl2EglHostInstance(false); }
#endif
}  // namespace EglOS''')
edit('host/vulkan/CMakeLists.txt','elseif (UNIX)\ntarget_compile_definitions(gfxstream-vulkan-server PRIVATE -DVK_USE_PLATFORM_XCB_KHR)', 'elseif (UNIX AND NOT ANDROID)\ntarget_compile_definitions(gfxstream-vulkan-server PRIVATE -DVK_USE_PLATFORM_XCB_KHR)')
