# AGENTS.md

Simple SQL formatter without dependencies — a Java port of [zeroturnaround/sql-formatter](https://github.com/zeroturnaround/sql-formatter) with per-dialect support (MySQL, PostgreSQL, T-SQL, PL/SQL, DB2, …) and MyBatis dynamic SQL. Published to Maven Central as `com.github.camilesing:sql-formatter`.

## Setup commands

No install step: Maven resolves plugins and test dependencies on first run. Needs JDK 21+ (google-java-format 2.x in the Spotless toolchain requires it; CI uses JDK 21) — the library itself targets Java 8.

- Build (CI command): `mvn -B package` — format check, tests, JaCoCo coverage, then the jar plus sources and javadoc jars
- Test:   `mvn test`
- Format: `mvn spotless:apply` (fix) / `mvn spotless:check` (verify)

## Project layout

Single Maven module. The Java package is `com.github.vertical_blank.sqlformatter` while the Maven coordinates are `com.github.camilesing:sql-formatter`; the package is the library's public API, so do not rename it.

- `src/main/java/com/github/vertical_blank/sqlformatter/SqlFormatter.java` — public API: static `format`, `of`, `standard`, `mybatis`, `extend`, and the nested `Formatter` interface
- `src/main/java/com/github/vertical_blank/sqlformatter/core/` — engine: `Tokenizer`, `Token`, `TokenTypes`, `AbstractFormatter`, `DialectConfig`, `FormatConfig`; `core/util/` holds JS-semantics helpers (`JSLikeList`, `RegexUtil`, `Util`)
- `src/main/java/com/github/vertical_blank/sqlformatter/languages/` — `Dialect` enum plus one `XFormatter.java` per dialect (mostly reserved-word and operator lists), `StringLiteral`, `DialectConfigurator`
- `src/test/java/` — `SqlFormatterTest.java` (JUnit 5) and `Benchmark.java` (JMH)
- `src/test/kotlin/` — most of the tests: Spek 2 specs, the shared `BehavesLike*.kt` suites and `features/*.kt`
- `.github/workflows/maven.yml` — CI: `mvn -B package` on JDK 21, then a Codecov upload

## Code style

- Main code must stay Java 8 compatible (`maven-compiler-plugin` source/target 1.8) even though the build runs on JDK 21+: no `var`, records, or newer JDK APIs.
- Java is formatted with google-java-format (Google style: 2-space indent, 100 columns) and Kotlin test sources with ktfmt, both through Spotless. `spotless:check` is bound to the `compile` phase, so unformatted code fails every `mvn test` / `mvn package` — run `mvn spotless:apply` before committing.
- Public API carries Javadoc in English; the javadoc jar is built on `package`.

## Testing instructions

- Unit tests: `mvn test` — JUnit 5 (`SqlFormatterTest`) plus Spek 2 specs written in Kotlin, run through the JUnit Platform. There are no E2E tests.
- One spec: `mvn test -Dtest=StandardSqlFormatterTest` (simple class name, i.e. the Kotlin `object` name such as `MySqlFormatterTest`).
- Specs compose shared suites instead of inheriting them: each `XFormatterTest.kt` pulls in `behavesLikeSqlFormatter(formatter)` (from `BehavesLikeSqlFormatter.kt`, run for every dialect), the shared suite in `BehavesLikeMariaDbFormatter.kt`, and `supportsCase(formatter)`, `supportsJoin(formatter)`, … from `features/`. Dialect-specific cases go in that dialect's spec; behavior shared by several dialects goes in the matching shared suite.
- Assert with `expect(actual).toBe(expected)` (`TestUtil.kt`, Kluent underneath); write expected SQL as a `"""…""".trimIndent()` block showing the real 2-space-indented output.
- New dialect = an enum constant in `languages/Dialect.java` + `XFormatter.java` + `XFormatterTest.kt`.
- Coverage: JaCoCo report in `target/site/jacoco/`, uploaded to Codecov by CI.
- `Benchmark.java` (JMH) has a `main()` but is not run by `mvn test`, and the build has no wired-up way to run it.

## PR & commit conventions

- Default branch is `main`; CI runs `mvn -B package` on JDK 21 for pushes to `main` and PRs targeting it.
- Commit messages: Conventional Commits, lowercase, no scope — `feat:`, `fix:`, `build:`, `test:`, `ci:`, `chore:` (inferred from `git log`; there is no CONTRIBUTING.md).
- Open the PR with `gh pr create` once CI is green.
- The version is duplicated in `pom.xml` and in the README usage snippets — keep them in sync.

## Security

- Never commit secrets or credentials. `target/` and IDE files are git-ignored.
- Releases are published through the Sonatype Central Portal (`central-publishing-maven-plugin`, server id `central`) and GPG-signed with `-DperformRelease=true`; those credentials stay in `~/.m2/settings.xml`, never in the repo.
- Keep the artifact dependency-free: every entry in `<dependencies>` is test-scoped, and the README promises a library built on the Java standard library alone.
