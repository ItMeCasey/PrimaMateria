# Bone contract

The names the renderer relies on. `scripts/export_anims.py` fails when one is missing from a `.bbmodel`; `AnimModel.requireBones` fails again at load.

## Sieve (`branding/models/sieve.bbmodel`, exported to `primamateria_anim/sieve.json`)

| Bone | Parent | Pivot | Notes |
|---|---|---|---|
| `frame` | none | (8, 0, 8) | Static. Its cubes go into the block model, not the renderer. |
| `tray` | `frame` | (8, 13, 8) | Moves on X and Z (up to 1 unit each way, the clearance inside the rails), rolls a few degrees about its hang point. Walls and rivets. |
| `strap_nw`, `strap_ne`, `strap_sw`, `strap_se` | `frame` | top of the strap | Brass hangers; rotate a few degrees to follow the tray. |
| `mesh` | `tray` | (8, 11.5, 8) | One plate; its texture is replaced at run time by the fitted mesh's texture. Sags and bounces. |
| `layer` | `tray` | (8, 11.5, 8) | Locator. The renderer builds the material layer from here (7 by 7 units, base at y = 11.5, a quarter of a load is 0.8 units). |
| `finds` | `mesh` | (8, 11.5, 8) | Locator. Finds are placed on a 3 by 2 grid around it. |
| `chute` | `frame` | (8, 8, 8) | Locator under the tray where fines spawn. |

Rules for authors: keyframe values are plain numbers (no expressions); interpolation is `linear`, `step`, `catmullrom` or `bezier`; rotation order is Z, then Y, then X (as Blockbench groups); cubes in moving bones are axis aligned and use one texture each; at most 40 cubes in moving bones (now 13).

Clips: `idle`, `load`, `shake_hand`, `shake_windup`, `shake_furnace`, `finish`, `mesh_swap`, `blocked` (lengths and loops in `SIFTING.md`). A shake clip's stops (the hard ends of each swing) are at multiples of half its length; the client snaps its clock to the nearest stop on every shake packet.

## Animated machines

### Auto Hammer (`branding/models/auto_hammer.bbmodel`, exported to `primamateria_anim/auto_hammer.json`)

| Bone | Parent | Pivot | Notes |
|---|---|---|---|
| `frame` | none | (8, 0, 8) | Static oak gantry, iron/deepslate anvil, rear axle and brass corner brackets. |
| `arm` | `frame` | (8, 11.25, 13.25) | Pivoted oak hammer arm and heavy iron/brass sledge head. Swings down onto the anvil (`strike` clip: 0.4s one-shot; `idle` holds raised). |

### Windup Drive (`branding/models/windup_drive.bbmodel`, exported to `primamateria_anim/windup_drive.json`)

| Bone | Parent | Pivot | Notes |
|---|---|---|---|
| `frame` | none | (8, 0, 8) | Static open oak-and-stone clockwork housing with front tension dial and axle bearings. |
| `gear` | `frame` | (8, 7.5, 8) | Central iron/deepslate spur gear and brass boss rotating inside the frame (`wind` clip). |
| `crank` | `frame` | (14.5, 7.5, 8) | Side crank hub, brass arm and oak hand grip rotating in sync with the gear. |
| `cam` | `frame` | (8, 13, 8) | Top brass rocker and twin iron drive posts bobbing while driving a machine above. |

### Furnace Drive (`branding/models/furnace_drive.bbmodel`, exported to `primamateria_anim/furnace_drive.json`)

| Bone | Parent | Pivot | Notes |
|---|---|---|---|
| `frame` | none | (8, 0, 8) | Static cast-iron/deepslate firebox plinth, front grate, brass corner brackets and brick chimney. |
| `ember` | `frame` | (8, 6.5, 2.25) | Glowing firebox core behind the grate; scales and pulses full-bright while burning (`burn` clip). |
| `cam` | `frame` | (6, 13, 7) | Top brass rocker and drive pistons pumping above the firebox while active. |
| `damper` | `frame` | (12.5, 15.5, 14) | Brass chimney damper flap rocking open with heat exhaust. |

### Powered Drive (`branding/models/powered_drive.bbmodel`, exported to `primamateria_anim/powered_drive.json`)

| Bone | Parent | Pivot | Notes |
|---|---|---|---|
| `frame` | none | (8, 0, 8) | Static open deepslate-and-iron cage, corner pillars, front bezel and copper induction coils. |
| `crystal` | `frame` | (8, 7.25, 8) | Floating central amethyst crystal cluster; hovers and rotates around Y (`hum` clip). |
| `rotor` | `frame` | (8, 13, 8) | Top brass rocker and iron drive cams bobbing when running. |

## Static machines

The wooden barrel, clay barrel, crucible, casting tray and crystal models export as static block models under `models/block/<name>.json`. The powered drive also exports `powered_drive_charge_1` through `powered_drive_charge_5`.
