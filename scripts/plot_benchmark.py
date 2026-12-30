#!/usr/bin/env python3
"""Plot maxodiff benchmark results: original against random initial diseases.

    python3 plot_benchmark.py results.tsv [-o benchmark_figure]

Writes <out>.png, <out>.pdf and <out>.svg. Needs matplotlib.
"""
import argparse
import csv
import random
import statistics
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt

INK, MUTED, GRID = "#0b0b0b", "#52514e", "#e4e3df"
ORIGINAL, RANDOM = "#2a78d6", "#8a8984"  # the real arm in colour, the control in grey


def panel(ax, original, control, title, ylabel, decimals):
    rng = random.Random(1)  # fixed jitter, so the figure is the same every time
    point_alpha = max(0.12, min(0.7, 60 / len(original)))
    for x, values, colour in ((0, original, ORIGINAL), (1, control, RANDOM)):
        ax.scatter([x - 0.27 + rng.uniform(-0.09, 0.09) for _ in values], values,
                   s=11, color=colour, alpha=point_alpha, linewidths=0, zorder=2)
        ax.boxplot(values, positions=[x + 0.07], widths=0.34, patch_artist=True, showfliers=False,
                   zorder=3,
                   boxprops={"facecolor": colour, "edgecolor": colour, "linewidth": 0},
                   medianprops={"color": "white", "linewidth": 2},
                   whiskerprops={"color": colour, "linewidth": 1.2},
                   capprops={"color": colour, "linewidth": 1.2})
        median = statistics.median(values)
        ax.annotate(f"{median:.{decimals}f}", (x + 0.24, median), xytext=(5, 0),
                    textcoords="offset points", va="center", fontsize=10, color=INK)

    ax.set_title(title, loc="left", fontsize=12, color=INK, pad=10)
    ax.set_ylabel(ylabel, color=MUTED)
    ax.set_xticks([0, 1], ["Original", "Random"])
    ax.set_xlim(-0.55, 1.55)
    ax.set_ylim(bottom=0)
    ax.yaxis.grid(True, color=GRID, linewidth=0.8)
    ax.set_axisbelow(True)
    ax.tick_params(length=0, colors=MUTED)
    ax.tick_params(axis="x", labelsize=11, labelcolor=INK)
    for side in ("top", "right", "left"):
        ax.spines[side].set_visible(False)
    ax.spines["bottom"].set_color(MUTED)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("results", type=Path, help="TSV written by the benchmarking command")
    parser.add_argument("-o", "--out", type=Path, default=Path("benchmark_figure"), help="output name without suffix")
    args = parser.parse_args()

    with open(args.results, encoding="utf-8") as handle:
        records = list(csv.DictReader(handle, delimiter="\t"))
    # The benchmarking command appends to an existing file, so a rerun leaves a second header line and
    # second rows for the same cases. Drop the headers and keep the latest row of each case.
    records = [r for r in records if r["PhenopacketId"] != "PhenopacketId"]
    rows = list({r["PhenopacketId"]: r for r in records}.values())
    if len(rows) < len(records):
        print(f"WARNING: {len(records) - len(rows)} repeated cases in {args.results}; using the latest row of each")
    if len({(r["nDiseases"], r["nRepetitions"]) for r in rows}) > 1:
        parser.error(f"{args.results} mixes runs with different -ND or -NR")
    if not rows:
        parser.error(f"no result rows in {args.results}")

    def column(name):
        return [float(r[name]) for r in rows]

    plt.rcParams.update({"font.family": "sans-serif",
                         "font.sans-serif": ["Helvetica Neue", "Helvetica", "Arial", "DejaVu Sans"],
                         "pdf.fonttype": 42, "svg.fonttype": "none"})
    fig, (left, right) = plt.subplots(1, 2, figsize=(10, 4.8))
    panel(left, column("maxoIcSum"), column("maxoIcSumRandom"),
          "A   Information content of simulated findings", "Total IC", 0)
    panel(right, column("maxoFinalScore"), column("maxoFinalScoreRandom"),
          "B   Change in disease ranking", "maxodiff score", 1)
    fig.supxlabel("Initial diseases", fontsize=11, color=MUTED)
    fig.suptitle(f"{len(rows)} cases  ·  {rows[0]['nDiseases']} diseases  ·  "
                 f"{rows[0]['nRepetitions']} repetitions", x=0.01, ha="left", fontsize=10, color=MUTED)
    fig.tight_layout(w_pad=4)

    for suffix in ("png", "pdf", "svg"):
        fig.savefig(f"{args.out}.{suffix}", dpi=300)
    print(f"wrote {args.out}.png, .pdf and .svg from {len(rows)} cases")


if __name__ == "__main__":
    main()
