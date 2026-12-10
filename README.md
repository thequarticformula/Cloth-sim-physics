# Wind Headband (Fabric 1.21.11)

Turns the netherite helmet into a black hachimaki headband. Its two tails flow with
physics: they trail behind you when you run, lift up when you fall, flap in the wind
(harder when it's raining), and wrap around your body instead of clipping through it.
The helmet still gives full netherite protection. Only the look changes.

## Build it
1. Install a Java 21 JDK (e.g. Adoptium Temurin 21).
2. Open a terminal in this folder and run:
   - Windows: `gradlew.bat build`
   - Mac/Linux: `./gradlew build`
   The first build downloads Minecraft and takes a few minutes.
3. Your mod is `build/libs/wind-headband-1.0.0.jar`. Put it in `.minecraft/mods`
   with Fabric Loader 0.18+ and Fabric API for 1.21.11.

To test without installing: `./gradlew runClient`.

## Tweak the aura
- `src/client/java/dev/headband/client/RibbonSim.java`: GRAVITY, AIR_DRAG, FLUTTER, ITERATIONS
- `src/client/java/dev/headband/client/HeadbandClient.java`: tail length (number of points),
  TAIL_WIDTH, wind strength, knot position
- Textures: `src/main/resources/assets/headband/textures/...` and
  `assets/minecraft/textures/item/netherite_helmet.png` (inventory icon)
