"""Résumer un relevé OndeStats ou afficher les gestes en direct."""
import argparse
import re
import sys
from collections import defaultdict
from statistics import mean

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--direct", action="store_true", help="une ligne par fenêtre, sans accumulation")
args = parser.parse_args()
groups = defaultdict(list)
previous_display = None
for line in sys.stdin:
    if "OndeStats" not in line:
        continue
    fields = dict(re.findall(r'(\w+)=([\dx-]+)', line))
    if not {"size", "underruns", "zero", "one", "two", "fps"}.issubset(fields):
        continue
    size = fields.pop("size")
    row = {k: int(v) for k, v in fields.items()}
    scene = ("paire" if not row["zero"] and not row["one"] else
             "vide" if not row["two"] and not row["one"] else "mixte")
    device = "GPU" if row.get("gpu") else "CPU"
    orientation = f"{row['display']}°" if "display" in row else "angle inconnu"
    sensitivity = ("sensible" if row.get("sensitive") else
                   "standard" if "sensitive" in row else "réglage inconnu")
    if args.direct:
        clock = re.search(r'\d\d:\d\d:\d\d', line)
        info = [clock[0] if clock else "—", orientation, f"{row['fps']} images/s",
                f"mains 0/1/2 {row['zero']}/{row['one']}/{row['two']}"]
        if orientation != previous_display and previous_display is not None:
            info.append("rotation")
        previous_display = orientation
        if row["two"]:
            info.append(f"même côté {row.get('duplicate', 0)}/{row['two']}")
        if "sensitive" in row:
            info.append(sensitivity)
            if row["one"]:
                info.append(f"accord seul/expression seule {row['chordOnly']}/{row['expressionOnly']}")
            if row["two"]:
                info.append("accord index seul/+pouce/+majeur "
                            f"{row['indexOnly']}/{row['indexThumb']}/{row['indexMiddle']}")
                if "filteredThumb" in row:
                    info.append(f"pouce filtré {row['filteredThumb']}")
        if row.get("playing"):
            info.append(f"majeur/mineur {row.get('major', '?')}/{row.get('minor', '?')}")
            if "majorI" in row:
                info.append(f"I de base maj/min {row['majorI']}/{row['minorI']}")
                info.append(f"renversé {row['inv']}")
                info.append("changements mode/degré/disposition "
                            f"{row['modeChanges']}/{row['degreeChanges']}/{row['voiceChanges']}")
        info.append(f"sous-alim. cumulées {row['underruns']}")
        print(" · ".join(info), flush=True)
        continue
    groups[(size, device, orientation, sensitivity, scene)].append(row)

for group, rows in groups.items():
    def total(key):
        return sum(r[key] for r in rows)
    n = sum(total(k) for k in ("zero", "one", "two"))
    if not n:
        continue
    print(*group, len(rows), "fenêtres,", n, "images")
    print("  mains 0/1/2", total("zero"), total("one"), total("two"),
          "doublons", total("duplicate"), "pertes", total("drops"))
    if "sensitive" in rows[0]:
        print("  accord seul / expression seule", total("chordOnly"), total("expressionOnly"))
        print("  main d’accord avec paire, index seul / index et pouce / index et majeur",
              total("indexOnly"), total("indexThumb"), total("indexMiddle"))
        print("  main d’accord avec paire, pouce ouvert toutes poses confondues", total("withThumb"))
        if all("filteredThumb" in row for row in rows):
            print("  pouces écartés du comptage par le contrôle horizontal", total("filteredThumb"))
    if all("major" in r and "minor" in r and "changes" in r for r in rows):
        print("  images sonores par mode, majeur / mineur",total("major"),total("minor"),
              "changements",total("changes"))
    if all({"root", "inv", "majorI", "minorI", "modeChanges", "degreeChanges",
            "voiceChanges"}.issubset(r) for r in rows):
        print("  images en position fondamentale / premier renversement", total("root"), total("inv"))
        print("  degré I en position fondamentale, majeur / mineur", total("majorI"), total("minorI"))
        print("  changements de mode / degré / disposition", total("modeChanges"),
              total("degreeChanges"), total("voiceChanges"))
        if group[-1] == "paire":
            by_label = defaultdict(list)
            for r in rows:
                label = ("distinctes" if r["duplicate"] == 0 else
                         "identiques" if r["duplicate"] == r["two"] else "variables")
                by_label[label].append(r)
            for label, subset in by_label.items():
                images = sum(r["two"] for r in subset)
                changes = sum(r["degreeChanges"] for r in subset)
                print("  étiquettes", label, "· fenêtres", len(subset), "· images", images,
                      "· changements de degré", changes)
    print("  min / moyenne / max par fenêtre")
    for k in ("fps","avgMs","maxMs","dspMs","queueMs","convertUs","waitUs","underruns"):
        values = [r[k] for r in rows if k in r]
        if values:
            print(" ", k, min(values), round(mean(values), 1), max(values))
