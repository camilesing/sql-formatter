# sql-formatter

[![Maven Central](https://img.shields.io/maven-central/v/com.github.camilesing/sql-formatter.svg?label=Maven%20Central)](https://search.maven.org/search?q=g:%22com.github.camilesing%22%20AND%20a:%22sql-formatter%22)
![Java CI with Maven](https://github.com/camilesing/sql-formatter/actions/workflows/maven.yml/badge.svg)
[![codecov](https://codecov.io/gh/camilesing/sql-formatter/branch/main/graph/badge.svg)](https://codecov.io/gh/camilesing/sql-formatter)

Java port of great SQL formatter <https://github.com/zeroturnaround/sql-formatter>.

Written with only Java Standard Library, without dependencies.

This does not support:

- Stored procedures.
- Changing of the delimiter type to something else than ;.

## Usage

### Maven

```xml
<dependency>
  <groupId>com.github.camilesing</groupId>
  <artifactId>sql-formatter</artifactId>
  <version>2.0.5</version>
</dependency>
```

### Gradle

```gradle
implementation 'com.github.camilesing:sql-formatter:2.0.5'
```

## Examples

You can easily use `com.github.vertical_blank.sqlformatter.SqlFormatter` :

```java
SqlFormatter.format("SELECT * FROM table1")
```

This will output:

```sql
SELECT
  *
FROM
  table1
```

You can also pass `FormatConfig` object built by builder:

```java
SqlFormatter.format("SELECT * FROM tbl",
  FormatConfig.builder()
    .indent("    ") // Defaults to two spaces
    .uppercase(true) // Defaults to false (not safe to use when SQL dialect has case-sensitive identifiers)
    .linesBetweenQueries(2) // Defaults to 1
    .maxColumnLength(100) // Defaults to 50
    .params(Arrays.asList("a", "b", "c")) // Map or List. See Placeholders replacement.
    .build()
);
```

### Dialect

You can pass dialect `com.github.vertical_blank.sqlformatter.languages.Dialect` or `String` to `SqlFormatter.of` :

```java
SqlFormatter
    .of(Dialect.N1ql)  // Recommended
     //.of("n1ql")      // String can be passed
    .format("SELECT *");
```

SQL formatter supports the following dialects:

- **sql** - [Standard SQL][]
- **mariadb** - [MariaDB][]
- **mysql** - [MySQL][]
- **postgresql** - [PostgreSQL][]
- **db2** - [IBM DB2][]
- **plsql** - [Oracle PL/SQL][]
- **n1ql** - [Couchbase N1QL][]
- **redshift** - [Amazon Redshift][]
- **spark** - [Spark][]
- **tsql** - [SQL Server Transact-SQL][tsql]

Any of them can be combined with MyBatis, see [MyBatis](#mybatis) below.

### MyBatis

SQL of [MyBatis](https://mybatis.org/mybatis-3/dynamic-sql.html) mappers can be formatted on top of any dialect.
The formatter then also understands the dynamic SQL elements (`<if>`, `<where>`, `<set>`, `<trim>`,
`<choose>`, `<when>`, `<otherwise>`, `<foreach>`, `<bind>`, `<include>`, `<script>`, ...), the
`#{}` and `${}` placeholders, XML entities (`&lt;`, `&gt;`, ...) and CDATA sections:

```java
SqlFormatter.of(Dialect.MySql).mybatis().format(sql);
// or
SqlFormatter.of("mybatis:mysql").format(sql);
// or
SqlFormatter.mybatis(Dialect.MySql).format(sql);
```

Pass the SQL of a statement: the content of a `<select>`, `<insert>`, `<update>`, `<delete>` or
`<sql>` element, the element itself, or the `<script>` of an annotation based mapper. A whole mapper
file is accepted as well, its SQL elements get formatted and the other elements are only re-indented.

```java
SqlFormatter.of("mybatis:mysql").format(
    "SELECT * FROM users\n" +
    "<where>\n" +
    "  <if test=\"name != null\">AND name = #{name}</if>\n" +
    "  <if test=\"email != null\">AND email = #{email}</if>\n" +
    "</where>\n" +
    "ORDER BY id DESC");
```

This will output:

```sql
SELECT
  *
FROM
  users
  <where>
    <if test="name != null">AND name = #{name}</if>
    <if test="email != null">AND email = #{email}</if>
  </where>
ORDER BY
  id DESC
```

- An element is kept on a single line when it fits into `maxColumnLength` (50 by default) and contains
  nothing that needs a line of its own (top-level keywords, comments, nested elements). Otherwise the
  tags are placed on their own lines and the SQL in between is indented, exactly like parentheses.
- Tags, including their attributes, are kept as they are. Only the SQL between them is formatted.
- `#{}` and `${}` placeholders are kept as they are, or replaced when params are passed
  (`#{name,jdbcType=VARCHAR}` is looked up by `name`).
- `<` and `>` can be written directly, like in `a<b AND c>5` or `test="a > b"`. `<` only starts an
  element when one of the MyBatis mapper elements follows (`<if>`, `<where>`, `<foreach>`, ...).
  `&lt;`/`&gt;` entities and `<![CDATA[ ... ]]>` sections are supported as well: entities are
  formatted like operators, the SQL inside a CDATA section is formatted too.
- `extend`, `uppercase`, `params`, `indent` ... work as before, e.g.
  `SqlFormatter.of(Dialect.MySql).mybatis().extend(cfg -> cfg.plusOperators("=>"))`.

Available names are `mybatis` (Standard SQL), `mybatis:<dialect>`, `mybatis-<dialect>`,
`<dialect>:mybatis` and `<dialect>-mybatis`, e.g. `mybatis:mysql`.

### Extend formatters

Formatters can be extended as below :

```java
SqlFormatter
    .of(Dialect.MySql)
    .extend(cfg -> cfg.plusOperators("=>"))
    .format("SELECT * FROM table WHERE A => 4")
```

Then it results in:

```sql
SELECT
  *
FROM
  table
WHERE
  A => 4
```

### Placeholders replacement

You can pass `List` or `Map` to `format` :

```java
// Named placeholders
Map<String, String> namedParams = new HashMap<>();
namedParams.put("foo", "'bar'");
SqlFormatter.of(Dialect.TSql).format("SELECT * FROM tbl WHERE foo = @foo", namedParams);

// Indexed placeholders
SqlFormatter.format("SELECT * FROM tbl WHERE foo = ?", Arrays.asList("'bar'"));
```

Both result in:

```sql
SELECT
  *
FROM
  tbl
WHERE
  foo = 'bar'
```

## Build

Building this library requires JDK 17 or later because of the [Spotless](https://github.com/diffplug/spotless) formatting toolchain ([ktfmt](https://github.com/facebook/ktfmt), google-java-format).


[standard sql]: https://en.wikipedia.org/wiki/SQL:2011
[couchbase n1ql]: http://www.couchbase.com/n1ql
[ibm db2]: https://www.ibm.com/analytics/us/en/technology/db2/
[oracle pl/sql]: http://www.oracle.com/technetwork/database/features/plsql/index.html
[amazon redshift]: https://docs.aws.amazon.com/redshift/latest/dg/cm_chap_SQLCommandRef.html
[spark]: https://spark.apache.org/docs/latest/api/sql/index.html
[postgresql]: https://www.postgresql.org/
[mariadb]: https://mariadb.com/
[mysql]: https://www.mysql.com/
[tsql]: https://docs.microsoft.com/en-us/sql/sql-server/