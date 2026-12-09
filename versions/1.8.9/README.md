# CxVisuals for Minecraft 1.8.9

Legacy Fabric port of CxVisuals. It reuses `src/lib` and the shared shaders from the
main project and replaces the platform code in `src/main/java/me/cxiy/cxvisuals/mc`.

Build: `cd versions/1.8.9 && ../../gradlew -p . build`. The jar lands in `build/libs`.

Hidden gametest (needs a virtual display): `../../gradlew -p . runGametest`. It writes
screenshots to `run/gametest/screenshots`.

## Differences from the modern version

- Settings that depend on 1.9+ features do nothing: container previews for shulker boxes
  and bundles, map previews, SkyBlock item data, realms, the entity effect icons in the HUD.
- The 3D stage preview in the shader settings falls back to its 2D drawing.
- The custom main menu keeps vanilla sub-screens unskinned and has no server ping or
  world thumbnails.
- Downloads writes a 1.8.9 Anvil world. Texture Mixer works on 1.8-layout packs only.
- Region overlays and forecasts of the DonutSMP module are not part of this port.
