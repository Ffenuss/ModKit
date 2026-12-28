// SPDX-License-Identifier: GPL-2.0-or-later
#include <stdio.h>
#include <stdlib.h>
#include <sys/prctl.h>
#include <unistd.h>
#include <signal.h>

// Limit lifetime even if the owner dies during process creation.
__attribute__((constructor)) static void modkit_guard(void)
{
    const char *owner = getenv("MODKIT_OWNER");
    if (!owner || prctl(PR_SET_PDEATHSIG, SIGKILL, 0, 0, 0) ||
        getppid() != atoi(owner)) {
        _exit(125);
    }
    printf("CHILD %d\n", (int)getpid());
    fflush(stdout);
}
