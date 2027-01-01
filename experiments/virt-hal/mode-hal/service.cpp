// SPDX-License-Identifier: MIT
#include "gate.h"
#include "pins.h"
#include <aidl/vendor/modkit/mode/BnStatus.h>
#include <android/binder_manager.h>
#include <android/binder_process.h>
#include <android/binder_ibinder_platform.h>
#include <mutex>
#include <unistd.h>
#include <fcntl.h>
#include <poll.h>
#include <signal.h>
#include <time.h>
using namespace std;
using ndk::ScopedAStatus;
static int64_t now(){
    timespec t{};
    if(clock_gettime(CLOCK_BOOTTIME,&t))return -1;
    return t.tv_sec*1000+t.tv_nsec/1000000;
}
class Status final:public aidl::vendor::modkit::mode::BnStatus {
    mode::Gate gate{CERT,GAME};
    mutex lock;
    int fd;
    string token;
    int64_t stamp=0;
    static string caller(){auto s=AIBinder_getCallingSid();return s?s:"";}
public:
    Status(int port):fd(port){}
    void publish(const string& s){
        lock_guard<mutex> l(lock);
        gate.drop();token=s;stamp=now();
    }
    ScopedAStatus challenge(string* result) override{
        int uid=AIBinder_getCallingUid();string sid=caller();
        if(!mode::allowed(uid,sid))return ScopedAStatus::fromExceptionCode(EX_SECURITY);
        lock_guard<mutex> l(lock);
        result->clear();
        if(now()-stamp<2500&&gate.issue(uid,sid,token,stamp)){*result=token;token.clear();}
        return ScopedAStatus::ok();
    }
    ScopedAStatus submit(const vector<uint8_t>& data,bool* result) override{
        int uid=AIBinder_getCallingUid();string sid=caller();
        if(!mode::allowed(uid,sid))return ScopedAStatus::fromExceptionCode(EX_SECURITY);
        lock_guard<mutex> l(lock);
        string line=gate.consume(uid,sid,data.size()<=500?string(data.begin(),data.end()):"",now());
        *result=!line.empty()&&write(fd,line.data(),line.size())==(ssize_t)line.size();
        return ScopedAStatus::ok();
    }
};
int main(){
    signal(SIGPIPE,SIG_IGN);
    int fd=open("/dev/vport3p1",O_RDWR|O_CLOEXEC|O_NONBLOCK|O_NOFOLLOW);
    if(fd<0)return 2;
    auto svc=ndk::SharedRefBase::make<Status>(fd);
    auto binder=svc->asBinder();
    AIBinder_setRequestingSid(binder.get(),true);
    ABinderProcess_setThreadPoolMaxThreadCount(2);
    if(AServiceManager_addService(binder.get(),"vendor.modkit.mode.IStatus/default")!=STATUS_OK)return 3;
    ABinderProcess_startThreadPool();
    string buf;
    for(;;){
        pollfd p{fd,POLLIN,0};
        if(poll(&p,1,15000)<0||p.revents&(POLLHUP|POLLERR|POLLNVAL))return 4;
        if(!(p.revents&POLLIN)){svc->publish("");buf.clear();continue;}
        char b[33];auto n=read(fd,b,sizeof(b));
        if(n<=0)return 5;
        for(int i=0;i<n;i++){
            if(b[i]=='\n'){
                if(!mode::hexOnly(buf,32))return 6;
                svc->publish(buf);buf.clear();
            }else if(buf.size()>=32)return 7;
            else buf.push_back(b[i]);
        }
    }
}