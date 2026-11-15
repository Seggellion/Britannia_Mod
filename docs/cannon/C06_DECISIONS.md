# C06 approved decisions

The user approved all three recommendations on 2026-11-14. Implement on `patch-19`, version **0.1.9**.

- Positive recorded vanilla tree generation/growth only. Historical wood stays intact until explicit administrator attestation. Custom fruit and modded trees are deferred.
- One complete identified tree per impact: at most 64 wood and 256 leaves, within a horizontal radius of 8 blocks and 24 above its root. Ambiguity, oversized membership, protection or unavailable chunks refuse the complete conversion.
- Yield: one existing `britannia_mod:appliance_tinder` per wood plus `floor(leaves / 4)`. No vanilla drops. Complete delivery to the shooter only when it fits. Creative shots preserve trees and yield nothing.
- Already committed C05 shots are not refunded on impact refusal. No combat damage, explosion, recipe, fuel, art or aim changes. Stop after C06 for review.

Initial conservative coverage accepts undecorated oak, spruce, birch, jungle, acacia, dark oak and cherry log/leaf pairs when their actual generated membership meets all bounds. Root placers, unsupported leaves, decorators, touching canopies, block entities, fluid-containing members and neighboring construction refuse conversion. Generation itself remains vanilla. This deliberate refusal can leave some vanilla trees unharvestable; it never licenses guessing historical wood.

Historical marking is an operator-only two-step command: `/cannon_tree inspect <root x y z>` shows the complete bounded count and a 60-second one-use confirmation; `/cannon_tree mark <confirmation>` attests that exact unchanged tree. Marking does not bypass any house, installation or world protection. Preview is not provenance. Marked wood is an explicit administrative attestation, not automatic proof from its shape.
