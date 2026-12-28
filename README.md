# StorageTags

Client-side mod that adds small 3D sticker tags with item icons to chests and storage blocks, with optional server-side sync.

![Storage room with 15 color-coded tags on chests and barrels](docs/screenshots/storage-room.jpeg)

## Features

- Pixel-art 3D tags mounted on the top-right corner of chests and storage blocks.
- Custom colors (presets or hex) and any item icon, or empty tags.
- Quick tag button right inside the open chest GUI.
- Live 3D chest preview in settings with adjustable size (`25%`–`200%`) and render distance (up to `512`).
- Works client-side only, or syncs across players when installed on the server.
- Supports zoom mods and entity culling.
- English and Russian translations.

## Screenshots

| Chest tags | Barrel tags |
| --- | --- |
| ![Gold, diamond and emerald icons on chests](docs/screenshots/chest-tags.jpeg) | ![Wheat, apple and carrot icons on barrels](docs/screenshots/barrel-tags.jpeg) |
| **Tag editor** | **Settings** |
| ![Item picker and custom hex color](docs/screenshots/tag-editor.jpeg) | ![Live chest preview, tag size and render distance](docs/screenshots/settings.jpeg) |

## Supported versions

- **Fabric**: `1.20.1`, `1.21.1`–`1.21.11`, `26.1`–`26.4.1`
- **NeoForge**: `1.21.1`–`1.21.11`, `26.1`–`26.4.1`
- **Forge**: `1.20.1`, `1.21.1`–`1.21.11`, `26.1`–`26.4.1`

## Installation

1. Install **Fabric** (+ Fabric API), **NeoForge**, or **Forge** for your Minecraft version.
2. Drop the matching `storagetags-*.jar` into `mods/`.
3. Open a chest and click the tag icon in the top-right corner.

## Building

Requires JDK 25 (`1.20.1` targets Java 17, `1.21.x` targets Java 21).

```powershell
.\gradlew.bat buildAll              # Fabric -> build/libs/
.\gradlew.bat -p neoforge buildAll  # NeoForge -> neoforge/build/libs/
.\gradlew.bat -p forge buildAll     # Forge -> forge/build/libs/
```
