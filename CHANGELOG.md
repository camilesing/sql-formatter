# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.1.0] - 2027-01-01

### Added

- MyBatis dynamic SQL formatting on top of every dialect: `SqlFormatter.mybatis(dialect)`
  or `SqlFormatter.of("mybatis:mysql")` understand the dynamic SQL elements, the
  `#{}`/`${}` placeholders, XML entities and CDATA sections; `<`/`>` can be written
  directly and whole mapper files are accepted.

### Changed

- Relicensed under the MIT + No Capture License (MITNC-1.1), replacing MIT.
- Zero-copy tokenizer and StringBuilder output: linear-time formatting, an 800 KB
  statement formats in ~0.25 s instead of ~43 s.
- Build/CI on JDK 21 (the library still targets Java 8); artifacts published via the
  Sonatype Central Portal instead of OSSRH.

### Fixed

- Placeholders with no matching parameter (`@foo`, `:foo`, `#{foo}`, `?`) keep their
  text instead of being replaced by the literal `null`.
- DB2 `!<` tokenized as one operator; parens inside CDATA no longer break formatting.
- No more hangs on empty dialect configurations; formatter state is reset per call;
  indentation after comments is correct.

### Removed

- The outdated demo.

### Internal

- 54 new tests, JaCoCo 0.8.16, codecov-action v7.1.1 (pinned SHA).

[2.1.0]: https://github.com/camilesing/sql-formatter/compare/02eb025...v2.1.0
