/*
 * An empty library, built for every ABI the model engine does not support (armeabi-v7a, x86, x86_64).
 * The engine itself is arm64-v8a only; an APK whose native libraries cover none of a device's ABIs
 * does not install at all, so this keeps the keyboard installable there. NativeLlm.ensureLoaded()
 * reports the model as unavailable on those devices and never loads anything.
 */
