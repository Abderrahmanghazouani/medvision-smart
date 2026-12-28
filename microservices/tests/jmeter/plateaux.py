"""Contrôle et synthèse des plateaux GET à partir des JTL CSV de JMeter."""
import argparse
import csv
from collections import Counter, defaultdict
from math import ceil
from pathlib import Path

SCENARIOS = [(10, 10, 120), (50, 25, 180), (100, 50, 180)]
BASE = "http://localhost:8080/api/v1/"
PATHS = {"POST - Login": "auth/login", "GET exams": "exams",
         "GET models": "models", "GET segmentations/stats": "segmentations/stats"}


def percentile(hist, pct):
    rank = ceil(hist_count(hist) * pct / 100)
    for ms, count in sorted(hist.items()):
        rank -= count
        if rank <= 0:
            return ms


def hist_count(hist):
    return sum(hist.values())


def measure(source, users, ramp, seconds, metrics, activity, distribution):
    with source.open(encoding="utf-8", newline="") as f:
        origin = min(int(row["timeStamp"]) for row in csv.DictReader(f))
        f.seek(0)
        start = origin + (ramp + 10) * 1000
        active = [Counter() for _ in range(seconds)]
        threads = [set() for _ in range(seconds)]
        hist = defaultdict(Counter)
        failures = Counter()
        http = Counter()
        logins = set()
        for row in csv.DictReader(f):
            label = row["label"]
            if row["URL"] != BASE + PATHS[label]:
                raise ValueError("Destination inattendue")
            stamp = int(row["timeStamp"])
            elapsed = int(row["elapsed"])
            if label == "POST - Login":
                if (row["success"] != "true" or stamp + elapsed > start
                        or row["threadName"] in logins):
                    raise ValueError("Authentification échouée, tardive ou répétée")
                logins.add(row["threadName"])
                continue
            second = (stamp - start) // 1000
            if not 0 <= second < seconds:
                continue
            active[second][int(row["grpThreads"])] += 1
            threads[second].add(row["threadName"])
            for key in (label, "Total"):
                hist[key][elapsed] += 1
                failures[key] += row["success"] != "true"
                http[key] += row["responseCode"] != "200"

    if len(logins) != users or set(hist) != (set(PATHS) - {"POST - Login"}) | {"Total"}:
        raise ValueError(f"Scénario incomplet pour {users} utilisateurs")
    for i, counts in enumerate(active):
        if set(counts) != {users} or threads[i] != logins:
            raise ValueError(f"Plateau incomplet à la seconde {i + 1} pour {users} utilisateurs")
        activity.writerow([users, i + 1, start + 1000 * i, min(counts), max(counts),
                           len(threads[i]), sum(counts.values())])
    for key, bins in sorted(hist.items()):
        n = hist_count(bins)
        mean = sum(t * count for t, count in bins.items()) / n
        metrics.writerow([users, ramp, seconds, key, n, round(n / seconds, 3),
                          round(mean, 3), percentile(bins, 95), percentile(bins, 99),
                          max(bins), http[key], failures[key], round(100 * failures[key] / n, 5)])
        for ms, count in sorted(bins.items()):
            distribution.writerow([users, key, ms, count])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path, nargs="?", default=Path("reports/plateaux"))
    folder = parser.parse_args().directory
    with (folder / "mesures.csv").open("w", newline="") as m, \
         (folder / "activite.csv").open("w", newline="") as a, \
         (folder / "distribution.csv").open("w", newline="") as d:
        metrics, activity, distribution = [csv.writer(f, lineterminator="\n") for f in (m, a, d)]
        metrics.writerow("utilisateurs,rampe_s,plateau_s,label,n,req_s,moy_ms,p95_ms,p99_ms,max_ms,http_ko,ko,erreur_pct".split(","))
        activity.writerow("utilisateurs,seconde,debut_epoch_ms,min_actifs,max_actifs,fils_distincts,get".split(","))
        distribution.writerow("utilisateurs,label,ms,n".split(","))
        for users, ramp, seconds in SCENARIOS:
            measure(folder / f"u{users}.jtl", users, ramp, seconds, metrics, activity, distribution)


if __name__ == "__main__":
    main()
