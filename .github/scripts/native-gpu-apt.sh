#!/usr/bin/env bash
# CACHE_DIRECTORY installs missing/old native GPU build tools on Ubuntu CI and
# caches authenticated .debs. llvm23-source configures the shared LLVM source;
# runtime-tests SDK_DIRECTORY installs LLVM 23 and pinned Vulkan validation tools.
set -euo pipefail

: "${RUNNER_TEMP:?this helper is for a disposable GitHub runner}"
sources=/etc/apt/sources.list.d/ubuntu.sources
apt_opts=(-o "Dir::Etc::sourcelist=$sources" -o Dir::Etc::sourceparts=-
  -o Acquire::Retries=2 -o Acquire::http::Timeout=30 -o Acquire::https::Timeout=30)

setup_llvm23_source() {
  if [[ ! -f /etc/apt/sources.list.d/llvm-23.list ]]; then
    curl -fsSL https://apt.llvm.org/llvm-snapshot.gpg.key \
      | sudo gpg --dearmor --yes -o /usr/share/keyrings/llvm-archive-keyring.gpg
    echo "deb [signed-by=/usr/share/keyrings/llvm-archive-keyring.gpg] https://apt.llvm.org/noble/ llvm-toolchain-noble-23 main" \
      | sudo tee /etc/apt/sources.list.d/llvm-23.list >/dev/null
  fi
}

case ${1:-} in
  llvm23-source)
    setup_llvm23_source
    exit 0
    ;;
  runtime-tests)
    sdk=${2:?usage: native-gpu-apt.sh runtime-tests SDK_DIRECTORY}
    setup_llvm23_source
    # Update only the two required signed sources, retaining both sets of lists.
    sudo apt-get "${apt_opts[@]}" -o APT::Get::List-Cleanup=0 update -qq
    sudo apt-get -o Dir::Etc::sourcelist=/etc/apt/sources.list.d/llvm-23.list \
      -o Dir::Etc::sourceparts=- -o APT::Get::List-Cleanup=0 update -qq
    sudo apt-get install -y --no-install-recommends libvulkan1 mesa-vulkan-drivers llvm-23
    llvm_as=/usr/lib/llvm-23/bin/llvm-as
    "$llvm_as" --version

    # Match prepared Metal2Vulkan's scripts/validation-layer and lavapipe-image/pin.
    version=1.4.363.0
    sha256=197962f5cbf80baf2775a03336a01cee7c8745686c65aaa70d3f751ade4d7e43
    if [[ ! -s $sdk/SHA256SUMS ]] || ! (cd "$sdk" && sha256sum --check SHA256SUMS); then
      archive=$(mktemp "$RUNNER_TEMP/vulkan-sdk.XXXXXXXX.tar.xz")
      curl -fLSs --connect-timeout 30 --max-time 600 \
        "https://sdk.lunarg.com/sdk/download/$version/linux/vulkansdk-linux-x86_64-$version.tar.xz" \
        -o "$archive"
      printf '%s  %s\n' "$sha256" "$archive" | sha256sum --check -
      mkdir -p "$sdk"
      tar -xJf "$archive" -C "$sdk" --strip-components=2 \
        "$version/x86_64/lib/libVkLayer_khronos_validation.so" \
        "$version/x86_64/share/vulkan/explicit_layer.d/VkLayer_khronos_validation.json" \
        "$version/x86_64/bin/vulkaninfo"
      (cd "$sdk" && sha256sum lib/libVkLayer_khronos_validation.so \
        share/vulkan/explicit_layer.d/VkLayer_khronos_validation.json bin/vulkaninfo > SHA256SUMS)
    fi
    layer_path="$sdk/share/vulkan/explicit_layer.d"
    jq -e '.layer.name == "VK_LAYER_KHRONOS_validation" and .layer.api_version == "1.4.363"' \
      "$layer_path/VkLayer_khronos_validation.json"
    export LD_LIBRARY_PATH="$sdk/lib${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
    linkage=$(ldd "$sdk/lib/libVkLayer_khronos_validation.so")
    printf '%s\n' "$linkage"
    [[ $linkage != *'not found'* ]] || { echo '::error::Vulkan validation dependency is missing'; exit 1; }
    printf 'METAL2VULKAN_LLVM_AS=%s\nVK_LAYER_PATH=%s\nLD_LIBRARY_PATH=%s\n' \
      "$llvm_as" "$layer_path" "$LD_LIBRARY_PATH" >> "${GITHUB_ENV:?}"
    exit 0
    ;;
esac

cache=${1:?usage: native-gpu-apt.sh CACHE_DIRECTORY | llvm23-source | runtime-tests SDK_DIRECTORY}

version_at_least() {
  local version=$1 major=$2 minor=$3
  [[ $version =~ ^([0-9]+)\.([0-9]+)($|[.]) ]] &&
    (( 10#${BASH_REMATCH[1]} > major ||
      (10#${BASH_REMATCH[1]} == major && 10#${BASH_REMATCH[2]} >= minor) ))
}

missing_tools() {
  local version
  # Ubuntu 24.04 ships CMake 3.28 and Ninja 1.11; keep compatible newer tools
  # the runner already provides rather than fetching redundant Ubuntu packages.
  version=$(cmake --version 2>/dev/null | awk 'NR == 1 {print $3}') || version=
  version_at_least "$version" 3 28 || printf '%s\n' cmake
  version=$(ninja --version 2>/dev/null) || version=
  version_at_least "$version" 1 11 || printf '%s\n' ninja-build
  for tool in pkg-config bison flex; do
    command -v "$tool" >/dev/null || printf '%s\n' "$tool"
  done
  # glslangValidator reports "Glslang Version: <epoch>:<version>".
  version=$(glslangValidator --version 2>/dev/null | awk '$1=="Glslang" && $2=="Version:" {print $3}') || version=
  version_at_least "${version##*:}" 12 2 || printf '%s\n' glslang-tools
  return 0
}

missing=$(missing_tools)
if [[ -z $missing ]]; then
  echo "native-gpu apt: runner tools already meet build requirements"
  exit 0
fi
mapfile -t packages <<< "$missing"
printf 'native-gpu apt: missing packages: %s\n' "${packages[*]}"

shopt -s nullglob
# The cache is keyed by runner image, sources and week, and only main can
# populate it. Check the manifest before installing the exact local .debs.
if [[ -s "$cache/SHA256SUMS" ]] &&
   (cd "$cache"; debs=(./*.deb); (( ${#debs[@]} )) &&
     sha256sum -- "${debs[@]}" | cmp -s SHA256SUMS -) &&
   sudo apt-get "${apt_opts[@]}" --no-download install -y --no-install-recommends "$cache"/*.deb &&
   [[ -z $(missing_tools) ]]; then
  echo "native-gpu apt: restored verified tools without a network install"
  exit 0
fi

# No usable cache. Keep Ubuntu's signed source and authentication policy.
work=$(mktemp -d "$RUNNER_TEMP/native-gpu-apt.XXXXXXXX")
trap 'sudo rm -rf -- "$work"' EXIT
chmod 0755 "$work"
mkdir "$work/archives"
archives=(-o "Dir::Cache::archives=$work/archives")
sudo apt-get "${apt_opts[@]}" update -qq
sudo apt-get "${apt_opts[@]}" "${archives[@]}" --download-only install -y --no-install-recommends "${packages[@]}"
# Copy before install: apt may delete its own downloads after installation.
debs=("$work/archives"/*.deb)
mkdir "$work/downloads"
if (( ${#debs[@]} )); then
  cp -- "${debs[@]}" "$work/downloads"
fi
sudo apt-get "${apt_opts[@]}" "${archives[@]}" --no-download install -y --no-install-recommends "${packages[@]}"
missing=$(missing_tools)
if [[ -n $missing ]]; then
  printf '::error::native GPU build tools still missing or too old: %s\n' "$missing"
  exit 1
fi
if (( ${#debs[@]} )); then
  mkdir -p "$cache"
  rm -f -- "$cache"/*.deb "$cache/SHA256SUMS"
  cp -- "$work/downloads"/*.deb "$cache"
  (cd "$cache"; sha256sum -- ./*.deb > SHA256SUMS)
fi
echo "native-gpu apt: installed missing tools from Ubuntu"
