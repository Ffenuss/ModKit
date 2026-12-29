set -euo pipefail
sudo apt-get update -qq && sudo apt-get install -y erofs-utils cpio lz4
bash archives.sh
bash reference.sh
bash boot-parts.sh
