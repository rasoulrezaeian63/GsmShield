#!/usr/bin/env bash
set -euo pipefail

root_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ndk_dir="${NDK_HOME:?Set NDK_HOME to the Android NDK directory}"
strongswan_revision="c9ee45a62acdf39abc0a4a8935d18e67901b8a00"
openssl_revision="45e844fa2a14ec92d146bd8f5778ac130b6625fb"
abis="armeabi-v7a arm64-v8a x86 x86_64"

if [[ ! -x "$ndk_dir/ndk-build" ]]; then
    printf 'Android NDK build tool not found: %s\n' "$ndk_dir/ndk-build" >&2
    exit 1
fi

work_dir="$(mktemp -d)"
trap 'rm -rf -- "$work_dir"' EXIT

git clone --quiet --depth 1 --branch 6.2.0 https://github.com/strongswan/strongswan.git "$work_dir/strongswan"
git clone --quiet --depth 1 --branch openssl-3.5.9 https://github.com/openssl/openssl.git "$work_dir/openssl"
[[ "$(git -C "$work_dir/strongswan" rev-parse HEAD)" == "$strongswan_revision" ]]
[[ "$(git -C "$work_dir/openssl" rev-parse HEAD)" == "$openssl_revision" ]]

(
    cd "$work_dir/strongswan"
    ./autogen.sh
    ./configure
    make -j "$(nproc)"
    make distclean
)

ANDROID_NDK_ROOT="$ndk_dir" OPENSSL_SRC="$work_dir/openssl" NO_DOCKER=1 ABIS="$abis" MIN_SDK=29 \
    "$work_dir/strongswan/src/frontends/android/openssl/build.sh"

android_dir="$work_dir/strongswan/src/frontends/android/app"
scheduler="$android_dir/src/main/jni/libandroidbridge/backend/android_scheduler.c"
grep -q '^#define DEFAULT_SCHEDULER_THRESHOLD 3000$' "$scheduler"
sed -i 's/^#define DEFAULT_SCHEDULER_THRESHOLD 3000$/#define DEFAULT_SCHEDULER_THRESHOLD 30000/' "$scheduler"
java_out="$root_dir/V2rayNG/app/build/generated/strongswan/java/org/strongswan/android/logic"
mkdir -p "$java_out"
for helper in SimpleFetcher Scheduler NetworkManager; do
    cp "$android_dir/src/main/java/org/strongswan/android/logic/$helper.java" "$java_out/"
done
"$ndk_dir/ndk-build" -j "$(nproc)" \
    NDK_PROJECT_PATH="$android_dir" \
    APP_BUILD_SCRIPT="$android_dir/src/main/jni/Android.mk" \
    NDK_APPLICATION_MK="$android_dir/src/main/jni/Application.mk" \
    NDK_OUT="$work_dir/obj" \
    NDK_LIBS_OUT="$work_dir/libs" \
    "APP_ABI=$abis" \
    APP_PLATFORM=android-29

for abi in $abis; do
    for library in libandroidbridge.so libstrongswan.so libcharon.so libipsec.so; do
        [[ -f "$work_dir/libs/$abi/$library" ]] || {
            printf 'Missing %s for %s\n' "$library" "$abi" >&2
            exit 1
        }
    done
done

for abi in $abis; do
    mkdir -p "$root_dir/libs-strongswan/$abi"
    cp "$work_dir/libs/$abi/"*.so "$root_dir/libs-strongswan/$abi/"
done
