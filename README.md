# ProtoHax (Forward Only)

Minecraft Bedrock Edition VPN traffic forwarder (relay) for Android — **forward-only build, no cheat injection**.

- Package: `dev.sora.protohax.forwarder` v1.1.0 (minSdk 28 / targetSdk 33)
- Original upstream: [SkidderMC/ProtoHax-Android](https://github.com/SkidderMC/ProtoHax-Android) `forward-only` branch
- Go core: self-built from [TheMeow233/LibMITM](https://github.com/TheMeow233/LibMITM) (gVisor netstack based packet redirect library) with patches, via gomobile

## How it works

The app runs a `VpnService` that captures only the target app's traffic (default `com.mojang.minecraftpe`),
hands the TUN fd to the Go core (`libgojni.so`), which terminates connections in a userspace gVisor netstack
and re-forwards all UDP/TCP packets to the configured target (default `192.168.2.1:19132`).
No MITM packet injection — this is the "Forward Only" variant.

## Build the APK

Requirements: JDK 17, Android SDK (platform 33, build-tools 33.0.2, NDK r25c for the Go core).

```bat
set JAVA_HOME=<jdk17>
set ANDROID_HOME=<sdk>
gradlew :app:assembleRelease
```

Output: `app/build/outputs/apk/release/app-release.apk` (signed with the repo's `signing.jks`, keyAlias `sora`).

The Go core is already vendored here:
- `app/src/main/jniLibs/{arm64-v8a,armeabi-v7a,x86,x86_64}/libgojni.so` — self-compiled
- `app/libs/libmitm-bindings.jar` — gobind-generated Java bindings (matches the .so exactly)

## Rebuild the Go core from source

The upstream maven artifact (`dev.sora.networking:libmitm:1.1.2`) is no longer published,
so the core is compiled from the patched [LibMITM](https://github.com/TheMeow233/LibMITM) fork:

```bat
set PATH=<go1.19.4>\bin;%PATH%
set ANDROID_HOME=<sdk>
set JAVA_HOME=<jdk17>
go install golang.org/x/mobile/cmd/gomobile   (use x/mobile v0.0.0-20221110043201-43a038452099)
go install golang.org/x/mobile/cmd/gobind
gomobile bind -v -androidapi 28 -target=android -ldflags="-s -w" ./
```

Then extract from the produced `libmitm.aar`:
- `jni/` -> `app/src/main/jniLibs/`
- `classes.jar` -> `app/libs/libmitm-bindings.jar`

### Patches applied to LibMITM (compared to upstream)

The upstream code lacks three pieces the original binding needs; see `main.go` in the fork:
- `NewTUN()` constructor (gomobile requires it for the Java `TUN()` binding)
- `FdProtector`/`Protector` interface + socket protect in `net.Dialer.Control`
  (prevents VPN loopback — without it forwarded traffic re-enters the tunnel)
- `AddLocalIP()` compatibility stub (the stack uses promiscuous+spoofing mode instead)

## Security note

This fork signs releases with a **personal keystore**, not the upstream's public `signing.jks`:

- Create `keystore.properties` (gitignored) in the repo root:
  ```
  storeFile=<path to your .jks>
  storePassword=<password>
  keyAlias=<alias>
  keyPassword=<password>
  ```
- The build **refuses to run** without it (never silently signs with the public upstream key).
- Back up your keystore and passwords — losing them means you can never update an installed app.
- The upstream's `signing.jks` (password `1145141919` committed publicly) signs APKs found online;
  anyone can reproduce that signature, so never trust such APKs from unknown sources.
