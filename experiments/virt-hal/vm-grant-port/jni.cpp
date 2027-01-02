
#include <aidl/vendor/modkit/mode/IGrant.h>
extern "C" JNIEXPORT jbyteArray JNICALL
Java_dev_modkit_bridge_Relay_redeem(JNIEnv* e,jclass,jbyteArray q){
    using aidl::vendor::modkit::mode::IGrant;
    if(!q||e->GetArrayLength(q)!=33)return nullptr;
    ndk::SpAIBinder h(AServiceManager_checkService("vendor.modkit.mode.IGrant/default"));
    if(!h.get())return nullptr;
    auto service=IGrant::fromBinder(h);
    std::string hash;int32_t v=0;
    if(!service||!service->getInterfaceVersion(&v).isOk()||v!=1||
       !service->getInterfaceHash(&hash).isOk()||hash!=IGrant::hash)return nullptr;
    std::vector<uint8_t> request(33),reply;
    e->GetByteArrayRegion(q,0,33,reinterpret_cast<jbyte*>(request.data()));
    if(e->ExceptionCheck()||!service->redeem(request,&reply).isOk()||reply.size()<278||reply.size()>285)return nullptr;
    auto result=e->NewByteArray(reply.size());
    if(result)e->SetByteArrayRegion(result,0,reply.size(),reinterpret_cast<jbyte*>(reply.data()));
    return result;
}
