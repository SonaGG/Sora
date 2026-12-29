import hashlib
import pathlib
import re
import shutil
import sys
import tarfile
import tempfile
import urllib.request
import zipfile

JETBRAINS = "https://download.jetbrains.com/kotlin/native"
MAVEN = "https://repo1.maven.org/maven2/org/jetbrains/kotlin/kotlin-native-prebuilt/2.4.21/kotlin-native-prebuilt-2.4.21"

UNUSED_TARGETS = "AMDGPU|ARM|AVR|BPF|Hexagon|Lanai|LoongArch|MSP430|Mips|NVPTX|PowerPC|RISCV|SPIRV|Sparc|SystemZ|VE[ACDI]|WebAssembly|XCore|Exegesis"
UNUSED_LIBRARIES = re.compile(rf"lib/(lib)?(clang[A-Z.-]|LTO|Remarks|IndexStore|CASPluginTest|LLVM-C|LLVM({UNUSED_TARGETS})|LLVM\.|lldb|flang|FIR|HLFIR|MLIR|mlir|Flang|Fortran|CUF|Polly|bolt)")
TOOLS = "clang|clang\\+\\+|clang-21|lld|ld\\.lld|ld64\\.lld|dsymutil|llvm-(ar|ranlib|objdump|dwarfdump|nm|objcopy|strip|readobj|readelf|dlltool)"
USED_TOOLS = re.compile(rf"bin/({TOOLS})(\.exe)?$")
UNUSED_SHARES = re.compile(r"(share|libexec|local|lib/cmake/(clang|flang|mlir|openmp|offload))/|lib/(python|libear|libscanbuild|[a-z0-9_-]*-linux-gnu|ompt|objects-)")
UNUSED_KLIBS = re.compile(r"(klib/commonized|sources)/|klib/platform/(android|ios|tvos|watchos|linux_arm32)")

LINUX_X64 = "x86_64-unknown-linux-gnu-gcc-8.3.0-glibc-2.19-kernel-4.9-2"
LINUX_ARM64 = "aarch64-unknown-linux-gnu-gcc-8.3.0-glibc-2.25-kernel-4.9-2"
MINGW = "msys2-mingw-w64-x86_64-2"

LLVM = {
    "windows-x64": ("llvm-21-x86_64-windows-dev-150", f"{JETBRAINS}/resources/llvm/21-x86_64-windows/llvm-21-x86_64-windows-dev-150.zip"),
    "linux-x64": ("llvm-21-x86_64-linux-dev-116", f"{JETBRAINS}/resources/llvm/21-x86_64-linux/llvm-21-x86_64-linux-dev-116.tar.gz"),
    "macos-arm64": ("llvm-21-aarch64-macos-dev-97", f"{JETBRAINS}/resources/llvm/21-aarch64-macos/llvm-21-aarch64-macos-dev-97.tar.gz"),
    "macos-x64": ("llvm-21-x86_64-macos-dev-83", f"{JETBRAINS}/resources/llvm/21-x86_64-macos/llvm-21-x86_64-macos-dev-83.tar.gz"),
}

KOTLIN = {
    "windows-x64": ("windows-x86_64", "zip"),
    "windows-arm64": ("windows-x86_64", "zip"),
    "linux-x64": ("linux-x86_64", "tar.gz"),
    "linux-arm64": ("linux-x86_64", "tar.gz"),
    "macos-arm64": ("macos-aarch64", "tar.gz"),
    "macos-x64": ("macos-x86_64", "tar.gz"),
}


def keep_all(name):
    return "keep"


def keep_llvm(name):
    if UNUSED_SHARES.match(name):
        return "drop"
    if name.startswith("bin/") and not USED_TOOLS.match(name):
        return "empty"
    return "empty" if UNUSED_LIBRARIES.match(name) else "keep"


def keep_kotlin(name):
    return "drop" if UNUSED_KLIBS.match(name) else "keep"


def checksums():
    lines = pathlib.Path(__file__).with_name("toolchain.sha256").read_text().split("\n")
    return {name: digest for digest, name in (line.split() for line in lines if line)}


def download(url, directory):
    archive = pathlib.Path(directory, url.rsplit("/", 1)[1])
    digest = hashlib.sha256()
    print(f"Downloading {url}", flush=True)
    with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "sora-toolchain"})) as source, archive.open("wb") as target:
        while block := source.read(1 << 20):
            digest.update(block)
            target.write(block)
    expected = checksums().get(archive.name)
    if digest.hexdigest() != expected:
        sys.exit(f"{archive.name} has the checksum {digest.hexdigest()}, expected {expected}")
    return archive


def entries(archive):
    if archive.suffix == ".zip":
        with zipfile.ZipFile(archive) as contents:
            for entry in contents.infolist():
                if not entry.is_dir():
                    yield entry.filename, contents.open(entry), None, 0o755
    else:
        with tarfile.open(archive, "r|*") as contents:
            for entry in contents:
                if entry.issym() or entry.islnk():
                    yield entry.name, None, entry, 0
                elif entry.isfile():
                    yield entry.name, contents.extractfile(entry), None, entry.mode


def link(entry, file, root):
    file.unlink(missing_ok=True)
    if entry.issym():
        file.symlink_to(entry.linkname)
    else:
        file.hardlink_to(root / entry.linkname.split("/", 1)[1])


def extract(archive, target, decide):
    partial = target.with_name(target.name + ".partial")
    shutil.rmtree(partial, ignore_errors=True)
    for path, source, special, mode in entries(archive):
        name = path.removeprefix("./").split("/", 1)[-1]
        decision = decide(name)
        if decision == "drop":
            continue
        file = partial / name
        file.parent.mkdir(parents=True, exist_ok=True)
        if decision == "empty":
            file.touch()
        elif special:
            link(special, file, partial)
        else:
            with file.open("wb") as output:
                shutil.copyfileobj(source, output, 1 << 20)
            file.chmod(mode | 0o600)
    partial.rename(target)


def mark_extracted(dependencies, name):
    marker = dependencies / ".extracted"
    names = marker.read_text().split() if marker.exists() else []
    if name not in names:
        marker.write_text("\n".join([*names, name]) + "\n")


def install(url, target, decide):
    if target.exists():
        return
    target.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=target.parent) as directory:
        extract(download(url, directory), target, decide)
    print(f"Installed {target.name}", flush=True)


def main(host, konan):
    konan = pathlib.Path(konan).expanduser()
    dependencies = konan / "dependencies"
    if host in LLVM:
        name, url = LLVM[host]
        install(url, dependencies / name, keep_llvm)
    platform, extension = KOTLIN[host]
    install(f"{MAVEN}-{platform}.{extension}", konan / f"kotlin-native-prebuilt-{platform}-2.4.21", keep_kotlin)
    for name in (LINUX_X64, LINUX_ARM64, MINGW):
        install(f"{JETBRAINS}/{name}.tar.gz", dependencies / name, keep_all)
        mark_extracted(dependencies, name)


if __name__ == "__main__":
    main(*sys.argv[1:])
