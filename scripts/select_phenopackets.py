#!/usr/bin/env python3
"""Select one phenopacket per disease from a Phenopacket Store release, for maxodiff benchmarking.

A phenopacket is eligible if it names exactly one disease, that disease has phenotype annotations in
phenotype.hpoa, and it has at least --min-observed observed HPO terms. One eligible phenopacket per
disease is then drawn at random with a fixed seed, so the same inputs give the same selection.

Writes the selected files into one flat directory (the benchmarking command does not look into
subdirectories) and a manifest next to it. Only the Python standard library is needed.
"""
import argparse
import hashlib
import json
import random
import sys
import zipfile
from collections import Counter, defaultdict
from pathlib import Path


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for block in iter(lambda: handle.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def annotated_diseases(hpoa):
    """Disease ids with at least one phenotype (aspect P) annotation that is not negated."""
    diseases = set()
    with open(hpoa, encoding="utf-8") as handle:
        columns = None
        for line in handle:
            if line.startswith("#"):
                continue
            fields = line.rstrip("\n").split("\t")
            if columns is None:
                columns = {name: i for i, name in enumerate(fields)}
                continue
            if fields[columns["aspect"]] == "P" and fields[columns["qualifier"]] != "NOT":
                diseases.add(fields[columns["database_id"]])
    return diseases


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--zip", required=True, type=Path, help="Phenopacket Store all_phenopackets.zip")
    parser.add_argument("--hpoa", required=True, type=Path, help="the phenotype.hpoa that maxodiff will use")
    parser.add_argument("--out", required=True, type=Path, help="output directory (must not exist or be empty)")
    parser.add_argument("--min-observed", type=int, default=1, help="minimum observed HPO terms (default: 1)")
    parser.add_argument("--seed", type=int, default=42, help="random seed (default: 42)")
    args = parser.parse_args()

    if args.out.exists() and any(args.out.iterdir()):
        sys.exit(f"{args.out} is not empty; choose a new directory so that old files are not benchmarked")

    known = annotated_diseases(args.hpoa)
    by_disease = defaultdict(list)
    excluded = Counter()

    with zipfile.ZipFile(args.zip) as archive:
        for name in sorted(archive.namelist()):
            if not name.endswith(".json"):
                continue
            packet = json.loads(archive.read(name))
            diseases = {d["term"]["id"]: d["term"].get("label", "") for d in packet.get("diseases", [])}
            features = packet.get("phenotypicFeatures", [])
            n_excluded = sum(1 for f in features if f.get("excluded", False))
            n_observed = len(features) - n_excluded
            if len(diseases) != 1:
                excluded["not exactly one disease"] += 1
                continue
            disease_id, label = next(iter(diseases.items()))
            if disease_id not in known:
                excluded["disease not in phenotype.hpoa"] += 1
            elif n_observed < args.min_observed:
                excluded["too few observed terms"] += 1
            else:
                by_disease[disease_id].append((name, packet["id"], label, n_observed, n_excluded))

        args.out.mkdir(parents=True, exist_ok=True)
        rng = random.Random(args.seed)
        rows = []
        for disease_id in sorted(by_disease):
            candidates = by_disease[disease_id]
            name, packet_id, label, n_observed, n_excluded = rng.choice(candidates)
            cohort = Path(name).parent.name
            file_name = f"{cohort}__{Path(name).name}"
            (args.out / file_name).write_bytes(archive.read(name))
            rows.append((file_name, packet_id, disease_id, label, cohort, n_observed, n_excluded,
                         len(candidates), name))

    manifest = args.out.parent / f"{args.out.name}_manifest.tsv"
    with open(manifest, "w", encoding="utf-8") as handle:
        handle.write(f"# archive: {args.zip.name} sha256={sha256(args.zip)}\n")
        handle.write(f"# hpoa: sha256={sha256(args.hpoa)}\n")
        handle.write(f"# seed={args.seed} min_observed={args.min_observed}\n")
        handle.write("file\tphenopacket_id\tdisease_id\tdisease_label\tcohort\t"
                     "n_observed\tn_excluded\tn_eligible_for_disease\tpath_in_zip\n")
        for row in rows:
            handle.write("\t".join(map(str, row)) + "\n")

    duplicated = [i for i, n in Counter(r[1] for r in rows).items() if n > 1]
    print(f"selected {len(rows)} phenopackets (one per disease) into {args.out}")
    print(f"manifest: {manifest}")
    for reason, count in excluded.items():
        print(f"not eligible, {reason}: {count}")
    if duplicated:
        print(f"WARNING: phenopacket ids occur more than once: {duplicated[:5]}")


if __name__ == "__main__":
    main()
