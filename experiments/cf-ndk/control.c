// SPDX-License-Identifier: MIT
// Checks that this APK can launch a normal NDK PIE in its own app sandbox.
#include <unistd.h>
int main(void) { return getuid() >= 10000 && getuid() == geteuid() ? 0 : 1; }
