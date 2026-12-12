package com.github.vertical_blank.sqlformatter;

import com.github.vertical_blank.sqlformatter.core.AbstractFormatter;
import com.github.vertical_blank.sqlformatter.core.DialectConfig;
import com.github.vertical_blank.sqlformatter.core.FormatConfig;
import com.github.vertical_blank.sqlformatter.languages.*;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SqlFormatter {
  private SqlFormatter() {}

  /**
   * Formats whitespaces in a query to make it easier to read.
   *
   * @param query sql
   * @param cfg FormatConfig
   * @return Formatted query
   */
  public static String format(String query, FormatConfig cfg) {
    return standard().format(query, cfg);
  }

  public static String format(String query, String indent, List<?> params) {
    return standard().format(query, indent, params);
  }

  public static String format(String query, List<?> params) {
    return standard().format(query, params);
  }

  public static String format(String query, String indent, Map<String, ?> params) {
    return standard().format(query, indent, params);
  }

  public static String format(String query, Map<String, ?> params) {
    return standard().format(query, params);
  }

  public static String format(String query, String indent) {
    return standard().format(query, indent);
  }

  public static String format(String query) {
    return standard().format(query);
  }

  public static Formatter extend(UnaryOperator<DialectConfig> operator) {
    return standard().extend(operator);
  }

  public static Formatter standard() {
    return of(Dialect.StandardSql);
  }

  // "mybatis:mysql" / "mysql:mybatis" ("-" is accepted as separator as well)
  private static final Pattern MYBATIS_DIALECT_NAME =
      Pattern.compile("^(?:mybatis[:-](.+)|(.+)[:-]mybatis)$", Pattern.CASE_INSENSITIVE);

  public static Formatter of(String name) {
    Optional<Dialect> dialect = Dialect.nameOf(name);
    if (dialect.isPresent()) {
      return new Formatter(dialect.get());
    }
    return mybatisOf(name)
        .orElseThrow(() -> new RuntimeException("Unsupported SQL dialect: " + name));
  }

  public static Formatter of(Dialect dialect) {
    return new Formatter(dialect);
  }

  /** MyBatis dynamic SQL on top of Standard SQL. */
  public static Formatter mybatis() {
    return standard().mybatis();
  }

  /** MyBatis dynamic SQL on top of the given dialect. */
  public static Formatter mybatis(Dialect dialect) {
    return of(dialect).mybatis();
  }

  /** MyBatis dynamic SQL on top of the dialect with the given name, like "mysql". */
  public static Formatter mybatis(String dialect) {
    return of(dialect).mybatis();
  }

  // Resolves "mybatis", "mybatis:mysql", "mysql:mybatis" and the like
  private static Optional<Formatter> mybatisOf(String name) {
    if (name == null) {
      return Optional.empty();
    }
    String trimmed = name.trim();
    if (trimmed.equalsIgnoreCase("mybatis")) {
      return Optional.of(standard().mybatis());
    }
    Matcher matcher = MYBATIS_DIALECT_NAME.matcher(trimmed);
    if (matcher.matches()) {
      String dialectName = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
      return Dialect.nameOf(dialectName).map(dialect -> of(dialect).mybatis());
    }
    return Optional.empty();
  }

  public static class Formatter {

    private final Function<FormatConfig, AbstractFormatter> underlying;

    private Formatter(Function<FormatConfig, AbstractFormatter> underlying) {
      this.underlying = underlying;
    }

    private Formatter(Dialect dialect) {
      this(dialect.func);
    }

    public String format(String query, FormatConfig cfg) {
      return this.underlying.apply(cfg).format(query);
    }

    public String format(String query, String indent, List<?> params) {
      return format(query, FormatConfig.builder().indent(indent).params(params).build());
    }

    public String format(String query, List<?> params) {
      return format(query, FormatConfig.builder().params(params).build());
    }

    public String format(String query, String indent, Map<String, ?> params) {
      return format(query, FormatConfig.builder().indent(indent).params(params).build());
    }

    public String format(String query, Map<String, ?> params) {
      return format(query, FormatConfig.builder().params(params).build());
    }

    public String format(String query, String indent) {
      return format(query, FormatConfig.builder().indent(indent).build());
    }

    public String format(String query) {
      return format(query, FormatConfig.builder().build());
    }

    public Formatter extend(UnaryOperator<DialectConfig> operator) {
      return new Formatter(
          cfg ->
              new AbstractFormatter(cfg) {
                @Override
                public DialectConfig dialectConfig() {
                  return operator.apply(Formatter.this.underlying.apply(cfg).dialectConfig());
                }
              });
    }

    /**
     * Returns a formatter for the same dialect that additionally understands MyBatis dynamic SQL:
     * XML elements like {@code <if>}, {@code <where>}, {@code <foreach>}, {@code #{}} and {@code
     * ${}} placeholders, XML entities ({@code &lt;}, {@code &gt;}...) and CDATA sections.
     *
     * @return Formatter
     */
    public Formatter mybatis() {
      return this.extend(DialectConfig::withMybatis);
    }
  }
}
