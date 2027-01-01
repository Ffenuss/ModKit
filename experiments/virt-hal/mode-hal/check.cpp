#include "gate.h"
#include <cassert>
#include <cstdio>
using namespace std;
int main(){
    string c(64,'1'),a(64,'2'),q(32,'f'),s="u:r:vendor_waves_bridge:s0:c95,c256,c512,c768";
    int uid=10095;
    mode::Gate g(c,a);
    auto sample=[&](int i){return "V1:"+q+":"+to_string(i)+":O:dev.modkit.waveskit.game:2:"+c+":"+a+":base:"+a+":d09ed180d0b8d0b3d0b8d0bdd0b0d0bb:1020";};
    auto issue=[&](){assert(g.issue(uid,s,q,1000));};
    assert(!g.issue(0,s,q,1000));
    assert(!g.issue(uid,"u:r:untrusted_app:s0:c95",q,1000));
    issue();
    assert(g.consume(uid+1,s,sample(1),1040).empty());
    assert(!g.consume(uid,s,sample(1),1040).empty());
    assert(g.consume(uid,s,sample(1),1040).empty());
    issue();assert(g.consume(uid,s,sample(1),1040).empty());
    issue();assert(g.consume(uid,s,sample(2),3700).empty());
    for(auto part:{c,a,q,string("game"),string(":2:")+c}){
        auto x=sample(2);x[x.find(part)]='x';issue();assert(g.consume(uid,s,x,1040).empty());
    }
    issue();g.drop();assert(g.consume(uid,s,sample(2),1040).empty());
    issue();assert(g.consume(uid,s,string(501,'z'),1040).empty());
    puts("PASS gate UID SID session digest certificate version sequence expiry drop bounds");
}