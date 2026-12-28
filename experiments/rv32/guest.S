.section .text
.global _start
_start:
    la t0, handler
    csrw mtvec, t0
    la t0, user
    csrw mepc, t0
    csrw mstatus, zero
    li s0, 0x80001000
    mret
user:
    lw t0, 0(s0)
    li a0, 0
sum:
    add a0, a0, t0
    addi t0, t0, -1
    bnez t0, sum
    ecall
    sw a0, 12(s0)
    li t1, 0x80010000
    lw t2, 0(t1)
fail:
    j fail
handler:
    csrr t3, mcause
    li t4, 8
    bne t3, t4, fault
    sw t3, 4(s0)
    sw a0, 8(s0)
    addi a0, a0, 1
    csrr t4, mepc
    addi t4, t4, 4
    csrw mepc, t4
    mret
fault:
    sw t3, 16(s0)
    csrr t4, mtval
    sw t4, 20(s0)
    wfi
    j fail
