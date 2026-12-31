# Overview

`maxodiff` intends to support the decision that is commonly encountered in rare-disease diagnostics:
Which diagnostic test should be performed next to provide the greatest amount of information that
could improve the accuracy of the differential diagnosis?

Given a patient's phenotypic features (as [HPO](https://hpo.jax.org/) terms),
maxodiff ranks the candidate diseases and then estimates, for each diagnostic
procedure from the
[Medical Action Ontology (MAxO)](https://www.ebi.ac.uk/ols4/ontologies/maxo),
how much that ranking is expected to change if the procedure is performed.
The procedures are ordered by their [mean rank change](rank_change.md).


Maxodiff is implemented as a Java application that can be run as a stand-alone command line app,
run as an HTML server, or can be accessed from
[Symptom annotation made simple (SAMS)](https://www.genecascade.org/sams-cgi/index.cgi), a database and phenotyping tool.




!!! warning "Not for prenatal use"
    maxodiff is intended for patients who have been born. Do not use it for a fetus: apart from prenatal
    sonography, echocardiography, MRI and a few other procedures, the tests that it proposes cannot be done before
    birth. Tests that can only be done before or at birth are removed when the data are loaded.

## Inputs and Outputs

| Input | Output |
|---|---|
| A [GA4GH phenopacket](background.md#ga4gh-phenopackets) with the patient's observed and excluded HPO terms | A list of MAxO procedures, ordered by their expected effect on the differential diagnosis |
| The number of candidate diseases to compare | For the best procedures, the findings that they could reveal in each disease |

## Ways to run maxodiff

| | Web server | Command line |
|---|---|---|
| Best for | Trying it out on a single patient; integration in other tools such as [SAMS](https://www.genecascade.org/sams-cgi/index.cgi) | Batch analyses, scripting, offline use |
| Output | Results page; JSON with the maxodiff score | HTML and TSV files |
| Documentation | [Server setup](setup-server.md), [Web server output](api.md) | [Setup](setup.md), [Command line app](app.md) |

## Where to go next

- New to the topic? Read the [Background](background.md): differential diagnosis,
  HPO and MAxO.
- Want to run it yourself? Start with [Setup](setup.md).
- Want to understand a results page? See [Reading the report](rank_change.md#reading-the-report).
- Contributing to the code? See the [developer notes](developers.md).

## Feedback

The best place to leave feedback, ask questions, and report bugs is the
[maxodiff issue tracker](https://github.com/monarch-initiative/maxodiff/issues).

