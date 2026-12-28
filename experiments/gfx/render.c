// SPDX-License-Identifier: Apache-2.0
#include <EGL/egl.h>
#include <GLES2/gl2.h>
#include <vulkan/vulkan.h>
#include <stdint.h>
#include <stdio.h>
#include <dlfcn.h>
#ifdef TEST_BACKEND
#include <gfxstream/virtio-gpu-gfxstream-renderer.h>
#include <string.h>
static unsigned fences;
static void on_fence(void* data, struct stream_renderer_fence* event) {
    if (data==&fences && event) __atomic_add_fetch(&fences,1,__ATOMIC_RELAXED);
}
#endif
#include <sys/resource.h>

#define CHECK(expr) do { if (!(expr)) { fprintf(stderr,"FAIL %d EGL=%x GL=%x\n",__LINE__,eglGetError(),glGetError()); return 1; } } while (0)
int main(void) {
#ifdef TEST_BACKEND
    void* backend=dlopen("libgfxstream_backend.so",RTLD_NOW|RTLD_LOCAL);
    if(!backend){fprintf(stderr,"backend error %s\n",dlerror());return 1;}
    CHECK(dlsym(backend,"stream_renderer_init")!=NULL);
    fprintf(stderr,"backend loaded with stream_renderer_init\n");
#endif
    VkInstanceCreateInfo info = { .sType=VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO };
    VkInstance instance;
    VkResult status=vkCreateInstance(&info,NULL,&instance);
    uint32_t devices=0;
    if(status==VK_SUCCESS){
        status=vkEnumeratePhysicalDevices(instance,&devices,NULL);
        vkDestroyInstance(instance,NULL);
    }
    fprintf(stderr,"Vk status=%d devices=%u\n",status,devices);
    EGLDisplay d=eglGetDisplay(EGL_DEFAULT_DISPLAY);
    EGLint major,minor,count,id;
    CHECK(eglInitialize(d,&major,&minor));
    EGLConfig cfg;
    EGLint config[]={EGL_SURFACE_TYPE,EGL_PBUFFER_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,
        EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_NONE};
    CHECK(eglChooseConfig(d,config,&cfg,1,&count)&&count==1);
    CHECK(eglGetConfigAttrib(d,cfg,EGL_CONFIG_ID,&id));
    EGLint dimensions[]={EGL_WIDTH,64,EGL_HEIGHT,64,EGL_NONE};
    EGLint ctx[]={EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE};
    EGLSurface surface=eglCreatePbufferSurface(d,cfg,dimensions);
    EGLContext context=eglCreateContext(d,cfg,EGL_NO_CONTEXT,ctx);
    CHECK(surface!=EGL_NO_SURFACE && context!=EGL_NO_CONTEXT && eglMakeCurrent(d,surface,surface,context));
    fprintf(stderr,"EGL %d.%d config=%d GLES=%s renderer=%s\n",major,minor,id,glGetString(GL_VERSION),glGetString(GL_RENDERER));
    glDisable(GL_DITHER);
    glEnable(GL_SCISSOR_TEST);
    uint8_t pixels[64*64*4];
    for(int frame=0;frame<2;frame++){
        int cmd=getchar();
        CHECK(cmd==frame);
        for(int q=0;q<4;q++) {
            glScissor((q&1)*32,(q>>1)*32,32,32);
            glClearColor(q&1,q>>1,cmd,1);
            glClear(GL_COLOR_BUFFER_BIT);
        }
        glReadPixels(0,0,64,64,GL_RGBA,GL_UNSIGNED_BYTE,pixels);
        CHECK(glGetError()==GL_NO_ERROR);
        CHECK(fwrite(pixels,1,sizeof pixels,stdout)==sizeof pixels && fflush(stdout)==0);
    }
    struct rusage usage;
    if(!getrusage(RUSAGE_SELF,&usage)) fprintf(stderr,"renderer maxRSSKiB=%ld\n",usage.ru_maxrss);
    eglMakeCurrent(d,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
    eglDestroyContext(d,context);
    eglDestroySurface(d,surface);
    eglTerminate(d);
#ifdef TEST_BACKEND
    struct stream_renderer_param params[]={
        {STREAM_RENDERER_PARAM_USER_DATA,(uintptr_t)&fences},
        {STREAM_RENDERER_PARAM_FENCE_CALLBACK,(uintptr_t)on_fence},
        {STREAM_RENDERER_PARAM_RENDERER_FLAGS,STREAM_RENDERER_FLAGS_USE_GLES_BIT|STREAM_RENDERER_FLAGS_USE_EGL_BIT|STREAM_RENDERER_FLAGS_USE_SURFACELESS_BIT},
        {STREAM_RENDERER_PARAM_WIN0_WIDTH,64},{STREAM_RENDERER_PARAM_WIN0_HEIGHT,64}
    };
    int rc=stream_renderer_init(params,5);
    fprintf(stderr,"stream_renderer_init=%d\n",rc);
    CHECK(rc==0);
    // PIPE_TEXTURE_2D, VIRGL_FORMAT_R8G8B8A8_UNORM, VIRGL_BIND_RENDER_TARGET
    struct stream_renderer_resource_create_args args={.handle=1,.target=2,.format=67,.bind=2,.width=64,.height=64,.depth=1,.array_size=1};
    struct stream_renderer_box box={0,0,0,64,64,1};
    uint8_t result[sizeof pixels]={0};
    struct iovec src={pixels,sizeof pixels},dst={result,sizeof result};
    CHECK(stream_renderer_resource_create(&args,NULL,0)==0);
    CHECK(stream_renderer_transfer_write_iov(1,0,0,256,0,&box,0,&src,1)==0);
    CHECK(stream_renderer_transfer_read_iov(1,0,0,256,0,&box,0,&dst,1)==0);
    CHECK(memcmp(result,pixels,sizeof pixels)==0);
    fprintf(stderr,"gfxstream RGBA roundtrip=%zu bytes\n",sizeof pixels);
    stream_renderer_resource_unref(1);
    stream_renderer_teardown();
    if (!getrusage(RUSAGE_SELF,&usage)) fprintf(stderr,"backend maxRSSKiB=%ld\n",usage.ru_maxrss);
#endif
    return 0;
}
