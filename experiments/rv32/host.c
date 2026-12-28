#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#ifdef __ANDROID__
#include <jni.h>
#endif
#define MINI_RV32_RAM_SIZE 65536
#define MINIRV32_IMPLEMENTATION
#include "mini-rv32ima.h"
#include "payload.h"

typedef struct {
    struct MiniRV32IMAState cpu;
    uint32_t ram[MINI_RV32_RAM_SIZE/4];
    int done;
} Machine;
static uint64_t now(void){
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC,&t);
    return (uint64_t)t.tv_sec*1000000000+t.tv_nsec;
}
static int run(char *report){
    Machine *m=calloc(2,sizeof(Machine));
    if(!m)return 0;
    unsigned n[]={500000,750000};
    int ok=1;
    for(int j=0;j<2;j++){
        memcpy(m[j].ram,guest,sizeof guest);
        m[j].ram[1024]=n[j];
        m[j].cpu.pc=0x80000000;
        m[j].cpu.extraflags=3;
    }
    uint64_t begin=now();
    for(int round=0;round<4096 && !(m[0].done && m[1].done);round++){
        for(int j=0;j<2;j++)if(!m[j].done)
            m[j].done=MiniRV32IMAStep(&m[j].cpu,(uint8_t *)m[j].ram,0,1,1024);
    }
    uint64_t elapsed=now()-begin;
    for(int j=0;j<2;j++){
        uint32_t *r=m[j].ram+1024;
        uint32_t expected=(uint32_t)((uint64_t)n[j]*(n[j]+1)/2);
        ok &= m[j].done==1 && r[0]==n[j] && r[1]==8 && r[2]==expected && r[3]==expected+1
            && r[4]==5 && r[5]==0x80010000 && !memcmp(m[j].ram,guest,sizeof guest);
    }
    snprintf(report,256,"RV32_%s ram=2x65536 sum32=%u,%u ecall=%u fault=%u addr=%08x loop_ops=3750000 elapsed_ns=%llu",
        ok?"PASS":"FAIL",m[0].ram[1026],m[1].ram[1026],m[0].ram[1025],m[0].ram[1028],m[0].ram[1029],(unsigned long long)elapsed);
    free(m);
    return ok;
}
#ifdef __ANDROID__
JNIEXPORT jstring JNICALL Java_dev_modkit_rvproof_Main_probe(JNIEnv *env,jclass cls){
    char report[256]="RV32_FAIL allocation";
    run(report);
    return (*env)->NewStringUTF(env,report);
}
#else
int main(void){char report[256]="allocation";int ok=run(report);puts(report);return !ok;}
#endif
