import os
import pathlib
import subprocess

GAMES = pathlib.Path(__file__).resolve().parent
ROOT = GAMES.parent.parent
OUTPUT = GAMES / "build" / "programs"
JAVA = pathlib.Path(os.environ.get("JAVA_HOME", "C:/Program Files/Java/27"))
KONAN = pathlib.Path(os.environ.get("KONAN_HOME", pathlib.Path.home() / ".konan/kotlin-native-prebuilt-windows-x86_64-2.4.21"))
VULKAN = pathlib.Path(os.environ.get("VULKAN_SDK", "C:/VulkanSDK/1.4.363.0"))
PACKAGE = "gg.sona.sora.games"
JAR = GAMES / "build" / "libs" / "games.jar"
SHARED = ["common", "world", "raycaster"]
NATIVE = ["programs", "native", "vulkan"]


def run(command, **options):
    result = subprocess.run([str(part) for part in command], capture_output=True, text=True, **options)
    if result.returncode:
        raise SystemExit(f"{command[0]} failed:\n{result.stdout[-4000:]}\n{result.stderr[-4000:]}")


def stock(*arguments):
    jar = KONAN / "konan/lib/kotlin-native-compiler-embeddable.jar"
    options = [f"-Dkonan.home={KONAN}", f"-Djava.library.path={KONAN / 'konan/nativelib'}", "--enable-native-access=ALL-UNNAMED"]
    run([JAVA / "bin/java", *options, "-cp", jar, "org.jetbrains.kotlin.cli.utilities.MainKt", *arguments], cwd=OUTPUT)


def sora(output, entry, klibs):
    options = [
        "--enable-native-access=ALL-UNNAMED",
        f"-Dsora.native.dir={ROOT / 'native/llvm/build/native'}",
        f"-Dsora.runtime.dir={ROOT / 'native/runtime/build'}",
        f"-Dsora.dependencies={pathlib.Path.home() / '.konan/dependencies'}",
    ]
    libraries = ROOT / "compiler/build/install/compiler/lib/*"
    platform = sorted((KONAN / "klib/platform/mingw_x64").iterdir())
    command = [JAVA / "bin/java", *options, "-cp", libraries, "gg.sona.sora.compiler.Main", output, entry]
    run([*command, *klibs, *platform, KONAN / "klib/common/stdlib"], cwd=OUTPUT)


def build_vulkan():
    for stage in ("vert", "frag"):
        run([VULKAN / "Bin/glslc.exe", "-O", GAMES / f"shaders/quad.{stage}", "-o", OUTPUT / f"quad.{stage}.spv"])
    definition = [
        "headers = vulkan/vulkan.h",
        "headerFilter = vulkan/*",
        "package = vulkan",
        f"compilerOpts = -DVK_USE_PLATFORM_WIN32_KHR -I{(VULKAN / 'Include').as_posix()}",
        f"linkerOpts = -L{(VULKAN / 'Lib').as_posix()} -lvulkan-1",
    ]
    (OUTPUT / "vulkan.def").write_text("\n".join(definition) + "\n")
    stock("cinterop", "-def", "vulkan.def", "-o", "vulkan")


def build_library():
    groups = {"common": SHARED, "native": NATIVE}
    sources = [(name, file) for name, folders in groups.items() for folder in folders for file in (GAMES / "src" / folder).rglob("*.kt")]
    fragments = ",".join(f"{name}:{file}" for name, file in sources)
    options = ["-Xmulti-platform", "-Xfragments=common,native", "-Xfragment-refines=native:common", f"-Xfragment-sources={fragments}"]
    stock("konanc", "-nowarn", "-p", "library", "-l", "vulkan.klib", "-o", "games", *options, *(file for _, file in sources))


def build(programs):
    OUTPUT.mkdir(parents=True, exist_ok=True)
    tasks = [":native:llvm:assemble", ":native:runtime:assemble", ":compiler:installDist", ":bench:games:jar"]
    run([ROOT / "gradlew.bat", "-p", ROOT, *tasks, "-q"], env={**os.environ, "JAVA_HOME": str(JAVA)})
    build_vulkan()
    build_library()
    for program in programs:
        stock("konanc", "-nowarn", "-opt", "-l", "vulkan.klib", "-l", "games.klib", "-e", f"{PACKAGE}.{program}.main", "-o", f"stock-{program}")
        sora(OUTPUT / f"sora-{program}.exe", f"{PACKAGE}.{program}/main", ["games.klib", "vulkan.klib"])


def command(tool, program):
    if tool != "jvm":
        return [OUTPUT / f"{tool}-{program}.exe"]
    return [JAVA / "bin/java", "--enable-native-access=ALL-UNNAMED", "-Xmx2g", "-cp", JAR, f"{PACKAGE}.{program}.MainKt"]


def size(tool, program):
    return JAR.stat().st_size if tool == "jvm" else command(tool, program)[0].stat().st_size
