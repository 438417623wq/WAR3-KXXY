"""Generate tests/scenarios/allunits-batch1b.json.

Everything below is a lesson from the real-engine runs in
diagnostics/desktop-batch1b-*:

  * acquire range is 500-650 on these units, so hold position alone still starts a fight.
    Switching both players to ALLIED (bj_ALLIANCE_ALLIED = 2, which sets ALLIANCE_PASSIVE)
    is what takes melee damage out of a reading, and SetPlayerAllianceStateBJ is
    one-directional so both orders are issued. The switch has to happen *after* the cast
    effect resolves, otherwise the ability's own "enemy" target check fails and the
    debuff silently never lands.
  * the placed heroes keep a map-granted move order and a small ambient life swing, and
    they carry a recurring BEah buff, so absolute life and "buffs is empty" are fragile.
    Readings use "since"/"delta" against a snapshot taken just before the cast.
  * some coordinates are blocked and the engine pushes the unit 64 units away, and the
    probe's canBeTargetedBy path checks vision, so the -4736/-4436 clearing is reused:
    Acid Bomb proved it visible to player zero.
  * the placed Alchemist drifts out of the spray radius, so it is teleported onto the
    spray point right before casting.
  * Edem (a Demon Hunter in this map) takes no damage from Fan of Knives while Ekee takes
    the full hit, so the Fan victim is Ekee.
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


def observe(action_id, tick, type_id, expect=None, since=None, delta=None):
    spec = {"id": action_id, "type": "unit", "tick": tick, "unit": {"type": type_id}}
    if expect is not None:
        spec["expect"] = expect
    if delta is not None:
        spec["since"] = since
        spec["delta"] = delta
    return spec


def holds(action_id, tick, type_id):
    return call(action_id, tick, "IssueImmediateOrderBJ", [unit_arg(type_id), "holdposition"],
                "Keep the target still so the reading covers the skill and nothing else")


actions = [
    call("rescue-alchemist", 10, "RescueUnitBJ", [unit_arg("Nalc"), player_arg(0), True],
         "Take the placed Alchemist so the scenario can order it around"),
    call("rescue-demon", 12, "RescueUnitBJ", [unit_arg("Edem"), player_arg(1), True],
         "Give the target its own owner so it can be made hostile"),
]
actions += alliance(14, UNALLIED, "demon-hostile")

# ---- 1. Acid Bomb (ANab): DataD dps on the target, DataC armour, Dur sweep -----
actions += [
    teleport("alchemist-clearing", 20, "Nalc", -4736, -5632,
             "Open ground 1799 units from every placed unit"),
    teleport("demon-clearing", 22, "Edem", -4436, -5632,
             "300 units east: inside the 700 cast range, outside every attack range"),
    holds("demon-holds", 26, "Edem"),
    call("demon-life", 28, "SetUnitLifeBJ", [unit_arg("Edem"), 500],
         "A known starting life makes the burn measurable"),
    call("alchemist-mana", 30, "SetUnitManaPercentBJ", [unit_arg("Nalc"), 100],
         "Ensure the Alchemist can cast"),
    order("cast-acid-bomb", 40, "Nalc", "acidbomb", targetUnit={"type": "Edem"}),
]
actions += alliance(52, ALLIED, "acid-calm")
actions += [
    observe("acid-buff-on", 80, "Edem", {"alive": True, "buffs": {"ne": []}}),
    observe("acid-burn-window", 200, "Edem", since="acid-buff-on",
            delta={"life": {"lt": -40}}),
    observe("acid-expired", 372, "Edem", since="acid-buff-on",
            delta={"buffCount": {"lt": 0}}),
    observe("acid-total", 380, "Edem", since="acid-buff-on",
            delta={"life": {"lt": -100}}),

    # ---- 2. Healing Spray (ANhs): DataA per wave, DataF waves -----------------
    teleport("demon-away", 400, "Edem", -4100, -5632,
             "Move the hostile demon outside the 250 spray radius"),
    call("rescue-keeper", 402, "RescueUnitBJ", [unit_arg("Ekee"), player_arg(0), True],
         "A second player-zero unit gives the spray two targets"),
    teleport("keeper-spray-point", 404, "Ekee", -4536, -5632,
             "100 units east of the spray point, inside the 250 radius"),
    call("alchemist-damaged", 408, "SetUnitLifeBJ", [unit_arg("Nalc"), 500],
         "Leave room for the healing waves"),
    call("keeper-damaged", 410, "SetUnitLifeBJ", [unit_arg("Ekee"), 500],
         "Same for the second target"),
    call("alchemist-mana-2", 412, "SetUnitManaPercentBJ", [unit_arg("Nalc"), 100],
         "Spray costs mana and has no cooldown in this data"),
    teleport("alchemist-spray-point", 414, "Nalc", -4636, -5632,
             "Straight onto the spray point: the map-granted move order drifts it away"),
    observe("spray-before-alchemist", 416, "Nalc", {"alive": True}),
    observe("spray-before-keeper", 416, "Ekee", {"alive": True}),
    order("cast-healing-spray", 420, "Nalc", "healingspray", x=-4636, y=-5632),
    observe("spray-wave1-alchemist", 442, "Nalc", since="spray-before-alchemist",
            delta={"life": {"gt": 20}}),
    observe("spray-wave1-keeper", 442, "Ekee", since="spray-before-keeper",
            delta={"life": {"gt": 20}}),
    observe("spray-final-alchemist", 486, "Nalc", since="spray-before-alchemist",
            delta={"life": {"gt": 60}}),
    observe("spray-final-keeper", 486, "Ekee", since="spray-before-keeper",
            delta={"life": {"gt": 60}}),
]
actions += alliance(486, UNALLIED, "howl-hostile")

# ---- 3. Howl of Terror (ANht): no damage, one 15 second debuff ----------------
actions += [
    call("rescue-pitlord", 490, "RescueUnitBJ", [unit_arg("Nplh"), player_arg(0), True],
         "Take the placed Pit Lord as the Howl caster"),
    teleport("pitlord-clearing", 492, "Nplh", -4736, -5632,
             "The clearing Acid Bomb proved visible to player zero"),
    teleport("demon-howling", 494, "Edem", -4436, -5632,
             "300 units from the Pit Lord, inside the 500 radius"),
    holds("demon-holds-2", 498, "Edem"),
    call("demon-life-2", 500, "SetUnitLifeBJ", [unit_arg("Edem"), 500],
         "Howl deals no damage, so life must stay near 500"),
    call("pitlord-mana", 502, "SetUnitManaPercentBJ", [unit_arg("Nplh"), 100],
         "Ensure the Pit Lord can cast"),
    observe("demon-before-howl", 512, "Edem", {"alive": True}),
    order("cast-howl", 520, "Nplh", "howlofterror", noTarget=True),
]
# The debuff has to land while the two players are still hostile.
actions += alliance(534, ALLIED, "howl-calm")
actions += [
    observe("demon-after-howl", 585, "Edem", since="demon-before-howl",
            delta={"buffCount": {"gt": 0}}),
    observe("howl-expired", 868, "Edem", since="demon-after-howl",
            delta={"buffCount": {"lt": 0}}),
]
actions += alliance(870, UNALLIED, "fan-hostile")

# ---- 4. Fan of Knives (AEfk): DataA to every enemy in 400 --------------------
actions += [
    call("rescue-warden", 872, "RescueUnitBJ", [unit_arg("Ewar"), player_arg(0), True],
         "Take the placed Warden as the Fan caster"),
    teleport("warden-clearing", 874, "Ewar", -4736, -5632,
             "The clearing Acid Bomb proved visible to player zero"),
    teleport("demon-fan", 876, "Edem", -4100, -5632,
             "Park the demon outside the 400 radius so only one unit is measured"),
    call("rescue-keeper-enemy", 878, "RescueUnitBJ", [unit_arg("Ekee"), player_arg(1), True],
         "Ekee is the Fan victim: this map's Edem ignores the spell"),
    teleport("keeper-fan", 880, "Ekee", -4536, -5632,
             "200 units from the Warden, inside the 400 radius, outside melee"),
    call("keeper-damaged-2", 882, "SetUnitLifeBJ", [unit_arg("Ekee"), 500],
         "A known starting life makes the Fan damage readable"),
    call("warden-mana", 884, "SetUnitManaPercentBJ", [unit_arg("Ewar"), 100],
         "Ensure the Warden can cast"),
    holds("warden-holds", 886, "Ewar"),
    holds("keeper-holds", 888, "Ekee"),
    observe("fan-keeper-before", 902, "Ekee", {"alive": True}),
    order("cast-fan-of-knives", 900, "Ewar", "fanofknives", noTarget=True),
]
actions += alliance(910, ALLIED, "fan-calm")
actions += [
    observe("fan-damage", 945, "Ekee", since="fan-keeper-before",
            delta={"life": {"max": -45}}),
    observe("warden-still-alive", 948, "Ewar", {"alive": True}),
]

actions.sort(key=lambda action: action["tick"])
document = {"version": 1, "name": "allunits-batch1b", "map": "All-Units.w3x",
            "exitWhenDone": True, "actions": actions}

with io.open("tests/scenarios/allunits-batch1b.json", "w", encoding="utf-8") as handle:
    json.dump(document, handle, ensure_ascii=False, indent=1)

print("actions", len(actions), "last tick", actions[-1]["tick"])
