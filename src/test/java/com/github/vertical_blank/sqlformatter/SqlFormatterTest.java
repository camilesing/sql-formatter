package com.github.vertical_blank.sqlformatter;

import static org.junit.jupiter.api.Assertions.*;

import com.github.vertical_blank.sqlformatter.core.AbstractFormatter;
import com.github.vertical_blank.sqlformatter.core.DialectConfig;
import com.github.vertical_blank.sqlformatter.core.FormatConfig;
import com.github.vertical_blank.sqlformatter.languages.Dialect;
import com.github.vertical_blank.sqlformatter.languages.MySqlFormatter;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

public class SqlFormatterTest {

  @Test
  public void simple() {
    String format =
        SqlFormatter.format(
            "SELECT foo, bar, CASE baz WHEN 'one' THEN 1 WHEN 'two' THEN 2 ELSE 3 END FROM table");
    assertEquals(
        format,
        "SELECT\n"
            + "  foo,\n"
            + "  bar,\n"
            + "  CASE\n"
            + "    baz\n"
            + "    WHEN 'one' THEN 1\n"
            + "    WHEN 'two' THEN 2\n"
            + "    ELSE 3\n"
            + "  END\n"
            + "FROM\n"
            + "  table");
  }

  @Test
  public void withIndent() {
    String format =
        SqlFormatter.format(
            "SELECT foo, bar, CASE baz WHEN 'one' THEN 1 WHEN 'two' THEN 2 ELSE 3 END FROM table",
            "    ");
    assertEquals(
        format,
        "SELECT\n"
            + "    foo,\n"
            + "    bar,\n"
            + "    CASE\n"
            + "        baz\n"
            + "        WHEN 'one' THEN 1\n"
            + "        WHEN 'two' THEN 2\n"
            + "        ELSE 3\n"
            + "    END\n"
            + "FROM\n"
            + "    table");
  }

  @Test
  public void withNamedParams() {
    Map<String, String> namedParams = new HashMap<>();
    namedParams.put("foo", "'bar'");

    String format =
        SqlFormatter.of(Dialect.TSql).format("SELECT * FROM tbl WHERE foo = @foo", namedParams);
    assertEquals(format, "SELECT\n" + "  *\n" + "FROM\n" + "  tbl\n" + "WHERE\n" + "  foo = 'bar'");
  }

  @Test
  public void withFatArrow() {
    String format =
        SqlFormatter.extend(config -> config.plusOperators("=>"))
            .format("SELECT * FROM tbl WHERE foo => '123'");
    assertEquals(
        format, "SELECT\n" + "  *\n" + "FROM\n" + "  tbl\n" + "WHERE\n" + "  foo => '123'");
  }

  @Test
  public void mybatisWithDialect() {
    String format =
        SqlFormatter.of(Dialect.MySql)
            .mybatis()
            .format("SELECT * FROM t WHERE 1 = 1 <if test=\"a\">AND a = #{a}</if>");
    assertEquals(
        format,
        "SELECT\n"
            + "  *\n"
            + "FROM\n"
            + "  t\n"
            + "WHERE\n"
            + "  1 = 1\n"
            + "  <if test=\"a\">AND a = #{a}</if>");
  }

  @Test
  public void mybatisDialectName() {
    String format =
        SqlFormatter.of("mybatis:mysql").format("SELECT * FROM t WHERE a = #{a} AND b = ${b}");
    assertEquals(
        format,
        "SELECT\n" + "  *\n" + "FROM\n" + "  t\n" + "WHERE\n" + "  a = #{a}\n" + "  AND b = ${b}");
  }

  @Test
  public void withIndexedParams() {
    String format = SqlFormatter.format("SELECT * FROM tbl WHERE foo = ?", Arrays.asList("'bar'"));
    assertEquals(format, "SELECT\n" + "  *\n" + "FROM\n" + "  tbl\n" + "WHERE\n" + "  foo = 'bar'");
  }

  @Test
  public void withLambdasParams() {
    String format =
        SqlFormatter.of(Dialect.SparkSql)
            .format("SELECT aggregate(array(1, 2, 3), 0, (acc, x) -> acc + x, acc -> acc * 10);");
    assertEquals(
        format,
        "SELECT\n" + "  aggregate(array(1, 2, 3), 0, (acc, x) -> acc + x, acc -> acc * 10);");
  }

  @Test
  public void withReusedFormatterInstance() {
    AbstractFormatter reused =
        new AbstractFormatter(FormatConfig.builder().build()) {
          @Override
          public DialectConfig dialectConfig() {
            return new MySqlFormatter(FormatConfig.builder().build()).dialectConfig().withMybatis();
          }
        };

    // An unclosed parenthesis and an unterminated CDATA section must not leak into later queries
    reused.format("SELECT a <![CDATA[ (b");
    reused.format("SELECT (c");

    assertEquals(
        SqlFormatter.of("mybatis:mysql").format("SELECT (c, d"), reused.format("SELECT (c, d"));
  }

  @Test
  public void withNullIndent() {
    assertEquals(
        SqlFormatter.format("SELECT a, b FROM t", "  "),
        SqlFormatter.format("SELECT a, b FROM t", (String) null));
  }

  @Test
  public void withNullParams() {
    assertEquals(
        SqlFormatter.format("SELECT a, ? FROM t"),
        SqlFormatter.format("SELECT a, ? FROM t", (List<?>) null));
    assertEquals(
        SqlFormatter.format("SELECT a, ? FROM t"),
        SqlFormatter.format("SELECT a, ? FROM t", (Map<String, ?>) null));
  }
}
