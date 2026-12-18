# Heimdall 1.0.0-beta.3 • Arctic Horizon

Build 70 introduces landscape navigation, a static Nordic horizon in Live and an ice-blue, electric-blue and gold palette. [Read the field guide](USER_GUIDE.md).

- Quick setup remembers custom names and driver selections by emulator. Game titles are optional. Recent setups restore tags and Runs searches them.
- New Vertical ribbon and Compass card layouts join Ribbon, Grid and the minimized dock. No FPS graph was added.
- The recording tile, bookmark tile, passive frame sampling and offline PC log comparison from the Beta 2 development branch are included.

## Driver labels

These links identify the releases used for the preset names. No driver binaries are bundled. These labels make no compatibility claims.

- [Balemuni Aurora Apex V2](https://github.com/Balemuni/Balemunis-Aurora/releases/tag/V2)
- [TurnipZ v0.5.0](https://github.com/AlexSanz0902/turnip-sd865-z/releases/tag/v0.5.0)
- [StevenMXZ Turnip v39](https://github.com/StevenMXZ/Adreno-Tools-Drivers/releases/tag/v39) and a general StevenMXZ label
- [Purple Turnip T31v2 Toasted](https://github.com/MrPurple666/purple-turnip/releases/tag/vturnip_mrpurple_T31v2-toasted.adpkg)
- [K11MCH1 Turnip 26.0.0 R8](https://github.com/K11MCH1/AdrenoToolsDrivers/releases/tag/v26.0.0-rc08)
- [Banners Turnip v27.0.0-20261217-r3](https://github.com/The412Banner/Banners-Turnip/releases/tag/v27.0.0-20261217-r3)

## Testing

Build the isolated test app with `./gradlew :app:assemblePreview` from a clean checkout. It installs as **Heimdall β3** with a separate application ID, local database, permissions and tiles. Keep the existing app installed if you need its data. Run only one recorder at a time. The preview uses a local debug signing key and excludes the optional firmware transport in a clean checkout.

Check the three tag selectors, a recording without a title, custom driver recall, an FPS gap and the HUD controls over a game. Review [source and distribution notes](../NOTICE.md) before any public binary release.
