set -euo pipefail
sha256sum -c audio-product/artifacts.sha256
cat audio-product/install.py >> mesa-bsp/install.py
sed -e 's/3862e62370033f16c2877f6e2105677838900aecff825e095b14be51c4f60c7f/fda923781419a689ce9eaade3ea846f33857e14ace85bfefa4cba3f1ac5b6b0b/' -e 's/7e9c26f6b493ce274ccd0444b86eb4efa9d114cd8a0b7bc1166638060f216c3f/c21056bec1353651797a167ebc4bb36437aa0e52e27f0af10074e95d9a0fe531/' mesa-bsp/vendor.sh > audio-build.sh
trap 'tail -20 report/compat.txt || true' EXIT
bash audio-build.sh
grep -E 'audio.*aidl|libdownmixaidl' report/needed.txt
grep -E 'android.hardware.audio.(core.IModule|effect.IFactory|core.IConfig)/default' ref/system/system/etc/selinux/plat_service_contexts
grep hal_audio_default_exec target/vendor/etc/selinux/vendor_file_contexts
grep -x CONFIG_SND_VIRTIO=y virt-v1.config
