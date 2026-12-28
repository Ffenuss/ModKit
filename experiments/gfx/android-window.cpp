// SPDX-License-Identifier: Apache-2.0
// Android frontend must supply its own dedicated full-size Surface, never an X11 ID.
#include <android/native_window.h>
#include "gfxstream/host/native_sub_window.h"
static bool resize(ANativeWindow* w, int x, int y, int width, int height, float dpr) {
    return w && !x && !y && width>0 && height>0 && dpr==1.f &&
        ANativeWindow_setBuffersGeometry(w,width,height,0)==0;
}
EGLNativeWindowType createSubWindow(FBNativeWindowType parent, int x, int y, int width,
        int height, float dpr, SubWindowRepaintCallback, void*, int hide) {
    auto* w=reinterpret_cast<ANativeWindow*>(parent);
    if(hide || !resize(w,x,y,width,height,dpr)) return nullptr;
    ANativeWindow_acquire(w);
    return w;
}
void destroySubWindow(EGLNativeWindowType w) {
    if(w) ANativeWindow_release(w);
}
int moveSubWindow(FBNativeWindowType parent,EGLNativeWindowType w,int x,int y,int width,int height,float dpr) {
    return reinterpret_cast<ANativeWindow*>(parent)==w && resize(w,x,y,width,height,dpr);
}
void* getNativeDisplay() { return EGL_DEFAULT_DISPLAY; }
