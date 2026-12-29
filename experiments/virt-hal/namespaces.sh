set -euo pipefail
{
find ref/system/system/etc -iname '*llndk*' -o -iname '*linker*'
find target/apex -name linker.config.pb | wc -l
find ref/system/system/bin -name linkerconfig -exec file {} \;
find ota/bin -iname '*linker*'
for x in ref/system/system/etc/llndk*.txt;do
 [[ -f $x ]] || continue
 echo "$x"
 awk '$3 ~ /^ref/ || $3=="unresolved/APEX" {print $2}' report/needed.txt | sort -u | while read -r lib;do
   if grep -Fxq "$lib" "$x";then echo "LLNDK $lib";else echo "REVIEW $lib";fi
 done
done
} | tee report/linker.txt
