# maxodiff

maxodiff proposes the diagnostic test that is expected to change a differential
diagnosis the most. It uses phenotypic findings (HPO terms) and diagnostic
procedures from the Medical Action Ontology (MAxO).

maxodiff is not intended for prenatal use.


## Example report

The report suggests the next tests and shows the current differential diagnosis.

<img src="docs/img/report-summary.png" width="700" alt="Report summary: three suggested tests, observed findings and the ten leading diseases">

For each test, it shows which findings the test could reveal and how frequent
they are in the leading diseases.

<img src="docs/img/report-findings.png" width="700" alt="Findings that echocardiography could reveal, with their frequencies in candidate diseases">

The example is a case from [Phenopacket Store](https://github.com/monarch-initiative/phenopacket-store):
individual II-3 of family E in [PMID:19836009](https://pubmed.ncbi.nlm.nih.gov/19836009/),
with the published diagnosis Weill-Marchesani syndrome 1 (OMIM:277600).

[Documentation](https://p2gx.github.io/maxodiff/)
