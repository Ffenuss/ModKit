// SPDX-License-Identifier: MIT
#include <aidl/vendor/modkit/mode/BnGrant.h>
class Grant final:public aidl::vendor::modkit::mode::BnGrant {
    mutex guard;
public:
    ScopedAStatus redeem(const vector<uint8_t>& q,vector<uint8_t>* out) override{
        const char* sid=AIBinder_getCallingSid();
        if(!sid||!mode::allowed(AIBinder_getCallingUid(),sid)||q.size()!=33||q.front()>2)
            return ScopedAStatus::fromExceptionCode(EX_SECURITY);
        unique_lock<mutex> hold(guard,try_to_lock);
        if(!hold.owns_lock())return ScopedAStatus::ok();
        int fd=open("/dev/vport3p3",O_RDWR|O_CLOEXEC|O_NONBLOCK|O_NOFOLLOW);
        if(fd<0)return ScopedAStatus::ok();
        // 2 byte length and DER receipt, bounded and checked again by the signed manager.
        auto limit=now()+8500;
        if(write(fd,q.data(),33)==33){
            uint8_t buf[287];int at=0,total=2;
            while(at<total){
                pollfd p{fd,POLLIN,0};
                auto left=limit-now();
                if(left<=0||left>8500||poll(&p,1,(int)left)!=1||!(p.revents&POLLIN))break;
                auto n=read(fd,buf+at,total-at);
                if(n<=0)break;
                at+=n;
                if(at==2){
                    total=2+(buf[0]<<8)+buf[1];
                    if(total<280||total>287)break;
                }else if(at==total)out->assign(buf+2,buf+total);
            }
        }
        close(fd);
        return ScopedAStatus::ok();
    }
};
