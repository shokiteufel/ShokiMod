"""Stores the data for shard fusions: the recipes once, the prices often.

Runs as a GitHub Action, not on the player's PC - the bazaar alone is three and a
half megabytes that nobody wants to fetch in the game loop.

Two files are written out, and the separation is the whole point:

    shardrecipes.json   all of roughly 128,000 combinations, about one and a half
                        megabytes. Only changes when Hypixel adds new shards.
    shardprices.json    a good three hundred shards with price, name, category and
                        quantity - fourteen kilobytes, fresh every ten minutes.

There used to be a precalculated top list with four hundred rows here. That was
convenient and wrong: anyone searching for a particular shard found nothing, because
its fusions were not among the best four hundred - Abyssal Miner, for instance,
appears in 1,373 combinations and in not a single one of those. A list that only
knows the top cannot answer the question "what do I do with this shard".

So the calculation happens in the mod. That sounds like a lot and is not: a hundred
thousand multiplications cost less there than a single frame. The expensive part was
never the calculation but fetching the bazaar data - and exactly that stays here.

The recipes come from SkyShards (https://github.com/Campionnn/SkyShards, MIT).
How many shards a fusion consumes is not in the recipe but with the shard itself:
fuse_amount, usually 5, for some 2. A fusion takes this amount of each ingredient -
"Sun Fish + Sun Fish" means five plus five, not one plus one.

    python shardprofit.py [directory]
"""
from __future__ import annotations

import hashlib
import json
import sys
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

SKYSHARDS = "https://raw.githubusercontent.com/Campionnn/SkyShards/master/public"
FUSIONEN = SKYSHARDS + "/fusion-data.json"
EIGENSCHAFTEN = SKYSHARDS + "/fusion-properties.json"
BAZAAR = "https://api.hypixel.net/v2/skyblock/bazaar"
KOPF = {"User-Agent": "ShokiMod-shardprofit (+https://github.com/shokiteufel/ShokiMod)"}

# Anything traded less often than this is not an opportunity but a trap: the price
# then comes from a single offer and does not hold up to any quantity.
# Filtering no longer happens here - the mod gets the volume delivered and decides
# for itself, so that the value can also be shown in the window
MINDESTUMSATZ = 1000


def holen(url: str) -> dict:
    anfrage = urllib.request.Request(url, headers=KOPF)
    with urllib.request.urlopen(anfrage, timeout=120) as antwort:
        return json.load(antwort)


def rezepte_bauen(fusionen: dict, handelbar: set) -> dict:
    """All combinations whose three shards involved can be traded.

    Grouped by result and yield; the ingredients are listed flat one after another,
    always in pairs. Compared to nested pairs that saves a good half megabyte of
    brackets, and the mod reads it in a single pass.
    """
    out = {}
    for ergebnis, nach_menge in fusionen["recipes"].items():
        if ergebnis not in handelbar:
            continue
        for menge, paare in nach_menge.items():
            flach = []
            for paar in paare:
                if not isinstance(paar, list) or len(paar) != 2:
                    continue
                a, b = paar
                if a in handelbar and b in handelbar:
                    flach.append(a)
                    flach.append(b)
            if flach:
                out.setdefault(ergebnis, {})[str(menge)] = flach
    return out


def preise_bauen(fusionen: dict, eigenschaften: dict, produkte: dict,
                 handelbar: set) -> dict:
    """Per shard, everything the mod needs to calculate and display.

    The two bazaar numbers mean different things depending on the direction:

        buyPrice   what one costs when taken immediately (instabuy),
                   and at the same time what a sell order brings in
        sellPrice  what one brings when given away immediately (instasell),
                   and at the same time what a buy order costs

    That is why both are there instead of a precalculated spread. The keys are a
    single letter: with three hundred shards that accounts for a third of the file size.
    """
    shards = fusionen["shards"]
    out = {}
    for code in sorted(handelbar):
        s = shards[code]
        q = produkte[s["internal_id"]]["quick_status"]
        eig = eigenschaften.get(code, {})
        out[code] = {
            "n": s.get("name", code),
            # The bazaar ID: with it the mod can also fetch prices directly from
            # Hypixel instead of waiting for the next run here
            "i": s["internal_id"],
            "s": (s.get("type") or "").upper(),
            "r": (s.get("rarity") or "").upper(),
            # How many of this shard a fusion takes
            "f": int(s.get("fuse_amount") or 5),
            # instant buy / instant sell, per item
            "k": round(q.get("buyPrice") or 0),
            "v": round(q.get("sellPrice") or 0),
            # weekly volume, the smaller of the two directions
            "u": int(min(q.get("buyMovingWeek", 0), q.get("sellMovingWeek", 0))),
            "g": eig.get("category") or "",
        }
    return out


def main() -> int:
    ordner = Path(sys.argv[1] if len(sys.argv) > 1 else ".")
    ordner.mkdir(parents=True, exist_ok=True)
    try:
        fusionen = holen(FUSIONEN)
        eigenschaften = holen(EIGENSCHAFTEN)
        bazaar = holen(BAZAAR)
    except (urllib.error.URLError, json.JSONDecodeError, OSError) as e:
        print("Fetching data failed: %s" % e, file=sys.stderr)
        return 1

    produkte = bazaar.get("products") or {}
    if not produkte:
        print("The bazaar returned nothing", file=sys.stderr)
        return 1

    shards = fusionen["shards"]
    handelbar = {c for c, s in shards.items() if s.get("internal_id") in produkte}
    if not handelbar:
        print("Not a single shard found in the bazaar", file=sys.stderr)
        return 1

    rezepte = rezepte_bauen(fusionen, handelbar)
    kombinationen = sum(len(f) // 2 for m in rezepte.values() for f in m.values())
    if kombinationen < 1000:
        print("Only %d combinations - something is wrong" % kombinationen,
              file=sys.stderr)
        return 1

    # The recipes' ID: if it does not change, the mod does not have to fetch the one
    # and a half megabytes again. It is in the small file that arrives every ten
    # minutes anyway - so the check costs nothing extra
    roh = json.dumps(rezepte, separators=(",", ":"), sort_keys=True)
    kennung = hashlib.sha256(roh.encode("utf-8")).hexdigest()[:16]

    (ordner / "shardrecipes.json").write_text(json.dumps({
        "kennung": kennung,
        "kombinationen": kombinationen,
        "quelle": "https://github.com/Campionnn/SkyShards (MIT)",
        "rezepte": rezepte,
    }, separators=(",", ":")), encoding="utf-8")

    (ordner / "shardprices.json").write_text(json.dumps({
        "aktualisiert": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "rezeptKennung": kennung,
        "kombinationen": kombinationen,
        "mindestumsatz": MINDESTUMSATZ,
        "shards": preise_bauen(fusionen, eigenschaften, produkte, handelbar),
    }, separators=(",", ":")), encoding="utf-8")

    gross = (ordner / "shardrecipes.json").stat().st_size
    klein = (ordner / "shardprices.json").stat().st_size
    print("%d combinations, %d shards - recipes %.1f MB (%s), prices %.0f KB"
          % (kombinationen, len(handelbar), gross / 1e6, kennung, klein / 1e3))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
