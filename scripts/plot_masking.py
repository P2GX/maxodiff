#!/usr/bin/env python3
"""Plot the masking benchmark: proposed lists of tests against random lists.

    python3 plot_masking.py masking_cases.tsv [-o masking_figure]

Writes <out>.png, <out>.pdf and <out>.svg. Needs matplotlib.
"""
import argparse
import csv
import statistics
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt

INK, MUTED, GRID = "#0b0b0b", "#52514e", "#e4e3df"
# method in the file, label, colour; methods that are not in the file are left out
METHODS = [("rank_change_filtered", "Mean rank change", "#2a78d6"),
           ("maxodiff_filtered", "maxodiff", "#eb6834"),
           ("random", "Random", "#8a8984")]


def panel(ax, subsets, methods, column, title, ylabel, scale, label_format):
    width = 0.72 / len(methods)
    top = 0
    for m, (method, label, colour) in enumerate(methods):
        for s, rows in enumerate(subsets):
            values = [float(r[column]) * scale for r in rows if r["method"] == method]
            mean = statistics.mean(values)
            half = 1.96 * statistics.stdev(values) / len(values) ** 0.5
            x = s + (m - (len(methods) - 1) / 2) * width
            ax.bar(x, mean, width * 0.92, color=colour, label=label if s == 0 else None, zorder=2)
            ax.errorbar(x, mean, yerr=half, color=INK, linewidth=1, capsize=3, zorder=3)
            ax.annotate(label_format.format(mean), (x, mean + half), xytext=(0, 4),
                        textcoords="offset points", ha="center", fontsize=10, color=INK)
            top = max(top, mean + half)
    ax.set_title(title, loc="left", fontsize=12, color=INK, pad=10)
    ax.set_ylabel(ylabel, color=MUTED)
    cases = [len({r["phenopacket_id"] for r in rows}) for rows in subsets]
    ax.set_xticks([0, 1], [f"All cases\n(n = {cases[0]})", f"Diagnosis not ranked first\n(n = {cases[1]})"])
    ax.set_ylim(0, top * 1.18)
    ax.yaxis.grid(True, color=GRID, linewidth=0.8)
    ax.set_axisbelow(True)
    ax.tick_params(length=0, colors=MUTED)
    ax.tick_params(axis="x", labelsize=10, labelcolor=INK)
    for side in ("top", "right", "left"):
        ax.spines[side].set_visible(False)
    ax.spines["bottom"].set_color(MUTED)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("cases", type=Path, help="the _cases.tsv file written by the masking command")
    parser.add_argument("-o", "--out", type=Path, default=Path("masking_figure"), help="output name without suffix")
    args = parser.parse_args()

    with open(args.cases, encoding="utf-8") as handle:
        rows = list(csv.DictReader(handle, delimiter="\t"))
    if not rows:
        parser.error(f"no result rows in {args.cases}")
    present = {r["method"] for r in rows}
    methods = [m for m in METHODS if m[0] in present]
    subsets = [rows, [r for r in rows if float(r["rank_without"]) > 1]]

    plt.rcParams.update({"font.family": "sans-serif",
                         "font.sans-serif": ["Helvetica Neue", "Helvetica", "Arial", "DejaVu Sans"],
                         "pdf.fonttype": 42, "svg.fonttype": "none"})
    fig, (left, right) = plt.subplots(1, 2, figsize=(10, 4.6))
    panel(left, subsets, methods, "recovered", "A   Removed findings recovered", "Mean share (%)", 100, "{:.0f}%")
    panel(right, subsets, methods, "gain", "B   Movement of the correct diagnosis", "Mean change in 1/rank", 1, "{:.3f}")
    fig.legend(*left.get_legend_handles_labels(), loc="upper left", ncols=len(methods), frameon=False,
               bbox_to_anchor=(0.01, 1.0))
    fig.tight_layout(w_pad=4, rect=(0, 0, 1, 0.92))

    for suffix in ("png", "pdf", "svg"):
        fig.savefig(f"{args.out}.{suffix}", dpi=300)
    print(f"wrote {args.out}.png, .pdf and .svg")


if __name__ == "__main__":
    main()
