# Comparing test scores

The `compare-scores` command scores every MAxO diagnostic test for a patient in two ways, with the original
maxodiff simulation and with the *mean rank change*, and writes the results side by side. It also marks tests
that should not be proposed.

!!! note
    The rules on this page apply to `compare-scores` only. The web application and the other commands are
    unchanged.

## Mean rank change

For each test, maxodiff assumes in turn that one of the leading diseases is correct, draws the findings the test
would reveal at their annotated frequencies, and re-ranks the diseases. The score is the average number of places
a disease moves.

1. Take the leading diseases of the Phenomizer ranking (20 by default, `-n`).
2. Draw one of them as the correct disease, with probability proportional to 1/rank.
3. For each finding that the test can detect, and that is neither observed nor excluded in the patient, decide
   whether it is found. The probability is its frequency in the drawn disease.
4. Add the findings to the patient, rank the diseases again, and record how many places each disease moved.
5. Repeat (2000 times by default, `--draws`) and average over draws and diseases.

The random seed is fixed, so the same input gives the same scores. Findings are drawn independently of each
other. Tied diseases keep their original order.

A high score means that the test is likely to reorder the differential diagnosis. It does not mean that the
correct disease moves up.

The original maxodiff score also uses simulation, but chooses findings differently and counts each rank change
relative to the original rank. The two scores are therefore on different scales; compare the order of the tests,
not the values.

## Tests that are not proposed

### General tests

Some tests stand for many different examinations. They cover many findings and therefore tend to score higher
than specific tests. These are left out:

| Test | Also its subterms? |
|---|---|
| medical professional evaluation (MAXO:0000483) | yes |
| clinical assessment (MAXO:0000487) | no |
| physical examination (MAXO:0000527) | no |
| orthopedic surgeon evaluation (MAXO:0000478) | no |
| radiograph imaging procedure (MAXO:0000595) | no |

Specific radiographs, such as hand radiography, are still proposed. Dysmorphology assessment is also proposed:
it is a specialist examination that is often not done early in the diagnostic workup.

`--include-general` proposes the general tests too. (A few very broad terms, among them clinical assessment, are
removed when the annotations are loaded and never appear.)

A finding that is annotated only to a general test leads to no suggestion. This is a reason to annotate findings
with specific tests.

### Tests probably already performed

A test is hidden if the patient's findings suggest that it was already done.

- Findings that the test can detect and that are recorded, as observed or excluded, count in favour.
- Findings that the leading diseases predict but that are not recorded count against.
- The diseases are weighted by 1/rank.
- A finding that several tests can detect counts for less. If `n` tests can detect it, the probability of
  recording it without a particular test, relative to with it, is taken to be `1 - (1 - 0.2) / n` (`--q`).

The result is a probability, starting from 0.5 (`--prior`). The test is hidden if it is 0.9 or more
(`--hide-threshold`). A test without any recorded finding is never hidden. `--show-all` proposes hidden tests
too.

Tests that the phenopacket lists as performed are not scored at all.

### No prenatal use

maxodiff is not intended for prenatal use. The annotations of tests that can only be done before or at birth are
removed when the data are loaded, so that neither score ever proposes them: prenatal examination, fetal
procedure, fetal ultrasonography, prenatal renal ultrasonography, fetal MRI, diagnostic procedures of amniotic
fluid, umbilical blood sampling and cord blood gas analysis, each with its subterms (read from `maxo.json`).

## Running the command

Build the program and set up a data directory as described in [Benchmarking](benchmarking.md). Then, for one
phenopacket:

```bash
java -jar maxodiff-cli/target/maxodiff-cli.jar compare-scores -d data -p phenopacket.json -o one
```

For a directory of phenopackets:

```bash
java -jar maxodiff-cli/target/maxodiff-cli.jar compare-scores -d data --ppktdir ppkts -o all
```

| Option | Meaning | Default |
|---|---|---|
| `-d` | data directory | `data` |
| `-p`, `--ppktdir` | one phenopacket, or a directory; give exactly one | |
| `-o` | prefix of the output files | `score_comparison` |
| `-n` | number of leading diseases | 20 |
| `--draws` | draws for the mean rank change | 2000 |
| `--skip-maxodiff` | compute only the mean rank change | off |
| `-NR` | repetitions of the maxodiff simulation | 80 |
| `-t` | threads for maxodiff | at most 4 |
| `--include-general` | also propose general tests | off |
| `--show-all` | also propose probably performed tests | off |
| `--prior`, `--q`, `--hide-threshold` | see above | 0.5, 0.2, 0.9 |

maxodiff takes much longer than the mean rank change. In one test run, a case took about 2.5 seconds with
`--skip-maxodiff` and about 100 seconds without it.

## Output

Existing output files are replaced.

`<prefix>_tests.tsv` has one row per phenopacket and test, including the tests that are not proposed.

| Column | Meaning |
|---|---|
| `phenopacket_id`, `maxo_id`, `maxo_label` | case and test |
| `maxodiff` | original maxodiff score; `NaN` if not computed |
| `mean_rank_change` | mean number of places a disease moves |
| `mean_findings` | mean number of findings the test reveals |
| `performed_probability` | probability that the test was already performed |
| `probably_performed` | whether that probability reaches the threshold |
| `general` | whether the test is general |
| `supporting_findings` | recorded findings that the test can detect |

`<prefix>_cases.tsv` has one row per phenopacket.

| Column | Meaning |
|---|---|
| `phenopacket_id`, `disease_id` | case and its diagnosis |
| `top_maxodiff` | proposed test with the highest maxodiff score |
| `top_rank_change` | proposed test with the highest mean rank change |
| `probably_performed` | tests judged as already performed, without general tests unless `--include-general` |

For a single phenopacket, the tests judged as already performed are also written to the log, with the findings
that support this.

## First results

One phenopacket per disease (874 cases, HPO release 2026-12-09, MAxO annotations of 2026-12-30), default
settings, mean rank change:

| Most frequent top test | Cases |
|---|---|
| dysmorphology assessment | 409 |
| MRI of the brain | 110 |
| blood chemistry measurement | 44 |
| neurodevelopmental assessment | 31 |
| fundoscopy | 31 |
| lymphocyte morphology measurement | 24 |

In 109 cases at least one test was hidden as probably performed. In 10 cases also scored with maxodiff, both
scores had the same top test in 8.

## Limitations

- Phenopackets rarely record which tests were performed. The rule for hiding tests has not been validated; its
  settings were chosen by looking at how often and what it hides.
- The mean rank change measures how much the ranking moves, not whether the diagnosis improves.
- Findings are treated as independent of each other.
- Both scores depend on the completeness of the frequency annotations and of the MAxO annotations.
