// SPDX-License-Identifier: MIT
#pragma once
#include <cstdint>
#include <string>
#include <vector>
#include <charconv>
namespace mode {
using namespace std;
inline bool hexOnly(const string& v,size_t n){
    return v.size()==n&&v.find_first_not_of("0123456789abcdef")==string::npos;
}
inline bool allowed(int uid,const string& sid){
    const string prefix="u:r:vendor_waves_bridge:s0:c";
    return uid>=10000&&uid<=19999&&sid.size()>prefix.size()&&sid.size()<100&&
        sid.compare(0,prefix.size(),prefix)==0&&sid.find_first_not_of("0123456789,c.",prefix.size())==string::npos;
}
struct Gate {
    const string cert,apk;
    string nonce;
    int owner=-1;
    int64_t issued=0,sequence=0;
    Gate(string c,string a):cert(c),apk(a){}
    void drop(){nonce.clear();owner=-1;issued=0;}
    bool issue(int uid,const string& sid,const string& token,int64_t now){
        if(!allowed(uid,sid)||!hexOnly(token,32)||now<0)return false;
        nonce=token;owner=uid;issued=now;return true;
    }
    static int64_t number(const string& s){
        int64_t n=0;
        auto r=from_chars(s.data(),s.data()+s.size(),n);
        return r.ec==errc()&&r.ptr==s.data()+s.size()&&n>=0?n:-1;
    }
    string consume(int uid,const string& sid,const string& frame,int64_t now){
        if(owner!=uid||!allowed(uid,sid)||nonce.empty())return {};
        const string q=nonce;auto t=issued;drop();
        if(now<t||now-t>2500||frame.size()>500||frame.empty())return {};
        vector<string> f;
        for(size_t pos=0;;){
            size_t i=frame.find(':',pos);
            f.emplace_back(frame.substr(pos,i-pos));
            if(i==string::npos)break;
            pos=i+1;
        }
        if(f.size()!=12||f[0]!="V1"||f[1]!=q||number(f[2])<=sequence||
           f[4]!="dev.modkit.waveskit.game"||f[5]!="2"||f[6]!=cert||f[7]!=apk||
           !hexOnly(f[9],64)||f[10].empty()||f[10].size()>160||f[10].size()%2||
           !hexOnly(f[10],f[10].size())||number(f[11])<t||number(f[11])>now)return {};
        if(f[3]=="O"){
            if(f[8]!="base"||f[10]!="d09ed180d0b8d0b3d0b8d0bdd0b0d0bb")return {};
        }else if(f[3]=="P"){
            string id=f[8];
            if(id.size()!=36||id[14]!='3'||string("89ab").find(id[19])==string::npos)return {};
            for(int i:{23,18,13,8}){if(id[i]!='-')return {};id.erase(i,1);}
            if(!hexOnly(id,32))return {};
        }else return {};
        sequence=number(f[2]);
        return "MODE1:"+q+":"+to_string(t/1000)+"."+to_string(100+t%1000/10).substr(1)+":Result: Bundle[{mode="+frame+"}]\n";
    }
};
}
