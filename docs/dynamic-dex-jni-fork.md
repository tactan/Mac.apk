# Experimental dynamic DEX/JNI compatibility fixes

Base: upstream `1.0.2404`, commit `8e35b3ae61872b1c180381ec1c80ee422ce33553`.

This is an independent experimental compatibility patch, not an upstream release.
No application-specific names, protected code modifications, credentials, or
third-party APK/JAR files are included.

## Changes

- Preserve non-code resources in converted DEX archives. Exclude source JVM
  classes, root DEX code and signing/manifest metadata; do not extract ZIP
  entries to arbitrary filesystem paths. Include source archive identity in
  the conversion cache key and check for concurrent changes.
- Restore the converter's existing host native-load redirect for
  `System.load`, `Runtime.load`, and Android `System.mapLibraryName`.
- For dynamic child class loaders, pass the actual defining Java class to
  HotSpot's caller-explicit `Runtime.load0`. Keep the existing ELF conversion
  pipeline and thread-local JNI context. Do not retry a failed JNI initializer
  through an unrelated loader. This does not bypass JNI_OnLoad or its checks.
- Own the native image's debug name; it must outlive a Mach-O wrapper unloaded
  after a failed JNI load. A dangling wrapper-owned name is a plausible cause
  of a crash during later DT_NEEDED/relocation basename lookups. This is not a
  full audit of native image unloading, registry concurrency or other lifetimes.

## Validation and limits

The CI smoke fixture builds a tiny DEX archive twice, with identical code but
separate resources, checks the resource and cache behavior, tests redirect
lookup, and loads a host JNI library against the plugin's defining class. It
is a synthetic regression, not a test of the Android ELF or an actual app.
The official build script packages an ad-hoc signed, non-notarized DMG; private
upstream test tooling and private optional runtime data are not included.
A successful build is not proof of end-to-end application compatibility.

When testing, use a fresh APK installation and the new shared runtime, without
manual cache patches. Keep the official installer and crash reports privately.
