# Benchmarking maxodiff on Phenopacket Store

To assess the performance of maxodiff, we used the following procedure, which runs the `benchmarking` command on one phenopacket per disease.

## 1. What is measured

For each phenopacket the command

1. runs maxodiff on the 20 top-ranked diseases (the *real* arm) and takes the top-ranked MAxO term;
2. draws 50 random sets of 20 diseases (seeds 0, 10, ..., 490), each kept in Phenomizer order, and evaluates
   the same MAxO term on each (the *random* arm);
3. writes one row with the real score and the mean random score.

See section 8 for what the comparison does and does not show.

## 2. Requirements

- Java 21 or newer (tested with Java 25), Python 3.9 or newer
- a local clone of maxodiff
- a local clone of maxo-annotations, if the curations to be tested are not yet on GitHub
- `all_phenopackets.zip` from a [Phenopacket Store release](https://github.com/monarch-initiative/phenopacket-store/releases)
- about 8 GB of free memory

## 3. Set up a run directory

Keep each benchmark in its own directory outside the repository, so that its inputs stay frozen.
Use a new directory for every benchmark. Set these variables **in every new terminal** (adjust the paths):

```bash
export MAXODIFF=$HOME/GIT/maxodiff RUN=$HOME/maxodiff-benchmark/2026-12-30
```

```bash
export STORE=$HOME/GIT/phenopacket-store/all_phenopackets.zip ANNOTATIONS=$HOME/GIT/maxo-annotations/data/poet/maxo_diagnostic_annotations.tsv
```

```bash
mkdir -p "$RUN/data"
```

If a command fails with a path such as `/data/...`, the variables are not set. Check with `echo "$RUN"`.

## 4. Build and download

Commit your changes first, so that the recorded commit describes the code that ran. Then build and fetch the
latest HPO and MAxO files:

```bash
"$MAXODIFF/scripts/setup.sh" --update
```

This runs the tests, builds the JAR files, backs up `maxodiff/data`, downloads the current files and computes
`term-pair-similarity.ser`.

To do the same by hand, without the backup:

```bash
cd "$MAXODIFF" && ./mvnw clean package && java -jar maxodiff-cli/target/maxodiff-cli.jar download -w
```

## 5. Freeze the JAR and data files

```bash
cp "$MAXODIFF/maxodiff-cli/target/maxodiff-cli.jar" "$RUN/"
```

```bash
cp "$MAXODIFF"/data/{hp.json,phenotype.hpoa,maxo.json,maxo_diagnostic_annotations.tsv,term-pair-similarity.ser} "$RUN/data/"
```

`download` takes the annotations from GitHub. To benchmark local curations, copy them **over** the downloaded file:

```bash
cp "$ANNOTATIONS" "$RUN/data/"
```

Versions used on 2026-12-30:

| File | Version |
|---|---|
| `hp.json`, `phenotype.hpoa` | HPO 2026-12-09 |
| `term-pair-similarity.ser` | computed from the two files above |
| `maxo.json` | MAxO 2026-12-30 |
| `maxo_diagnostic_annotations.tsv` | local maxo-annotations clone |

The MAxO release must contain every term used in the annotations.

### Check that each MAxO term has one label

A term with two different labels stops every run with `IllegalStateException: Duplicate key`. This command
lists such terms and should print nothing:

```bash
awk -F'\t' '$4 ~ /^MAXO:/ && !seen[$4 FS $5]++ {n[$4]++} END {for (i in n) if (n[i] > 1) print i}' "$RUN/data/maxo_diagnostic_annotations.tsv"
```

On 2026-12-30 it reports `MAXO:0001451`, labelled both "stool diagnostic procedure" and "diagnostic procedure
of feces". The second is the label in `maxo.json`. Correct the row in maxo-annotations, or patch the frozen copy:

```bash
awk -F'\t' -v OFS='\t' '$4=="MAXO:0001451"{$5="diagnostic procedure of feces"}1' "$RUN/data/maxo_diagnostic_annotations.tsv" > "$RUN/data/tmp.tsv" && mv "$RUN/data/tmp.tsv" "$RUN/data/maxo_diagnostic_annotations.tsv"
```

## 6. Select the phenopackets

```bash
python3 "$MAXODIFF/scripts/select_phenopackets.py" --zip "$STORE" --hpoa "$RUN/data/phenotype.hpoa" --out "$RUN/ppkts"
```

A phenopacket is eligible if it names exactly one disease, that disease has phenotype annotations in
`phenotype.hpoa`, and it has at least one observed HPO term (`--min-observed`). One eligible phenopacket per
disease is drawn at random (`--seed 42`). All files go into one flat directory, because the command does not
read subdirectories. `ppkts_manifest.tsv` records each file, its disease, and checksums of the inputs.

With Phenopacket Store 0.1.28 and HPO 2026-12-09 this gives **874 phenopackets**. 71 phenopackets are not
eligible because their disease is not in `phenotype.hpoa`, and 12 have no observed term.

The output directory must be new or empty.

## 7. Run

Record what is being run:

```bash
{ date; git -C "$MAXODIFF" rev-parse HEAD; git -C "$MAXODIFF" status --short; java -version; shasum -a 256 "$RUN"/maxodiff-cli.jar "$RUN"/data/*; } > "$RUN/provenance.txt" 2>&1
```

Do this after the last change to the data files. Then try ten cases before the full run:

```bash
mkdir "$RUN/trial" && ls "$RUN"/ppkts/*.json | head -50 | while read f; do cp "$f" "$RUN/trial/"; done
```

```bash
java -Xmx8g -jar "$RUN/maxodiff-cli.jar" benchmarking -p unused -m "$RUN/data" --ppktdir "$RUN/trial" -ND 20 -NR 80 -t 8 -o "$RUN/trial.tsv" > "$RUN/trial.log" 2>&1
```

The command prints nothing, because all output goes to the log. It should take one to two minutes. The result
should have 11 lines (a header and 10 cases):

```bash
wc -l "$RUN/trial.tsv"
```

If the file is missing or short, look for the reason:

```bash
grep -m5 ERROR "$RUN/trial.log"
```

Then the full run. `caffeinate` stops the Mac from sleeping.

```bash
caffeinate -i java -Xmx8g -jar "$RUN/maxodiff-cli.jar" benchmarking -p unused -m "$RUN/data" --ppktdir "$RUN/ppkts" -ND 20 -NR 80 -t 8 -o "$RUN/results.tsv" > "$RUN/benchmark.log" 2>&1
```

Ten cases took about 75 seconds on a 14-core Mac with 36 GB, so expect 1.5 to 2 hours for 874. To follow the
progress from a second terminal (set `RUN` there first):

```bash
grep "Finished .* of .* phenopackets" "$RUN/benchmark.log" | tail -1
```

### Options that are easy to get wrong

| Use | Note |
|---|---|
| `-p unused` | `-p` is required even with `--ppktdir`. The value only has to be something that is not a file. |
| `-m DIR` | Data directory. `-d` is accepted but ignored. |
| `-ND 20` | Number of diseases. `-n` is accepted but ignored. |
| `-NR 80` | Number of repetitions. `-nr` is accepted but ignored. |
| `-o FILE` | Tab-separated. Rows are **appended**, so use a new file name for every run. |

## 8. Check and interpret

### Failures

A failed case is logged and left out of the results. Both commands should print 0:

```bash
grep -c "ERROR" "$RUN/benchmark.log"
```

```bash
grep -c "Parallel execution failed" "$RUN/benchmark.log"
```

A "Parallel execution failed" line is more serious than a missing row: a row is still written, with a random
score averaged over only the runs that finished.

The number of rows should equal the number of phenopackets (874 rows plus the header):

```bash
wc -l "$RUN/results.tsv"
```

### Summary

```bash
python3 - "$RUN/results.tsv" <<'EOF'
import csv, statistics, sys
rows = list(csv.DictReader(open(sys.argv[1]), delimiter="\t"))
real = [float(r["maxoFinalScore"]) for r in rows]
rand = [float(r["maxoFinalScoreRandom"]) for r in rows]
diff = [a - b for a, b in zip(real, rand)]
print(f"cases {len(rows)}")
print(f"mean score: real {statistics.mean(real):.2f}, random {statistics.mean(rand):.2f}")
print(f"median difference {statistics.median(diff):.2f}, real > random in {sum(d > 0 for d in diff) / len(diff):.0%}")
EOF
```

### Columns

| Column | Meaning |
|---|---|
| `PhenopacketId` | joins to `phenopacket_id` in the manifest |
| `maxoTerm` | top-ranked MAxO term of the real arm |
| `maxoFinalScore` | its score: rank-weighted sum of rank changes, averaged over repetitions |
| `maxoFinalScoreRandom` | the same term's score, averaged over 50 random disease sets |
| `nMaxoTerms` | number of MAxO terms evaluated in the real arm |
| `nDiscoverablePhenotypes` | distinct HPO terms drawn, for each of the 10 top-ranked terms |
| `maxoIcSum`, `maxoIcSumRandom` | summed information content of the terms drawn, real and random |
| `maxoTermRandomIdx`, `nMaxoTermsRandom`, `randomDiseaseIndex` | placeholders (-1, -1, 0); ignore |

### Limitations

- **Findings come from the real differential in both arms.** The random arm re-ranks random diseases, but
  its simulated findings are still drawn from the real top 500. This favours the real arm, and it makes
  `maxoIcSum` and `maxoIcSumRandom` nearly equal by construction.
- **Rank change is not correctness.** A higher score means the order changes more, not that the right
  disease moves up. The command does not use the phenopacket's diagnosis.
- **Number of findings.** Broad tests reveal more findings and therefore change more ranks. In an earlier
  analysis of 200 cases, the top-ranked test changed ranks no more than other tests that added the same number
  of findings.
- **Selection.** The test is evaluated on the score that was used to choose it.
- **Not exactly repeatable.** The random disease sets are seeded, the simulated findings are not.
- Cases whose publication was used to curate the disease annotations are not excluded.

## 9. What to keep

`ppkts_manifest.tsv`, `provenance.txt`, `results.tsv`, `benchmark.log`, and the `data` directory.
