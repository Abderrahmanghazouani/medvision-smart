"""Campagne non GUI. Les secrets proviennent du fichier -q uniquement."""
import argparse
import csv
import json
import os
import shutil
import subprocess
from collections import Counter
from pathlib import Path

SCENARIOS = {
    "smoke1": (1, 1, 1),
    "p10": (10, 2, 10),
    "p50": (50, 5, 10),
    "p100": (100, 10, 10),
    "p100dense": (100, 1, 10),
    "segmentation": (0, 1, 1),
}
READS = ("GET exams", "GET segmentations/stats", "GET models")


def verify(out, name, users, loops):
    with (out / (name + ".jtl")).open(encoding="utf-8", newline="") as f:
        rows = list(csv.DictReader(f))
    expected = {"POST - Login": users or 1}
    if users:
        expected.update({label: users * loops for label in READS})
    else:
        expected["POST segmentations"] = 1
    if Counter(row["label"] for row in rows) != expected:
        raise SystemExit(f"{name} incomplet, attendu {expected}")
    if any(not r["URL"].startswith("http://localhost:8080/api/v1/") for r in rows):
        raise SystemExit("Destination inattendue")
    if not (out / name / "index.html").is_file():
        raise SystemExit("Rapport HTML absent")
    stats = json.loads((out / name / "statistics.json").read_text())
    peak = max(int(row["allThreads"]) for row in rows)
    if name != "p100" and peak < (users or 1):
        raise SystemExit(f"{name} pic insuffisant {peak}")
    result = []
    for label, s in sorted(stats.items()):
        subset = [r for r in rows if label in ("Total", r["label"])]
        http = sum(r["responseCode"] != ("201" if r["label"] == "POST segmentations"
                                         else "200") for r in subset)
        if len(subset) != s["sampleCount"]:
            raise SystemExit("Rapport incohérent")
        result.append([name, label, peak, len(subset), http, s["errorCount"]] +
                      [round(s[k], 3) for k in ("errorPct", "throughput", "meanResTime",
                                                "medianResTime", "pct2ResTime", "pct3ResTime")])
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", type=Path, default=Path("reports"))
    parser.add_argument("--verify", action="store_true")
    parser.add_argument("--exam")
    parser.add_argument("--strict", action="store_true")
    args = parser.parse_args()
    if not args.verify:
        # L'exécutable JMeter et le fichier de propriétés (identifiants du compte de test) viennent
        # de variables d'environnement, jamais de la ligne de commande : aucune valeur libre n'est
        # transmise à subprocess. On vérifie qu'il s'agit bien de JMeter et d'un vrai fichier .properties.
        jmeter = shutil.which(os.environ.get("JMETER_BIN", "jmeter"))
        if jmeter is None or not Path(jmeter).name.lower().startswith("jmeter"):
            parser.error("JMETER_BIN doit désigner l'exécutable JMeter (ou jmeter dans le PATH)")
        proprietes = Path(os.environ.get("JMETER_PROPERTIES", "")).resolve()
        if proprietes.suffix != ".properties" or not proprietes.is_file():
            parser.error("JMETER_PROPERTIES doit désigner un fichier .properties existant")
        args.out.mkdir(parents=True, exist_ok=False)
    results = []
    for name, (users, ramp, loops) in SCENARIOS.items():
        if not users and not args.exam and not (args.verify and (args.out / "segmentation.jtl").exists()):
            continue
        if not args.verify:
            cmd = [jmeter, "-n", "-t", "medvision.jmx", "-q", str(proprietes),
                   f"-Jusers={users}", f"-JrampUp={ramp}", f"-Jloops={loops}",
                   f"-JsegUsers={int(not users)}", "-l", str(args.out / (name + ".jtl")),
                   "-j", str(args.out / (name + ".log")), "-e", "-o", str(args.out / name)]
            if not users:
                from uuid import UUID
                cmd.append(f"-JtestExamId={UUID(args.exam)}")
            subprocess.run(cmd, check=True)
        results.extend(verify(args.out, name, users, loops))
    with (args.out / "mesures.csv").open("w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f, lineterminator="\n")
        writer.writerow("scenario,label,pic_threads,n,http_ko,ko,erreur_pct,req_s,moy_ms,med_ms,p95_ms,p99_ms".split(","))
        writer.writerows(results)
    if args.strict and any(row[5] for row in results):
        raise SystemExit("Assertions en échec")


if __name__ == "__main__":
    main()
