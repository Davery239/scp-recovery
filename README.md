# SCP: RECOVERY

A single-player story mod for Minecraft 1.20.1 (Fabric). You play Four, the newest member of a Foundation recovery team, Zulu 9-A, sent into the mountains to bring back SCP-096. It is played like a film: a helicopter flight with the squad, a hike through a snowstorm, an overwatch at last light, and what happens when someone looks at what they should not.

Work in progress: Mission 1 plays from the opening to the incident. The escape and the endings are still being made.

## Playing

- Minecraft 1.20.1, Fabric Loader, Fabric API and GeckoLib 4.
- Build the mod with `./gradlew build`; the jar is in `build/libs/`.
- Create a new world of the type "SCP Mountains" and start Mission 1 from the main menu.

## Building and tools

- `src/main` is the mod. `tools/` holds the Python and Java scripts that make the models, sounds, voices, the mission data (`tools/build_script.py` turns the script into `missions/mission1.json`) and the tests (`tools/tests`).
- The mission script and design notes are written alongside the mod and are not part of this repository.

## Licence

CC BY-SA 3.0, like the SCP Foundation material it is based on. See `LICENSE` for the full list of credits.
