# UltimaCraft — 3D Cannon Model Creation

## Objective

Create a high-quality, fully textured, Minecraft-compatible 3D model of a historical cannon for the UltimaCraft NeoForge mod.

The model should closely resemble the **Decorative Cannon from Ultima Online**, using the four reference images supplied with this prompt.

This is the first stage of a larger cannon gameplay feature. At this stage, our objective is to produce a complete, visually polished, technically sound 3D asset that we can eventually integrate into UltimaCraft.

The cannon will eventually be usable by players for aiming, loading, firing, and potentially moving between locations.

**Your task is to create the actual 3D model and its textures—not merely write modelling instructions or produce conceptual artwork.**

## 1. Repository discovery

Before creating assets:

1. Inspect the UltimaCraft repository.
2. Identify the Minecraft and NeoForge versions.
3. Identify our existing Blockbench model formats and conventions.
4. Examine how other large, animated, or multipart objects are rendered.
5. Determine whether the project already uses GeckoLib, custom entity renderers, block entity renderers, or another suitable system.
6. Identify the appropriate directory structure and asset naming conventions.

Use the existing architecture wherever practical. Do not introduce new dependencies without a compelling reason.

The preferred editable source format is `.bbmodel`, which should open directly in Blockbench.

Determine the appropriate runtime format from the repository rather than assuming that a standard Minecraft block-model JSON can support the entire cannon.

After this discovery, proceed with modelling.

## 2. Visual references

The primary reference is the original Ultima Online Decorative Cannon.

The three supplied blueprints provide approximate orthographic dimensions:

- Side elevation
- Front elevation
- Top plan

The corrected front elevation supersedes the earlier front-view design.

Treat the original UO sprite as the primary visual reference and the blueprints as the dimensional guide.

The cannon resembles a European culverin or long-barrelled field cannon from approximately the 16th–17th centuries.

Recreate the recognizable historical design using original geometry and textures. Do not extract or redistribute Ultima Online's original art assets.

If the reference images are not accessible in your environment, stop and request them before modelling.

## 3. Model dimensions

The cannon should occupy approximately:

| Dimension | Blocks | Minecraft model units |
|---|---:|---:|
| Length | 5 | 80 |
| Width | 2 | 32 |
| Height | 2 | 32 |

These dimensions describe the complete model, including its carriage and wheels.

Suggested individual proportions:

- Iron barrel: approximately 3.6 blocks long
- Barrel diameter: approximately 0.4–0.5 blocks
- Wooden wheels: approximately 1.25 blocks in diameter
- Wheel thickness: approximately 0.2 blocks
- Wooden carriage: approximately 4.5 blocks long

These measurements may be adjusted slightly to improve visual fidelity and mechanical plausibility, provided the completed cannon remains within the intended overall dimensions.

Use 16 model units per Minecraft block.

## 4. Barrel geometry

This is the most important visual component.

Create a long, continuous, cylindrical cast-iron barrel with historically appropriate proportions.

Required characteristics:

- Long, slightly tapered central barrel
- Subtle flare and reinforcing ring around the muzzle
- Visible hollow muzzle opening
- Gradually thicker barrel toward the breech
- Multiple raised iron reinforcing bands near the breech
- Prominent rounded cascabel at the rear
- Subtle metal surface variations
- Dark gunmetal appearance

Avoid making the barrel a uniform cylinder.

The barrel must have a clearly identifiable muzzle and breech.

### Critical structural requirement

The barrel MUST be physically supported by the wooden carriage.

In our initial front-view blueprint, the muzzle appeared to float above the carriage. This was identified as a modelling error and corrected.

Your 3D model must contain:

- A functional-looking wooden cradle
- Two substantial supporting carriage cheeks
- Iron trunnions extending from the barrel
- Visible connections between the barrel, supports, and carriage

Ensure the barrel does not visually float when examined from any direction.

## 5. Wooden carriage

Construct a historical two-wheeled field-artillery carriage.

Characteristics:

- Two heavy wooden structural beams
- Strong transverse axle
- Substantial wooden cheeks supporting the barrel
- Long wooden trails extending behind the breech
- Rear wooden crosspiece or support connecting the trails
- Iron reinforcement plates and fastening hardware
- Historically plausible joinery

The rear wooden structure is particularly important.

The original Ultima Online cannon has distinctive extended wooden beams beneath and behind the breech.

Preserve that silhouette.

Avoid creating a modern artillery carriage or a short naval carronade mount.

## 6. Wheels

Create two large wooden artillery wheels.

Requirements:

- Exactly two primary wheels
- Both mounted on the same transverse axle
- Matching diameter and thickness
- Symmetrical positioning
- Wooden hubs
- Radial wooden spokes
- Heavy wooden outer rims
- Subtle iron axle hardware

The wheels must visibly connect to the carriage.

Use geometry that looks sufficiently rounded while remaining appropriate for Minecraft's rendering and performance constraints.

The wheels should be separate components so they can rotate independently during future movement animations.

## 7. Texturing

Create original texture assets.

Target aesthetic:

**Medieval fantasy realism, adapted to Minecraft.**

Materials:

**Cast iron**

- Dark charcoal/gunmetal
- Subtle metallic edge highlights
- Slight surface wear
- Darker recessed details

**Wood**

- Deep oak or dark walnut
- Visible grain variation
- Slight weathering
- Darker joints and structural recesses

**Hardware**

- Wrought iron
- Darkened bolts
- Reinforcement plates
- Limited metallic highlights

The textures should look appropriate in Minecraft, not like photographs pasted onto a model.

Use UV-mapped textures with sensible resolution. Prefer the project's existing texture conventions, or select an appropriate power-of-two texture size.

Do not depend on external texture downloads.

## 8. Prepare the model for future animation

Although gameplay mechanics are outside this task, the model must be organized to support them.

Use a logical component hierarchy resembling:

```text
cannon_root
├── carriage
│   ├── left_trail
│   ├── right_trail
│   ├── axle
│   ├── left_wheel
│   └── right_wheel
├── barrel_pitch_pivot
│   └── barrel_recoil
│       ├── barrel
│       ├── breech
│       ├── cascabel
│       └── muzzle
└── attachment_points
    ├── projectile_spawn
    ├── muzzle_flash
    └── ignition_point
```

Adapt the hierarchy to the actual Blockbench format and rendering system.

The intended future capabilities include:

1. Horizontal aiming by rotating the cannon assembly.
2. Vertical aiming by pivoting the barrel around its trunnions.
3. Recoil when fired.
4. Return-to-battery animation after recoil.
5. Rotating wheels during movement.
6. Smoke and muzzle-flash particle effects.
7. Projectile spawning from the muzzle.
8. Ignition effects near the breech.

Position pivots and attachment points correctly now.

Keep the barrel elevation pivot separate from the wheel and carriage geometry.

Document the model's coordinate system, forward direction, pivot locations, and attachment points.

Do not implement these gameplay mechanics yet.

## 9. Model quality requirements

This should be a production-quality asset.

Avoid:

- Floating geometry
- Disconnected components
- Visible gaps at structural joints
- Improperly aligned wheels
- Unnecessary overlapping geometry
- Excessive polygon counts
- Untextured faces
- Incorrect UV mapping
- Inconsistent proportions between views
- Decorative details that interfere with future animation

Ensure that the barrel, carriage, and wheels form a mechanically believable assembly.

The result should remain visually recognizable as the original Ultima Online Decorative Cannon.

## 10. Required deliverables

Create:

**A. Editable source model**

A complete Blockbench `.bbmodel` project, or the closest appropriate editable source if repository constraints require another format.

**B. Minecraft-compatible model assets**

Export the model in the format appropriate for UltimaCraft's existing rendering architecture.

If the intended renderer requires changes that are outside this task, provide the editable model and clearly document the outstanding export or integration requirements. Do not claim an export is compatible unless verified.

**C. Texture assets**

All necessary texture PNGs with working UV mappings.

**D. Model previews**

Generate images showing:

- Front view
- Side view
- Top view
- Three-quarter isometric view

These must be renders of the actual created geometry, not independently generated concept images.

**E. Integration documentation**

Provide a brief README explaining:

- Model file locations
- Asset format
- Dimensions
- Model orientation
- Component hierarchy
- Pivot locations
- Texture organization
- Rendering requirements
- How to open and modify the model in Blockbench
- How the model could later be integrated into the NeoForge mod

## 11. Verification

Before declaring completion:

1. Validate the model file and exported geometry.
2. Verify that the texture references resolve.
3. Confirm the model fits its intended dimensional envelope.
4. Inspect the barrel and carriage connections.
5. Verify that both wheels align with the axle.
6. Verify the muzzle points along the correct forward axis.
7. Confirm the named animation components and pivot locations.
8. Inspect all four rendered views.
9. Check the result against the supplied UO screenshot and blueprints.

If Blockbench is available, open the actual project and verify that it loads correctly.

If a compatible Minecraft preview environment already exists, use it to check rendering.

If a verification step cannot be performed, report it honestly.

Do not create an entirely new Minecraft test environment solely for this task.

## 12. Scope restrictions

This task is limited to 3D asset production and verification.

Do not yet implement:

- Cannon crafting recipes
- Player firing interactions
- Ammunition
- Projectiles
- Damage calculations
- Combat balancing
- Multiplayer synchronization
- Crafting or placement systems

We will design those systems separately.

Do not modify unrelated gameplay systems, deploy anything, or push changes to GitHub.

Do not overwrite existing assets without inspecting them first.

## 13. Completion report

When finished, provide:

1. The location of the editable 3D model.
2. The exported Minecraft-compatible assets.
3. The model preview images.
4. A summary of the geometry and texture decisions.
5. Verification results.
6. Any remaining integration requirements.

**Success means that we have a complete, attractive, properly structured cannon model that we can open in Blockbench and use as the foundation for a future player-operated artillery system in UltimaCraft.**

Proceed with repository discovery and implementation. Stop only if a missing reference, incompatible asset pipeline, or material architectural decision genuinely requires my input.