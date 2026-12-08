import os
import subprocess
import sys


def main():
    rustc, *args = sys.argv[1:]
    target = next(
        (arg.removeprefix("--target=") for arg in args if arg.startswith("--target=")),
        None,
    )
    if "--target" in args:
        target = args[args.index("--target") + 1]
    # Cargo compiles build scripts and proc macros for Windows even in an Android build.
    if target in (None, "x86_64-pc-windows-gnu") and "--crate-name" in args:
        args.extend(("-C", "link-self-contained=yes", "-L", f"native={os.environ['EON_RUST_HOST_LIBRARIES']}"))
    return subprocess.call([rustc, *args])


if __name__ == "__main__":
    sys.exit(main())
