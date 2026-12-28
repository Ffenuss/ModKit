// Own freestanding AArch64 guest. virt PL011, single CPU, no firmware.
.global _start
_start:
    mov x20, #0x09000000
    adr x21, state
    mov w0, #'R'
    bl send
loop:
    bl recv
    cmp w0, #'G'
    b.eq get
    cmp w0, #'S'
    b.ne loop
    bl recv
    strb w0, [x21]
    mov w0, #'K'
    bl send
    b loop
get:
    ldrb w0, [x21]
    bl send
    b loop
recv:
    ldr w1, [x20,#24]
    tbnz w1, #4, recv
    ldrb w0, [x20]
    ret
send:
    ldr w1, [x20,#24]
    tbnz w1, #5, send
    strb w0, [x20]
    ret
.balign 8
state: .byte 48
