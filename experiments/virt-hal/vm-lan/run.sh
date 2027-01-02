#!/bin/bash
set -euo pipefail
test "$(id -u)" != 0
# No host network changes. Configure only an ephemeral namespace and drop privileges.
sudo unshare --net -- bash -euc '
  ip link set lo up
  ip link add mkprivate type dummy
  ip addr add 192.168.87.10/32 dev mkprivate
  ip addr add 192.168.87.11/32 dev mkprivate
  ip link set mkprivate up
  test -z "$(ip route show default)"
  exec setpriv --reuid="$1" --regid="$2" --clear-groups --no-new-privs /usr/bin/python3 -I "$3"
' lab "$(id -u)" "$(id -g)" "$(realpath "$(dirname "$0")/lab.py")"
