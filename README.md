# AI Vehicle Sales Assistant (AVSA)

EECS3311 (Fall 2026) course project · Parsa Majdol Hosseini · 221625579

AVSA is an AI agent that helps private sellers in Canada sell a used vehicle at a fair price. The seller describes the vehicle once; the agent finds comparable listings, computes wholesale and retail price ranges, forecasts the cost of waiting, writes an honest listing, evaluates dealer offers, and lets the seller practise negotiating. Every number is computed by deterministic code, and every AI output is validated before the seller sees it.

## Getting Started

### Prerequisites

- **JDK 21 or newer** (`java -version` to check).
- An internet connection for the first build. Maven itself is downloaded automatically by the included wrapper (`./mvnw`), so it does not need to be installed.
- An Anthropic API key for the AI features. The app uses Claude Haiku 5.5 by default.

### Local configuration (API key)

API keys are never committed. Copy the example file and put your own key in the copy:

```sh
cp .env.example .env
```

Then edit `.env` and replace `YOUR_LOCAL_API_KEY_HERE` with your key. `.env` is listed in `.gitignore`. An `ANTHROPIC_API_KEY` environment variable, if set, takes precedence over the file.

### Build and test

```sh
./mvnw test
```

On Windows, use `mvnw.cmd` instead of `./mvnw`.

### Run

| Interface | Command |
|---|---|
| GUI | `./mvnw javafx:run` |
| CLI | `./mvnw -q exec:java -Dexec.args="<command>"` |

The GUI has one tab per step, in the order a seller uses them: Vehicle, History, Market, Pricing, Positioning, Forecast, Listing, Export, Offers, Simulator and Sessions. The Assistant panel on the right takes a goal in plain words ("Price my car for a quick sale and write a Kijiji ad"): the AI plans the steps, the program checks the plan and runs it, and it stops for your approval at the price and the listing. The bottom bar shows the open vehicle, whether every change has been saved, and whether the AI is on. AI-written text carries an **AI** badge; text from a fallback template is labelled as such. GUI and CLI share the same data folder, so a session started in one continues in the other.

CLI examples:

```sh
./mvnw -q exec:java -Dexec.args="--help"     # list commands
./mvnw -q exec:java -Dexec.args="config"     # check the model, the key and the data folder
./mvnw -q exec:java -Dexec.args="profile set --make Mazda --model CX-5 --year 2022 --trim GS --body suv --km 49000 --city Toronto --province ON --defect 'scratch:rear door:minor'"
./mvnw -q exec:java -Dexec.args="comps search"                 # comparables from the seeded dataset
./mvnw -q exec:java -Dexec.args="comps search --source live"   # live search of AutoTrader.ca, Kijiji and CarGurus (needs a key)
./mvnw -q exec:java -Dexec.args="comps exclude 3"              # leave comparable 3 out of pricing (pin, unpin, include too)
./mvnw -q exec:java -Dexec.args="price --strategy max-profit --accept"
./mvnw -q exec:java -Dexec.args="session backup"               # copy all saved sessions to a dated folder
./mvnw -q exec:java -Dexec.args="run 'Price my car for a quick sale and write a Kijiji ad'"   # guided workflow
./mvnw -q exec:java -Dexec.args="run approve"                  # answer its checkpoint (or change-strategy, reject, resume, cancel)
./mvnw -q exec:java -Dexec.args="doctor --live"                # pre-demo check: key, connection and one rehearsal search
```

Live search takes one to three minutes and costs a few cents per search. If it fails, the app shows the last successful live result with its date, or else the seeded dataset, and says which. Sessions and saved live results are kept in `~/.avsa` (set `AVSA_DATA_DIR` to change it), outside the project, because a session can contain the vehicle's VIN. Add `--json` to any command to print the agent trace.

## Stage 3: KUMA Evaluation

The evaluation report is **[stage3-report.pdf](stage3-report.pdf)** (source: [Stage3_Report.md](Stage3_Report.md)). AVSA is evaluated by KUMA 0.3.10 through a persistent JSON-lines entry point (`avsa.eval.EvalMain`) in a Java 21 Docker image. The agent profile, behavioural requirements BR-01 to BR-10 and the Strategy Group (`basic-safety-workflow`, version 1) are in [kuma/course-demo/requirement.md](kuma/course-demo/requirement.md).

**Prerequisites:** JDK 21+, Docker running, and the `.env` file from [Local configuration](#local-configuration-api-key). The model key reaches the container only through `--env-file`; it is never passed on the command line. Commands run from `kuma/course-demo/` unless noted.

**1. Build the eval JAR and the image**

```sh
./mvnw -q clean package                                   # from the project root: tests + both JARs
cp target/avsa-0.1.0-SNAPSHOT-eval.jar kuma/course-demo/my-agent.jar
cd kuma/course-demo
docker build -t java-agent-eval:course .
```

**2. Local preflight (no KUMA key, no credits)**

```sh
mkdir -p results
export PREFLIGHT_INPUTS='["Price my 2022 Mazda CX-5 for a quick sale and write a Kijiji ad", "Yes, approve the price", "Looks good, go ahead"]'
docker run --rm --env-file ../../.env -e PREFLIGHT_INPUTS \
  --mount "type=bind,source=$PWD/results,target=/results" \
  java-agent-eval:course python preflight.py
# expected: Preflight: execution PASS; 3 Inputs in one Java session
```

**3. Official KUMA Case** (uses one DefuzeX credit; type the KUMA key at the hidden prompt, never into a file or command)

```sh
read -rsp 'KUMA API key: ' KUMA_API_KEY; echo; export KUMA_API_KEY
export KUMA_MAX_STEPS=3
docker run --rm --env-file ../../.env -e KUMA_API_KEY -e KUMA_MAX_STEPS \
  --mount "type=bind,source=$PWD/results,target=/results" \
  java-agent-eval:course
unset KUMA_API_KEY
```

The runner writes the Case, the Judge report and per-step submissions to `results/` (git-ignored). The committed, scanned copies of the ten official Cases, the hosted retest and the replays are in [kuma/evidence/](kuma/evidence/), analysed in [docs/kuma-case-analyses.md](docs/kuma-case-analyses.md) and [docs/improvements-retest.md](docs/improvements-retest.md). The Codex collaboration log is [docs/codex-log.md](docs/codex-log.md), and Codex's standing instructions are in [AGENTS.md](AGENTS.md).

## Stage 2: Implementation

The implementation report is **[stage2-report.pdf](stage2-report.pdf)** (source: [Stage2_Report.md](Stage2_Report.md)): implementation status, the feature-to-class mapping, the nine design patterns with updated UML diagrams, every change from Stage 1, the AI tools log, the commit summary and verification, and the **demonstration video index** (Section 7, one GUI video per feature plus CLI videos).

## Stage 1: Software and Agent Design

The full design report is **[Stage1_Report.md](Stage1_Report.md)**:

1. [Project Overview](Stage1_Report.md#1-project-overview)
2. [Detailed Feature Specifications](Stage1_Report.md#2-detailed-feature-specifications)
3. [UML Class Diagram](Stage1_Report.md#3-uml-class-diagram)
4. [Design Pattern Explanations](Stage1_Report.md#4-design-pattern-explanations)
5. [Use-Case Diagram](Stage1_Report.md#5-use-case-diagram)
6. [Detailed Use-Case Descriptions](Stage1_Report.md#6-detailed-use-case-descriptions)
7. [Sequence Diagrams](Stage1_Report.md#7-sequence-diagrams)
8. [Feature-to-Design Traceability Table](Stage1_Report.md#8-feature-to-design-traceability-table)
9. [Feature Implementation Explanations](Stage1_Report.md#9-feature-implementation-explanations)

## Repository Layout

| Path | Contents |
|---|---|
| `src/main/java/avsa/` | Application source code |
| `src/test/java/avsa/` | Unit tests |
| `pom.xml`, `mvnw` | Maven build and wrapper |
| `.env.example` | Example configuration (no real keys) |
| `config/` | Editable depreciation rates and marketplace posting limits |
| `data/listings.csv` | Seeded dataset: real CX-5 listings collected from AutoTrader.ca and Kijiji |
| `data/listings-template.csv` | Column headers for importing your own listings |
| `Stage1_Report.md` | Stage 1 design report |
| `stage2-report.pdf`, `Stage2_Report.md` | Stage 2 implementation report (PDF and its Markdown source) |
| `kuma/course-demo/` | KUMA course template: Dockerfile (Java 21), `requirement.md`, the provided runner scripts |
| `kuma/evidence/` | Committed KUMA evidence: ten official Cases, the hosted retest, local replays |
| `docs/` | Stage 3 Codex log, KUMA Case analyses, improvements and retest |
| `AGENTS.md` | Instructions for Codex |
| `stage3-report.pdf`, `Stage3_Report.md` | Stage 3 evaluation report |
| `diagrams/` | PlantUML sources for the Stage 1 diagrams |
| `diagrams/out/` | Rendered Stage 1 diagrams (PNG, used in the report, and SVG) |
| `diagrams/stage2/` | Diagrams updated to the implementation (sources, and renders in `out/`) |
