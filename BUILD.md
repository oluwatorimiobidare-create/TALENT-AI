# Building TALENT

The project uses Java, Node.js and Termux.

Android requirements:
- Android 8.0 or newer
- Android SDK platform 33 for compilation
- AAPT2, ECJ, D8, Java and APKSigner

On a compatible Termux environment, run:

    bash build.sh

The script expects the Android platform files and build tools to be installed.

On Android 17, Debian through proot-distro may be needed for D8 and APKSigner due to Java compatibility issues.

The default build script uses a development signing key.
Official releases use a separate private release key.

Online AI requires Node.js and the local backend on port 8788.
Never include API credentials in source code.
