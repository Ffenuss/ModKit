set -euo pipefail
mkdir proof
export LC_ALL=C TZ=UTC
bash composer.sh
for n in A B;do
 mkdir "$n"
 cp *.sh *.py *.lock "$n/"
 for d in gbm hal-src site hidl-gen hostlib unique_fd.h NativeHandle.cpp ref;do ln -s "$PWD/$d" "$n/$d"; done
 (cd "$n"
 bash aidl15.sh
 ORDER_TEST=1 bash allocator15.sh
 sha256sum *.o allocator-service reversed mapper.minigbm.so >"../proof/$n.txt"
 )
done
diff -u proof/{A,B}.txt
cmp A/allocator-service B/allocator-service
cmp A/mapper.minigbm.so B/mapper.minigbm.so
echo MATCH_GRAPHICS
