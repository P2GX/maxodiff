# How tests are scored

maxodiff asks which diagnostic test is likely to change the differential
diagnosis the most. It scores each test by its **mean rank change**: the average
number of places that a candidate disease moves after the test. This is the
default on the command line and the web page. The older
[maxodiff score](understanding.md) is still available.

## The steps

### 1. Rank the diseases

The [Phenomizer](https://pubmed.ncbi.nlm.nih.gov/19800049/) algorithm ranks the diseases by the patient's observed findings. The most
likely diseases, 20 by default, are the candidates.

### 2. Collect the tests

Each test is a term of the [Medical Action Ontology](https://pubmed.ncbi.nlm.nih.gov/37503136/) (MAxO) that is annotated with
the HPO findings it can detect.

### 3. Simulate each test

Only findings are considered that the test can detect, that at least one
candidate disease has, and that are neither observed nor excluded in the patient.
The test is simulated 2000 times:

1. **Draw the true disease** from the candidates, with probability proportional
   to 1/rank. With 20 candidates, the first is drawn about 28% of the time, the
   second 14% and the last 1.4%.
2. **Draw what the test finds.** Each finding is found with the frequency that it
   has in the true disease, according to the HPO annotations (HPOA).
3. **Rank the candidates again** with the findings that were found added to the
   observed findings.
4. **Count the places** that each disease moved.

The mean rank change is the number of places moved, averaged over the diseases
and the 2000 simulations.

### 4. Sort the tests

The tests are sorted by mean rank change, highest first.

## An example

The numbers in this example are made up. There are three candidates, A, B and C,
in this order, and a test that can detect one finding, seizure.

In one simulation, disease B is drawn as the true disease. B has seizures in 80%
of patients. The second draw decides that the seizure is found. With the seizure
added, B moves above A:

| Disease | Rank before | Rank after | Places moved |
|---|---|---|---|
| A | 1 | 2 | 1 |
| B | 2 | 1 | 1 |
| C | 3 | 3 | 0 |

The diseases moved 2/3 of a place on average. In another simulation, the seizure
is not found, and the diseases move 0 places. The mean rank change of the test is
the average over all simulations.

## Interpreting the mean rank change

The clinical findings of a patient often do not identify the disease. The same
findings can fit several diagnoses: fever and cough, for instance, may be caused
by pneumonia or by a common cold. If the findings were enough to identify the
disease, no further test would be needed.

This also limits how the algorithm can be validated. We tested it with cases from
the [Phenopacket Store](https://pubmed.ncbi.nlm.nih.gov/39394689/), which have a
recorded diagnosis. The diagnosis does not tell us which test should be done
next, because the HPO terms of a case often fit other diseases too. There is
therefore no gold standard for the proposed test.

Instead, each simulation assumes that one of the candidates (the 20 most likely
diseases by default) is the true disease, drawing higher ranked candidates more
often, and asks how the ranking would change. A high mean rank change means that
the test is expected to reorder the differential diagnosis, and so to help
distinguish between the candidates. Whether the change is in the right direction
is known only after the test.

Tests that can detect many findings tend to score higher.

## Tests that are not proposed

### Prenatal tests

maxodiff is not intended for prenatal use. Tests that can only be done before or
at birth are removed when the data are loaded. A few very broad MAxO terms are
removed too.

### Tests recorded in the phenopacket

Procedures that the phenopacket lists as performed are not scored.

### General tests

Some terms stand for many different examinations, so they cover many findings.
By default, these tests are not proposed, but you can ask for them with
`--include-general` on the command line, or with the checkbox **Also general
tests** on the web page:

| Test | Also its subterms? |
|---|---|
| medical professional evaluation (MAXO:0000483) | yes |
| clinical assessment (MAXO:0000487) | no |
| physical examination (MAXO:0000527) | no |
| orthopedic surgeon evaluation (MAXO:0000478) | no |
| radiograph imaging procedure (MAXO:0000595) | no |

Specific radiographs, such as hand radiography, are proposed. So is
dysmorphology assessment, which is often not done early in the workup.

### Tests probably performed already

A test is not proposed if the recorded findings suggest that it was already done:

- Recorded findings that the test can detect, observed or excluded, count in
  favour.
- Findings that the leading diseases predict but that are not recorded count
  against.
- A finding that many tests can detect says less about any one of them.

The result is a probability, starting at 0.5. The test is left out if it is 0.9
or more. A test without any recorded finding is never left out. To propose these tests
anyway, use `--show-all` on the command line, or the checkbox **Also tests that
were probably performed already** on the web page.

## Reading the report

The report opens with the three tests with the highest mean rank change. Click
a test to see the findings that it could reveal.

It then shows the patient's observed and excluded HPO terms and the current
differential diagnosis, which is the Phenomizer ranking of the observed terms.
The first 10 diseases are shown and the others can be unfolded.

The command line writes the report as an HTML file, together with a table of the
tests (TSV).

### Proposed tests

This table lists the tests, highest mean rank change first. Tests that are not
expected to change the ranking are not listed. The first 20 are shown, and the
others can be unfolded.

| Column | Meaning |
|---|---|
| Test | The MAxO term. For the first 10, it links to the details below. |
| Mean rank change | The score, with a bar relative to the highest score. |
| Expected findings | The number of findings that the test reveals on average over the simulations. |
| Already recorded | Observed or excluded findings of the patient that the test can detect. |

### Findings by disease

Each of the first 10 tests has a table of its own. The first three are open;
click a heading to open the others.

- The **rows** are findings that the test could reveal and that are not yet
  recorded. Up to 12 are shown, those most expected in the leading candidates
  first.
- The **columns** are candidate diseases that have at least one of these
  findings, numbered by their current rank. The names are listed below the
  table. Up to 10 are shown.
- Each **cell** is the frequency of the finding in the disease. A darker cell
  means a higher frequency. An empty cell means that the disease is not annotated
  with the finding.

A test is most useful for telling diseases apart if the columns differ: a finding
that is frequent in one candidate and missing in another.

### Left out: probably performed already

This table lists the tests that were not proposed because they were probably
performed, with the probability and the recorded findings behind it. Check it: if
a test has in fact not been done, propose it with the "show all" option.

## Limitations

- Findings are drawn independently, although real findings often occur together.
- A finding that is not found does not count against any disease. The ranking
  uses only observed findings.
- The score depends on how complete the frequencies and the MAxO annotations are.
- The random numbers start from a fixed seed, so the same input gives the same
  result.