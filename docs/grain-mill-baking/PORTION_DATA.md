# Portion and ingredient compatibility

The current schema lives inside `minecraft:custom_data`; unrelated quality and region fields remain alongside it. Reading a stack never rewrites it. Unknown schemas, wrong NBT types, unknown grains, illegal quantities and stacked partial/timed portions refuse use while retaining their saved evidence.

| Payload | Saved schema 1 fields | Quantity |
|---|---|---|
| `BritanniaBaking` | `Schema` int, `Kind` string, `Grain` string, `Portions` int, `RestUntil` long, `HeatedTicks` int | Bag 1–20; each other payload one |
| `BritanniaWater` | `Schema` int, `Units` int | Pitcher 0–2 full bowl equivalents |

`BAG`, `FLOUR_BOWL`, `DOUGH`, `BARLEY_BOWL` and `LOAF` are separate interpretations. The registered item must agree with the kind and grain. Only barley can inhabit a barley bowl. Rest deadlines are nonnegative Overworld game-time deadlines, at least 6,000; heat is independent and bounded at 1,200 barley or 4,200 bread ticks. A deadline remains unchanged on moves and serialization. No wall-clock field or time-of-day field exists.

Existing IDs `flour`, `oat_flour` and `rye_flour` remain their verified wheat/oat/rye species. A known legacy bag lacking baking data reads as a full twenty-portion bag. A present but malformed baking field never takes that fallback. Newly registered `barley_flour`, `corn_flour` and `britannia_wheat_flour` default to their own schema-bearing full bags; they receive no unmarked legacy fallback. Full bags retain ordinary stack limits and component equality; partial bags have a persistent maximum of one and a stack-sensitive defensive maximum of one. Multiple quality/provenance variants remain distinct stacks.

One scoop splits one paid bag before writing the partial counter. From 64 full bags, the result is 63 full bags, one 19-portion bag and one flour bowl, consuming one empty bowl. A last scoop removes the paid bag without returning a sack. The flour bowl receives its grain and existing custom quality/provenance, without inheriting the bag's anvil name. No crafting or hand dispatch is enabled by this data layer; survival preparation is M5.

Legacy pitcher `FilledWithWater=true` reads as two units only when numeric data is absent. Numeric one remains one even with the legacy flag true. On a successful mutation the numeric schema and compatibility flag are written together; the flag means any water remains. Full refills are exact no-ops; empty and half-full refills become two; malformed data refuses. Water sources/wells, barrels and troughs share this rule. Juice extraction requires a verified zero. Nonempty or malformed pitcher placement refuses because the existing placed pitcher block stores no water. Empty-pitcher placement and wine/juice identities remain available.

`BakingInventoryPlan` simulates the 36 ordinary inventory slots and off hand, includes freed hands, and observes item stack limits. It rejects the entire plan if a destination cannot accept every result. Before applying, it rechecks the selected slot and every live stack's count/components. It commits on the server once, without a drop fallback or a Creative payment bypass. Serialization uses the existing complete ItemStack codecs in containers and generic placed-item payloads.

New ingredient IDs: `flour_bowl`, `dough`, `soaking_barley_bowl`, `malted_barley`, `grist_bag`, and `cracked_<grain>_bag` for the six approved grain IDs. Cracked/grist bags are whole future-consumer units and carry no invented twenty-loaf conversion. Malt is a distinct item; it is never a display-name alias for ordinary barley. New inventory artwork is reproducible with `tools/generate_baking_item_assets.py`. Native and survival-chain qualification belongs to the later milestone gates.
