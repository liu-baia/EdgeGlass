# Repository Guidelines

## Project Structure

Edge Glass is an LSPosed API 102 module for Microsoft Edge on ColorOS 17. `module/src/Options.java` pins Edge 158.0.4370.56 (build 437005605).

- In `module/src/`, `Entry` registers hooks, `Edge` binds browser actions, and `Session` manages each window. `TabEvents` observes navigation. `ScrollFeed` requests scroll offsets. `Bar`, `Drag`, `Backdrop`, and `Material` handle the floating controls.
- Edit Android assets in `module/res/` and LSPosed metadata in `module/META-INF/xposed/`. Keep the scope limited to `com.microsoft.emmx`.
- Use `module/AndroidManifest.xml`. Keep any local demo, Edge APK, resource indexes, logs, and device captures out of Git.
- The README uses `docs/preview.jpg`. Keep installation instructions in `delivery/使用说明.md` and publish signed APKs as GitHub Release assets.

## Build and Development

Run from the repository root on Windows with PowerShell 7 and Python 3 on PATH. Set `JAVA_HOME` to JDK 17 and `ANDROID_HOME` to an Android SDK with Platform 35 and Build Tools 35.0.0. The build also accepts the maintainer's local `tools/` layout.

```powershell
./module/prepare.ps1
./module/build.ps1
```

The first command verifies and installs libxposed 102.0.0 in `module/lib/`. The second compiles, packages, signs, and checks the APK in `delivery/`. Preserve the signing key and password in `module/build/` privately for compatible updates.

## Coding Style

Use four spaces, PascalCase Java classes, camelCase methods and fields, and UPPER_SNAKE_CASE constants. Keep Java files directly under `module/src/` because the build scans only that directory. No formatter or linter is configured. Never log URLs, typed text, or page content.

## Testing

There is no automated suite or coverage threshold. Install the signed module, enable it for Edge in LSPosed, force-stop Edge, and open an HTTPS page on a ColorOS 17 device.

Check navigation from the new-tab page and back for duplicate bars. Drag slowly near the top of a long page, reverse direction, and check light and dark pages and nested lists. Verify tab switching, address editing, keyboard dismissal, and fullscreen recovery. Confirm unsupported builds retain native controls. Report device results separately from build checks.

## Commits and Pull Requests

Use focused imperative subjects such as `Fix duplicate Edge bottom navigation`. Include the affected Edge build, linked issue if available, verification steps, and before-and-after screenshots for UI changes. Remove private browsing details from screenshots.
