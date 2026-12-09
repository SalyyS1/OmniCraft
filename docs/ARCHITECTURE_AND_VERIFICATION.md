# OmniCraft - Architecture, Provenance, and Verification

## Development Provenance

Originally developed and published on Modrinth on May 11, 2026 (v0.1.0 versions zVSskVUc and 7DEyuqrC; v0.1.1 on October 8, 2026; 209 downloads), with 33+ git commits dating back to May 8, 2026 (ab1e530).

## Module Architecture

Multi-module Gradle build (`omnicraft-core`, `omnicraft-paper-legacy` for Paper 1.20.4-1.21.11, and `omnicraft-paper-26` for Minecraft 26.1+) with 43 Java/Kotlin source files and 7 JUnit test suites.

## Concurrency, Folia Safety, and Persistence

Folia-compatible region scheduling (`folia-supported: true`), atomic ingredient validation and deduction before crafting output minting, safe restart recovery for timed crafting queues, and low-TPS queue pausing.

## Project Icon Asset

The project icon (`assets/icon_3d.png`) is a deterministic 3D orthographic isometric render created in Blender 5.0.1 (`BLENDER_EEVEE`, `Closest` nearest-neighbor pixel filtering) using standard Minecraft 1.21.4 block and extruded 3D item geometry. Zero generative AI image models were used.

## Automated Testing and Live Verification

Verified with JUnit 5 core safety tests, static Folia/I/O bytecode audit (`omni-factory devtest audit-jar --strict`), original May 2026 raw YouTube demo (https://youtu.be/7bGByNIKBfE), and full 08:42 live Paper 1.21.4 + MMOItems walkthrough.

- Public Source Repository: https://github.com/SalyyS1/OmniCraft
- 3D Blender Icon Asset: https://github.com/SalyyS1/OmniCraft/blob/main/assets/icon_3d.png
- Live Paper 1.21.4 Gameplay Walkthrough: https://omnisamp.github.io/omni-media/videos/omnicraft_showcase.mp4?v=4
