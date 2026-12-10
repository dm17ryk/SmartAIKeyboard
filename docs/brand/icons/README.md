# Typegrain app icons

Seven Enter key palettes: Mint, Ember, Cobalt, Sage, Sky, Brick, and Material You.
Choose a color folder. Sky is the original cyan design.

| Platform | Files inside each color folder |
| --- | --- |
| Android | Merge `android/app/src/main/res/` into the Android module's resources. The launcher resource names are `ic_launcher` and `ic_launcher_round`. Use `android/google-play-icon-512.png` for the Google Play listing. |
| iOS | Add `ios/Assets.xcassets/AppIcon.appiconset` to the iOS target's asset catalog. Contains 1024 px Any, Dark and Tinted images. |
| macOS | Add `macos/Assets.xcassets/AppIcon.appiconset` to the macOS target's asset catalog or set `macos/Typegrain.icns` as the bundle icon. |
| Windows | Use `windows/Typegrain.ico` for the Win32 application or a shortcut. Includes 15 sizes from 16 to 256 px. |

The Material You folder uses a fixed lavender palette by default. The Android monochrome layer allows compatible launchers to apply the system palette to any color variant when themed icons are enabled. The iOS Tinted image is shared across palettes. In a shared Xcode asset catalog, give the two platform-specific AppIcon sets distinct names and select the matching set in each target.
