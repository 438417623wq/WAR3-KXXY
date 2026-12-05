"""Generate tests/scenarios/allunits-batch1c.json.

Batch 1C is Lich Frost Armor (AUfu), Priestess Searing Arrows (AHfa), Dark Ranger Black Arrow (ANba)
and Pit Lord Cleaving Attack (ANca). The lessons from the batch 1B runs decide the shape of every
reading:

  * acquire range is 500-650 on these units, so hold position alone still starts a fight. Switching
    both players to ALLIED (bj_ALLIANCE_ALLIED = 2, which sets ALLIANCE_PASSIVE) is what takes melee
    damage out of a reading, and SetPlayerAllianceStateBJ is one-directional so both orders are
    issued. The switch has to happen *after* the effect resolves, otherwise the ability's own
    "enemy" target check fails and the effect silently never lands.
  * the placed heroes keep a map-granted move order and a small ambient life swing, and they carry a
    recurring BEah buff, so absolute life and "buffs is empty" are fragile. Readings use
    "since"/"delta" against a snapshot of the same unit taken just before the action.
  * some coordinates are blocked and the engine pushes the unit 64 units away, and the probe's
    canBeTargetedBy path checks vision, so the -4736 clearing is reused: batch 1B proved it visible
    to player zero.
  * the map script already issues "flamingarrows" and "blackarrowon" to the placed heroes, so the
    arrow toggles start ON. The Searing Arrows reading therefore turns them off for a plain-attack
    baseline and back on for the empowered shot.

The All-Units map places exactly one Ulic (Lich), Emoo (Priestess), Nbrn (Dark Ranger), Nplh (Pit
Lord), Ekee (Keeper), Edem (Demon Hunter) and hfoo (Footman), so every unit below is used at most once
per section:

  section 1  Ulic casts Frost Armor on Ekee, Nplh hits Ekee in melee and is chilled
  section 2  Emoo shoots Nplh with the arrows off, then on
  section 3  Nbrn marks the Footman with Black Arrow, the Footman dies and a Dark Minion rises
  section 4  Nplh cleaves Edem and the splash lands on the Lich

A hero victim raises no minion (that is what the original does), which is why the Black Arrow victim
is the Footman rather than one of the placed heroes. The cleave bystander is the Lich rather than the
Keeper on purpose: the Keeper carries Entangling Roots (AEer, level 3 in this map), and a rooted unit
is removed from the collision world, which crashed CBehaviorMove while the Pit Lord walked to its
victim.

Every Pit Lord teleport is followed by a hold position order. A teleport only moves the unit, it does
not cancel the order the map script already gave it, so without the hold the Pit Lord walked back to
its previous parking spot in the middle of the cleave reading.

The cleave victim is the Lich and the bystander is the Demon Hunter, not the other way round. The
Demon Hunter carries Evasion (AEev, level 3 in this map), and a missed attack never reaches the
post damage listeners, so the Pit Lord cleaved nothing at all for a hundred ticks in run 09. The
splash itself is not an attack, so it lands on the Demon Hunter regardless of the evasion.
"""
import io
import json

ALLIED = 2      # bj_ALLIANCE_ALLIED: passive + help response, no shared vision/control
UNALLIED = 0    # bj_ALLIANCE_UNALLIED: hostile again


def unit_arg(type_id):
    return {"unit": {"type": type_id}}


def player_arg(index):
    return {"player": index}


def call(action_id, tick, function, args, reason):
    return {"id": action_id, "type": "call", "tick": tick, "controlled": True,
            "reason": reason, "function": function, "args": args}


def alliance(tick, state, base_id):
    if state == UNALLIED:
        reason = "Restore hostility so the next skill has a legal enemy target"
    else:
        reason = "ALLIED sets ALLIANCE_PASSIVE, so neither unit auto attacks during the reading"
    return [
        call(base_id, tick, "SetPlayerAllianceStateBJ",
             [player_arg(0), player_arg(1), state], reason),
        call(base_id + "-back", tick + 1, "SetPlayerAllianceStateBJ",
             [player_arg(1), player_arg(0), state], reason),
    ]


def teleport(action_id, tick, type_id, x, y, reason):
    return {"id": action_id, "type": "teleport", "tick": tick, "controlled": True,
            "reason": reason, "unit": {"type": type_id}, "x": x, "y": y}


def order(action_id, tick, type_id, order_name, **target):
    spec = {"id": action_id, "type": "order", "tick": tick,
            "unit": {"type": type_id}, "order": order_name}
    spec.update(target)
    return spec


def kill(action_id, tick, type_id, reason):
    return {"id": action_id, "type": "kill", "tick": tick, "controlled": True,
            "reason": reason,
            "unit": type_id if isinstance(type_id, dict) else {"type": type_id}}


def observe(action_id, tick, type_id, expect=None, since=None, delta=None):
    spec = {"id": action_id, "type": "unit", "tick": tick,
            "unit": type_id if isinstance(type_id, dict) else {"type": type_id}}
    if expect is not None:
        spec["expect"] = expect
    if delta is not None:
        spec["since"] = since
        spec["delta"] = delta
    return spec


def count(action_id, tick, unit_filter, expect):
    # The probe's count action accepts only filter and expect; it has no reason field.
    return {"id": action_id, "type": "count", "tick": tick,
            "filter": unit_filter, "expect": expect}


def holds(action_id, tick, type_id):
    return call(action_id, tick, "IssueImmediateOrderBJ", [unit_arg(type_id), "holdposition"],
                "Keep the unit still so the reading covers the skill and nothing else")


actions = [
    call("rescue-lich", 10, "RescueUnitBJ", [unit_arg("Ulic"), player_arg(0), True],
         "Take the placed Lich as the Frost Armor caster"),
    call("rescue-keeper", 12, "RescueUnitBJ", [unit_arg("Ekee"), player_arg(0), True],
         "Friendly non-hero target for Frost Armor and the cleave bystander"),
    call("rescue-pitlord", 14, "RescueUnitBJ", [unit_arg("Nplh"), player_arg(1), True],
         "The Pit Lord is the melee attacker that gets chilled and the cleaving attacker"),
    call("rescue-priestess", 16, "RescueUnitBJ", [unit_arg("Emoo"), player_arg(0), True],
         "Take the placed Priestess as the Searing Arrows caster"),
    call("rescue-ranger", 18, "RescueUnitBJ", [unit_arg("Nbrn"), player_arg(0), True],
         "Take the placed Dark Ranger as the Black Arrow caster"),
    call("rescue-footman", 20, "RescueUnitBJ", [unit_arg("hfoo"), player_arg(1), True],
         "The Footman is the Black Arrow victim: it is the one non-hero unit the map places exactly once"),
    call("rescue-demon", 22, "RescueUnitBJ", [unit_arg("Edem"), player_arg(0), True],
         "The Demon Hunter is the cleave victim; cleave is physical so its magic immunity is irrelevant"),
]
actions += alliance(24, UNALLIED, "start-hostile")

# ---- 1. Frost Armor (AUfu): DataB armour on the target, melee attackers get chilled ----
actions += [
    teleport("lich-clearing", 30, "Ulic", -4736, -5632,
             "The clearing batch 1B proved visible to player zero"),
    teleport("keeper-clearing", 32, "Ekee", -4436, -5632,
             "300 units east: inside the 800 cast range"),
    teleport("pitlord-approach", 34, "Nplh", -3936, -5632,
             "500 units east of the shield, so the attack order walks it into melee"),
    holds("keeper-holds", 36, "Ekee"),
    call("lich-mana", 38, "SetUnitManaPercentBJ", [unit_arg("Ulic"), 100],
         "Ensure the Lich can cast"),
    observe("keeper-before-armor", 44, "Ekee", {"alive": True}),
    order("cast-frost-armor", 50, "Ulic", "frostarmor", targetUnit={"type": "Ekee"}),
]
# The shield has to land while the two players are still hostile for the target check to pass.
actions += alliance(62, ALLIED, "armor-calm")
actions += [
    observe("keeper-armor-on", 90, "Ekee", since="keeper-before-armor",
            delta={"buffCount": {"gt": 0}}),
    observe("pitlord-before-hit", 92, "Nplh", {"alive": True}),
]
actions += alliance(100, UNALLIED, "hit-hostile")
actions += [
    order("pitlord-attacks-keeper", 104, "Nplh", "attack", targetUnit={"type": "Ekee"}),
]
actions += alliance(140, ALLIED, "hit-calm")
actions += [
    observe("pitlord-chilled", 150, "Nplh", since="pitlord-before-hit",
            delta={"buffCount": {"gt": 0}}),
    observe("keeper-still-shielded", 152, "Ekee", since="keeper-before-armor",
            delta={"buffCount": {"gt": 0}}),
]

# ---- 2. Searing Arrows (AHfa): DataA extra damage per shot for Cost mana ----------
actions += [
    teleport("priestess-clearing", 220, "Emoo", -4736, -5632,
             "Same proven clearing"),
    teleport("pitlord-arrow-target", 222, "Nplh", -4136, -5632,
             "600 units east, inside the 700 range and outside melee"),
    teleport("keeper-parked", 224, "Ekee", -3136, -5632,
             "Park the Keeper so it cannot join the arrow readings"),
    holds("pitlord-holds", 226, "Nplh"),
    call("pitlord-life", 228, "SetUnitLifeBJ", [unit_arg("Nplh"), 500],
         "A known starting life makes the arrow bonus readable"),
    call("priestess-mana", 230, "SetUnitManaPercentBJ", [unit_arg("Emoo"), 100],
         "Ensure the Priestess can pay for the shots"),
    # The map script already turned the arrows on; off gives the plain attack baseline.
    order("arrows-off", 236, "Emoo", "unflamingarrows", noTarget=True),
    observe("pitlord-plain-before", 244, "Nplh", {"alive": True}),
]
actions += alliance(250, UNALLIED, "plain-hostile")
actions += [
    order("plain-shot", 254, "Emoo", "attack", targetUnit={"type": "Nplh"}),
]
actions += alliance(290, ALLIED, "plain-calm")
actions += [
    observe("pitlord-plain-damage", 330, "Nplh", since="pitlord-plain-before",
            delta={"life": {"lt": 0}}),
    order("arrows-on", 340, "Emoo", "flamingarrows", noTarget=True),
    call("pitlord-life-2", 344, "SetUnitLifeBJ", [unit_arg("Nplh"), 500],
         "Reset the life so the empowered shot is measured on its own"),
    call("priestess-mana-2", 346, "SetUnitManaPercentBJ", [unit_arg("Emoo"), 100],
         "Reset the mana so the per shot cost is visible"),
    observe("pitlord-searing-before", 352, "Nplh", {"alive": True}),
    observe("priestess-mana-before", 354, "Emoo", {"alive": True}),
]
actions += alliance(356, UNALLIED, "searing-hostile")
actions += [
    order("searing-shot", 360, "Emoo", "attack", targetUnit={"type": "Nplh"}),
]
actions += alliance(396, ALLIED, "searing-calm")
actions += [
    observe("priestess-mana-spent", 400, "Emoo", since="priestess-mana-before",
            delta={"mana": {"lt": 0}}),
    observe("pitlord-searing-damage", 410, "Nplh", since="pitlord-searing-before",
            delta={"life": {"lt": 0}}),
]

# ---- 3. Black Arrow (ANba): the mark, then a Dark Minion from a marked corpse --------
actions += [
    # Nbrn's acquire range reaches the Pit Lord from the clearing, and it killed the Pit Lord in the
    # first run, so the Pit Lord is parked and healed before the hostility comes back.
    teleport("pitlord-parked", 500, "Nplh", -3136, -5632,
             "1600 units from the clearing: outside every acquire range"),
    holds("pitlord-parked-holds", 501, "Nplh"),
    call("pitlord-heal", 502, "SetUnitLifeBJ", [unit_arg("Nplh"), 1450],
         "The cleave section needs the Pit Lord alive"),
    teleport("ranger-clearing", 520, "Nbrn", -4736, -5632,
             "Same proven clearing"),
    teleport("footman-black-target", 522, "hfoo", -4136, -5632,
             "600 units east, inside the 700 range"),
    teleport("priestess-parked", 524, "Emoo", -3136, -5632,
             "Park the Priestess so it cannot shoot during the reading"),
    holds("footman-holds", 526, "hfoo"),
    call("footman-life", 528, "SetUnitLifeBJ", [unit_arg("hfoo"), 400],
         "A known starting life keeps the kill inside the mark window"),
    call("ranger-mana", 530, "SetUnitManaPercentBJ", [unit_arg("Nbrn"), 100],
         "Ensure the Dark Ranger can pay for the shot"),
    order("black-arrow-on", 536, "Nbrn", "blackarrowon", noTarget=True),
    observe("footman-black-before", 542, "hfoo", {"alive": True}),
]
actions += alliance(546, UNALLIED, "black-hostile")
actions += [
    order("black-shot", 550, "Nbrn", "attack", targetUnit={"type": "hfoo"}),
]
actions += alliance(586, ALLIED, "black-calm")
actions += [
    # Dur is 2 seconds, so the mark is read and the kill is issued well inside that window.
    observe("footman-marked", 600, "hfoo", {"buffs": {"contains": {"alias": "BNba"}}}),
    # The placed Dark Ranger has ANba at level 3, so the minion is ndr3, and the map already places
    # one ndr3 for player zero. The baseline count plus the second match pins the new unit down.
    count("minion-count-before", 602, {"type": "ndr3", "owner": 0}, {"gt": 0}),
    kill("kill-marked", 606, "hfoo",
         "A marked non-hero corpse raises the Dark Minion; the original raises none from heroes"),
    observe("minion-raised", 620, {"type": "ndr3", "owner": 0, "index": 1},
            {"alive": True, "buffs": {"contains": {"alias": "BNdm"}}}),
]

# ---- 4. Cleaving Attack (ANca): DataA of the hit shared in Area around the victim ----
actions += [
    # The Dark Ranger still stands in the clearing and the summoned Dark Minion stands on the
    # victim's slot. Both shoot or body block the Pit Lord the moment hostility comes back, and in
    # run 07 the Pit Lord never reached its victim. The minion lives for DataC = 80 seconds, so it
    # is still standing here and has to be cleared out by hand.
    teleport("ranger-parked", 700, "Nbrn", -3136, -5632,
             "1600 units from the clearing: outside every acquire range"),
    holds("ranger-parked-holds", 701, "Nbrn"),
    kill("minion-cleared", 704, {"type": "ndr3", "owner": 0, "index": 1},
         "The summoned Dark Minion occupies the victim's slot and shoots the Pit Lord"),
    # The Lich still owns the Pit Lord's slot from section 1, so the victim moves first and the
    # attacker only gets its slot once the victim is gone. Run 08 lost the whole reading because
    # the Pit Lord was pushed 64 units off its slot and then crept towards a victim 200 units away.
    teleport("lich-cleave-victim", 756, "Ulic", -4636, -5632,
             "100 units east of the attacker: close enough that no walking is needed"),
    holds("lich-holds", 757, "Ulic"),
    teleport("pitlord-cleave", 760, "Nplh", -4736, -5632,
             "Same proven clearing, now free"),
    holds("pitlord-cleave-holds", 761, "Nplh"),
    teleport("demon-cleave-bystander", 764, "Edem", -4536, -5632,
             "100 units east of the victim, inside the 200 cleave radius"),
    holds("demon-holds", 766, "Edem"),
    call("demon-life", 770, "SetUnitLifeBJ", [unit_arg("Edem"), 500],
         "A known starting life makes the shared damage readable"),
    observe("demon-before", 776, "Edem", {"alive": True}),
    observe("lich-cleave-before", 778, "Ulic", {"alive": True}),
]
actions += alliance(782, UNALLIED, "cleave-hostile")
actions += [
    order("pitlord-cleave-hit", 786, "Nplh", "attack", targetUnit={"type": "Ulic"}),
]
actions += alliance(822, ALLIED, "cleave-calm")
actions += [
    observe("lich-cleaved", 880, "Ulic", since="lich-cleave-before",
            delta={"life": {"lt": 0}}),
    observe("demon-cleaved", 882, "Edem", since="demon-before",
            delta={"life": {"lt": 0}}),
    observe("pitlord-survived", 884, "Nplh", {"alive": True}),
]

actions.sort(key=lambda action: action["tick"])
document = {"version": 1, "name": "allunits-batch1c", "map": "All-Units.w3x",
            "exitWhenDone": True, "actions": actions}

with io.open("tests/scenarios/allunits-batch1c.json", "w", encoding="utf-8") as handle:
    json.dump(document, handle, ensure_ascii=False, indent=1)

print("actions", len(actions), "last tick", actions[-1]["tick"])
