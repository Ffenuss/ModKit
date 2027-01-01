// SPDX-License-Identifier: MIT
// OEM system-image client, not a standalone app library.
#include <jni.h>
#include <android/binder_manager.h>
#include <aidl/vendor/modkit/mode/IStatus.h>
using aidl::vendor::modkit::mode::IStatus;
static thread_local std::shared_ptr<IStatus> endpoint;
extern "C" JNIEXPORT jstring JNICALL
Java_dev_modkit_bridge_Bridge_challenge(JNIEnv *e,jclass) {
    if(!endpoint){
        ndk::SpAIBinder handle(AServiceManager_checkService("vendor.modkit.mode.IStatus/default"));
        if(!handle.get())return nullptr;
        auto service=IStatus::fromBinder(handle);
        int32_t version=0;std::string hash;
        if(!service||!service->getInterfaceVersion(&version).isOk()||version!=1||
           !service->getInterfaceHash(&hash).isOk()||hash!=IStatus::hash)return nullptr;
        endpoint=service;
    }
    std::string nonce;
    if(!endpoint->challenge(&nonce).isOk()||nonce.size()>32||
       nonce.find_first_not_of("0123456789abcdef")!=std::string::npos)return nullptr;
    return e->NewStringUTF(nonce.c_str());
}
extern "C" JNIEXPORT jboolean JNICALL
Java_dev_modkit_bridge_Bridge_submit(JNIEnv *e,jclass,jbyteArray input) {
    if(!endpoint||!input)return JNI_FALSE;
    auto n=e->GetArrayLength(input);
    if(n<1||n>500)return JNI_FALSE;
    std::vector<uint8_t> bytes(n);
    e->GetByteArrayRegion(input,0,n,reinterpret_cast<jbyte*>(bytes.data()));
    if(e->ExceptionCheck())return JNI_FALSE;
    bool ok=false;
    return endpoint->submit(bytes,&ok).isOk()&&ok;
}