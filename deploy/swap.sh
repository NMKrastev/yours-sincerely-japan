#!/bin/bash
# Gives the server 2 GB of swap: disk space the system can use when memory runs short, so a busy moment slows the
# site down instead of stopping a program. Run it once, with sudo; running it again changes nothing.
#
#   sudo ./swap.sh
#
# Swappiness 10: memory is used first, the swap only when it is really needed.
set -euo pipefail

FILE=/swapfile
SIZE_MB=2048

if [ "$(id -u)" != 0 ]; then echo "Run it with sudo: sudo ./swap.sh" >&2; exit 1; fi

if ! swapon --show=NAME --noheadings | grep -qx "$FILE"; then
  if [ ! -f "$FILE" ]; then
    # fallocate is quick; dd works on every file system.
    fallocate -l "${SIZE_MB}M" "$FILE" 2>/dev/null || dd if=/dev/zero of="$FILE" bs=1M count="$SIZE_MB" status=none
  fi
  chmod 600 "$FILE"
  # Also when an earlier run stopped halfway: the file isn't in use, so it can be prepared again.
  mkswap "$FILE" > /dev/null
  swapon "$FILE"
fi

# Still there after a restart of the server.
grep -qE "^${FILE}[[:space:]]" /etc/fstab || echo "$FILE none swap sw 0 0" >> /etc/fstab

echo 'vm.swappiness = 10' > /etc/sysctl.d/99-yours-sincerely-japan-swap.conf
sysctl -q -p /etc/sysctl.d/99-yours-sincerely-japan-swap.conf

swapon --show
