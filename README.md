# anorm #560 / PR #712 — standalone reproduction

A minimal, end-to-end reproduction (a **real in-memory H2 database**, real JDBC
`NULL` — not the acolyte test harness) for
[playframework/anorm#560](https://github.com/playframework/anorm/issues/560)
and the fix in [PR #712](https://github.com/playframework/anorm/pull/712).

It shows that a non-optional read of a column that **exists but is NULL**:

- on released anorm, throws the **misleading** `'... not found, available
  columns: ...'` (`ColumnNotFound`), and
- on the PR #712 branch, throws the **accurate** `UnexpectedNullableFound`,

while the optional `.?` combinator still yields `None` **either way**.

## Requirements

- JDK 11+ (tested on 21)
- sbt

## 1. Reproduce the bug (released anorm 3.0.0 — the default)

```
sbt run
```

Expected output:

- **[A]** throws `AnormException: 'RESULTS.COMPLETED_AVERAGE' not found,
  available columns: RESULTS.COMPLETED_AVERAGE, COMPLETED_AVERAGE` — the #560
  bug (MISLEADING; H2 upper-cases unquoted identifiers).
- **[B]** prints `None` — the optional `.?` path.
- **[C]** prints `42` — a normal read, unaffected.

## 2. Reproduce the fix (PR #712)

Publish the PR branch to your local repository, then point this repro at it
with `ANORM_VERSION`. (This build already excludes anorm's shaded `scala-arm`,
which a local build lists as a phantom SNAPSHOT in its Ivy descriptor, so a
plain `publishLocal` is enough.)

**From an existing anorm checkout** — recommended, since it has the release tags
anorm's dynver-based versioning needs:

```
git fetch origin pull/712/head:pr-712 && git checkout pr-712
sbt publishLocal          # note the version it prints, e.g. 3.0.1-<sha>-SNAPSHOT
```

**Or from a fresh clone of the PR branch** — a fork clone has no upstream tags,
so dynver can't compute a version; pin one explicitly first:

```
git clone --branch fix/560-null-error-message https://github.com/MavenRain/anorm.git
cd anorm
printf 'ThisBuild / version := "3.0.1-pr712-SNAPSHOT"\nThisBuild / dynver := "3.0.1-pr712-SNAPSHOT"\n' > version.sbt
sbt publishLocal
```

Then, back in this repo:

```
ANORM_VERSION=<the version you published> sbt run
```

Expected output:

- **[A]** now throws `AnormException: UnexpectedNullableFound(ColumnName(...))`
  — ACCURATE.
- **[B]** still prints `None` — the optional path is unchanged (the regression
  this PR is careful about).
- **[C]** still prints `42`.

## What each scenario maps to

| Scenario | anorm call | Maps to |
|----------|------------|---------|
| **[A]** | `scalar[Int].single` on NULL | the original #560 report; the *only* behavioural change in PR #712 |
| **[B]** | `int(name).?.single` on NULL | the PR's regression test (`SqlResultSpec`): the `.?` contract (`None`) is preserved |
| **[C]** | `scalar[Int].single` on a value | sanity; unaffected |

The only callers that change behaviour are those pattern-matching `ColumnNotFound`
specifically to detect this NULL case — i.e. code relying on the #560 mislabel.
Generic handling (`fold` / `toEither` / throw) and the optional `.?` path are
unaffected.

## Verified output

Released **anorm 3.0.0** (the bug):

```
[A] scalar[Int].single on a present-but-NULL column:
    threw anorm.AnormException
    message: 'RESULTS.COMPLETED_AVERAGE' not found, available columns: RESULTS.COMPLETED_AVERAGE, COMPLETED_AVERAGE
    => MISLEADING -> reports the column is missing (#560 bug, pre-fix)
[B] int("completed_average").?.single on the same NULL column:
    result: None -> optional path intact
[C] scalar[Int].single on a present, non-NULL column (id=2):
    result: 42
```

**PR #712** (`fix/560-null-error-message`, published locally as
`3.0.1-pr712-SNAPSHOT`):

```
[A] scalar[Int].single on a present-but-NULL column:
    threw anorm.AnormException
    message: UnexpectedNullableFound(ColumnName(RESULTS.COMPLETED_AVERAGE,Some(COMPLETED_AVERAGE)))
    => ACCURATE  -> reports the column is NULL (PR #712 behaviour)
[B] int("completed_average").?.single on the same NULL column:
    result: None -> optional path intact
[C] scalar[Int].single on a present, non-NULL column (id=2):
    result: 42
```
