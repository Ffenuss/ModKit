#!/usr/bin/env bash
set -euo pipefail
rev=fdeda5eeff62ae38ffd548a5de150cba5e86ed08
git init -q device
git -C device fetch --depth=1 https://github.com/rust-vmm/vhost-device.git "$rev"
git -C device checkout --detach FETCH_HEAD
cd device
test "$(git rev-parse HEAD)" = "$rev"
sha256sum Cargo.lock
target="$1-linux-android"
ndk="$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin"
rustup toolchain install 1.94.0 --profile minimal --target "$target"
export RUSTFLAGS="-C linker=$ndk/${target}30-clang -C link-arg=-Wl,-z,max-page-size=16384"
cargo +1.94.0 build --release --locked --target "$target" -p vhost-device-vsock --no-default-features
sha256sum "target/$target/release/vhost-device-vsock"
