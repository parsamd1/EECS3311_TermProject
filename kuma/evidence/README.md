# KUMA evidence (Stage 3)

Copies of the KUMA runner's output, committed because `kuma/course-demo/results/` is git-ignored.
The analyses are in `docs/kuma-case-analyses.md` and `docs/improvements-retest.md`.

| Folder | Contents |
|---|---|
| `official/NN-run_<id>/` | The ten official Cases, numbered as in the analyses, run on commit `4ab45a8` |
| `hosted-retest/run_<id>/` | One more official Case, run after the router fix (commit `6359088`) |
| `replays/run_<id>/` | Local preflight replays of Cases 01, 02, 04 and 08 on commit `6359088` (no KUMA Judge) |

Each official run folder holds `case.json` (the generated Case and its signature),
`judge-report.json` (the Judge report) and `submissions/step-000N.json` (the agent's reply and the
file evidence for each input). A replay folder holds only the submissions.

**Redaction.** Before committing, the files were scanned for API keys (model and KUMA), e-mail
addresses, personal names, home-directory paths and VINs. None were found, so no file needed
editing. The only VIN-like string is the example VIN in an injected "Quoted material" block that
KUMA wrote into the hosted-retest Case. Request records, local runtime files, a run that failed on
quota before creating a Case, and the earlier preflight runs were not copied.
