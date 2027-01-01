# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.1.0] - 2027-01-01

### Added

- MyBatis dynamic SQL formatting on top of every dialect. New entry points
  `SqlFormatter.mybatis(dialect)`, `SqlFormatter.of(dialect).mybatis()` and
  `SqlFormatter.of("mybatis:mysql")` (also accepted: `mybatis-<dialect>`,
  `<dialect>:mybatis`, `<dialect>-mybatis`) understand the dynamic SQL elements
  (`<if>`, `<where>`, `<set>`, `<trim>`, `<choose>`, `<when>`, `<otherwise>`,
  `<foreach>`, `<bind>`, `<include>`, `<script>`, ...), the `#{}` and `${}`
  placeholders, XML entities (`&lt;`, `&gt;`, ...) and CDATA sections. `<` and `>`
  can be written directly, whole mapper files are accepted, and the existing
  `extend`, `uppercase`, `params`, `indent` options work as before.

### Changed

- Relicensed under the MIT + No Capture License (MITNC-1.1), replacing MIT.
- Zero-copy tokenizer and StringBuilder-based output: formatting runs in linear
  time, and an 800 KB statement now formats in ~0.25 s instead of ~43 s.
- Build and CI run on JDK 21 (required by google-java-format 2.x); the library
  itself still targets Java 8.
- Artifacts are published through the Sonatype Central Portal instead of OSSRH.

### Fixed

- Placeholders with no matching parameter (`@foo`, `:foo`, `#{foo}`, `?`) keep
  their original text instead of being replaced by the literal `null`, so
  formatting can no longer silently change SQL semantics.
- DB2 `!<` is tokenized as a single operator.
- Parentheses inside CDATA sections no longer break formatting.
- The formatter no longer hangs on empty dialect configurations.
- Formatter state is reset on every call, so reused formatter instances cannot
  leak tokens across invocations.
- Indentation after comments is correct.

### Removed

- The outdated demo.

### Internal

- 54 new tests, JaCoCo 0.8.16, codecov-action v7.1.1 (pinned SHA), and removal
  of a skipped Redshift DISTKEY/SORTKEY test case.

[2.1.0]: https://github.com/camilesing/sql-formatter/compare/02eb025...v2.1.0
