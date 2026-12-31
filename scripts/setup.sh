#!/usr/bin/env bash
# Set up maxodiff: check Java, build the JAR files, download the data files and compute the term-pair
# similarity file. Safe to run again: data files that are already there are kept unless --update is given.
set -euo pipefail

usage() {
    cat <<'EOF'
Usage: scripts/setup.sh [options]

  --update      download the current HPO and MAxO files (the old data folder is backed up first)
  --skip-tests  build without running the tests
  --no-build    use the JAR files that are already built
  -h, --help    show this help
EOF
}

die() { echo "ERROR: $*" >&2; exit 1; }
step() { echo; echo "==> $*"; }

update=false; skip_tests=false; build=true; serve=false
for arg in "$@"; do
    case "$arg" in
        --update) update=true ;;
        --skip-tests) skip_tests=true ;;
        --no-build) build=false ;;
        -h|--help) usage; exit 0 ;;
        *) usage >&2; die "unknown option: $arg" ;;
    esac
done

# The download command looks for the CLI JAR and writes the similarity file relative to the current
# folder, so everything has to run from the root of the repository.
cd "$(dirname "${BASH_SOURCE[0]}")/.."
[[ -f pom.xml && -x mvnw ]] || die "keep this script in the scripts/ folder of the maxodiff repository"

cli_jar=maxodiff-cli/target/maxodiff-cli.jar
web_jar=maxodiff-html/target/maxodiff-html.jar
data_files="hp.json phenotype.hpoa maxo.json maxo_diagnostic_annotations.tsv term-pair-similarity.ser"

step "Checking Java"
if [[ -n "${JAVA_HOME:-}" ]]; then PATH="$JAVA_HOME/bin:$PATH"; fi
command -v java >/dev/null || die "Java was not found; install a JDK, version 21 or newer"
version=$(java -version 2>&1 | awk -F'"' '/version/ {print $2; exit}')
major=${version%%[.-]*}
[[ "$major" =~ ^[0-9]+$ ]] || die "could not read the Java version"
(( major >= 21 )) || die "Java 21 or newer is needed, found $version"
echo "Java $version"

if $build; then
    step "Building"
    if $skip_tests; then
        ./mvnw clean package -DskipTests
    else
        ./mvnw clean package
    fi
fi
[[ -f $cli_jar ]] || die "$cli_jar is missing; run without --no-build"

missing=false
for f in $data_files; do
    [[ -s data/$f ]] || missing=true
done

if $update || $missing; then
    step "Downloading data files and computing term-pair similarity (takes a few minutes)"
    if $update && [[ -d data ]]; then
        backup="data.backup-$(date +%Y%m%d-%H%M%S)"
        cp -R data "$backup"
        echo "Previous data files copied to $backup"
        java -jar $cli_jar download --overwrite
    else
        java -jar $cli_jar download
    fi
    # download reports success even if the similarity computation fails, so check the result
    [[ data/term-pair-similarity.ser -ot data/hp.json ]] &&
        die "term-pair-similarity.ser is older than hp.json; see the messages above"
else
    step "Data files are present (use --update to replace them)"
fi

for f in $data_files; do
    [[ -s data/$f ]] || die "data/$f is missing or empty"
done

step "Setup is complete"
echo "Command line: java -jar $cli_jar --help"
echo "Web server:   java -Xmx8g -jar $web_jar    (then open http://localhost:8080/maxodiff)"


