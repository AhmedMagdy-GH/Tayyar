#!/bin/sh
set -eu

destination=${1:?Usage: install-pnpm.sh DESTINATION glibc|musl}
libc=${2:?Specify glibc or musl}
version=12.29.0

case "$(uname -m):$libc" in
    x86_64:glibc)
        asset=pnpm-linux-x64.tar.gz
        sha256=a53b536f534d100d1b1d7e7409495910bd52b2014a73156ae1dd463db8b61eaf
        ;;
    x86_64:musl)
        asset=pnpm-linux-x64-musl.tar.gz
        sha256=c996895e2487dc6946336576d188f24ac2ed315759f109bea0ef529deeac3b06
        ;;
    aarch64:glibc)
        asset=pnpm-linux-arm64.tar.gz
        sha256=62da1af9a1f23233c9871b5501cfc5ba380d985f9e584018871314d7359780e2
        ;;
    aarch64:musl)
        asset=pnpm-linux-arm64-musl.tar.gz
        sha256=0743d9881b6fb531ed44c0c92fde9a064e77c0227d9762794e5efe4a5b7bad01
        ;;
    *)
        echo "Unsupported pnpm release platform: $(uname -m) $libc" >&2
        exit 1
        ;;
esac

archive=$(mktemp)
trap 'rm -f "$archive"' EXIT
wget -q -O "$archive" "https://github.com/pnpm/pnpm/releases/download/v$version/$asset"
printf '%s  %s\n' "$sha256" "$archive" | sha256sum -c -
mkdir -p "$destination"
tar -xzf "$archive" -C "$destination"
test "$("$destination/pnpm" --version)" = "$version"
