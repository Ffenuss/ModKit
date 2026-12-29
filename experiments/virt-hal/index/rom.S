// SPDX-License-Identifier: Apache-2.0
// One CPU. QEMU 9.2 virt secure flash. No RAM-based boot input.
.global _start
_start:
    mrs x0,CurrentEL
    cmp x0,#12
    b.ne halt
    mov x1,#0x09040000
    mov w0,#'S'
    str w0,[x1]
    // Read exactly one fresh capability and echo it with slot 0, value 9.
    mov w2,#32
1:  ldr w0,[x1,#24]
    tbnz w0,#4,1b
    ldr w0,[x1]
    str w0,[x1]
    subs w2,w2,#1
    b.ne 1b
    mov w0,#9
    str w0,[x1]
2:  ldr w0,[x1,#24]
    tbnz w0,#4,2b
    ldr w0,[x1]
    cmp w0,#'C'
    b.ne halt
    // Host has consumed and closed its write gate. No SMC handler.
    adr x2,normal
    adr x3,end
    mov x4,#0x40100000
    msr elr_el3,x4
3:  ldr w5,[x2],#4
    str w5,[x4],#4
    cmp x2,x3
    b.lo 3b
    dsb sy
    ic iallu
    dsb sy
    isb
    mov x0,#0x431
    msr scr_el3,x0
    mov x0,#0x3c5
    msr spsr_el3,x0
    isb
    eret
halt:
    wfi
    b halt

.balign 2048
normal:
    adr x0,vectors
    msr vbar_el1,x0
    isb
    mrs x0,CurrentEL
    cmp x0,#4
    b.ne stop
    mov x6,#0x09000000
    mov w0,#'N'
    str w0,[x6]
    mov x7,#0x09040000
    mov w8,#'X'
    mov w9,#0
attempt:
    str w8,[x7]
    dsb sy
    mov w0,#'D'
    str w0,[x6]
    add w0,w9,#48
    str w0,[x6]
stop:
    wfi
    b stop
.balign 2048
vectors:
    .space 512
    mrs x0,esr_el1
    lsr x0,x0,#26
    cmp x0,#0x25
    b.ne stop
    mrs x0,far_el1
    cmp x0,x7
    b.ne stop
    mrs x0,elr_el1
    adr x2,attempt
    cmp x0,x2
    b.ne stop
    add x0,x0,#4
    msr elr_el1,x0
    mov w9,#1
    eret
end:
