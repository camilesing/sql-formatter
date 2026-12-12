package com.github.vertical_blank.sqlformatter.core;

import com.github.vertical_blank.sqlformatter.core.util.JSLikeList;
import com.github.vertical_blank.sqlformatter.core.util.RegexUtil;
import com.github.vertical_blank.sqlformatter.core.util.Util;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Tokenizer {
  private final Pattern NUMBER_PATTERN;
  private final Pattern OPERATOR_PATTERN;

  private final Pattern BLOCK_COMMENT_PATTERN;
  private final Pattern LINE_COMMENT_PATTERN;

  private final Pattern RESERVED_TOP_LEVEL_PATTERN;
  private final Pattern RESERVED_TOP_LEVEL_NO_INDENT_PATTERN;
  private final Pattern RESERVED_NEWLINE_PATTERN;
  private final Pattern RESERVED_PLAIN_PATTERN;

  private final Pattern WORD_PATTERN;
  private final Pattern STRING_PATTERN;

  private final Pattern OPEN_PAREN_PATTERN;
  private final Pattern CLOSE_PAREN_PATTERN;

  private final Pattern INDEXED_PLACEHOLDER_PATTERN;
  private final Pattern IDENT_NAMED_PLACEHOLDER_PATTERN;
  private final Pattern STRING_NAMED_PLACEHOLDER_PATTERN;

  // MyBatis dynamic SQL (only available when cfg.mybatis is enabled)
  private final Pattern MYBATIS_PLACEHOLDER_PATTERN;
  private final Pattern TAG_PATTERN;
  private final Pattern CDATA_OPEN_PATTERN;
  private final Pattern CDATA_CLOSE_PATTERN;
  private final Pattern MARKUP_COMMENT_PATTERN;
  private final Pattern MARKUP_DECL_PATTERN;
  private final Pattern ENTITY_PATTERN;

  /** True while tokenizing the content of a CDATA section, where tags are plain text. */
  private boolean inCdata;

  // The elements of a MyBatis mapper (mybatis-3-mapper.dtd) including the dynamic SQL ones.
  // "<" only starts a tag when one of these names follows, so that comparisons like "a<b AND c>5"
  // can be written as they are, without escaping "<" as &lt;
  private static final Set<String> MYBATIS_TAGS =
      new HashSet<>(
          Arrays.asList(
              "mapper",
              "cache",
              "cache-ref",
              "parameterMap",
              "parameter",
              "resultMap",
              "constructor",
              "id",
              "idArg",
              "arg",
              "result",
              "association",
              "collection",
              "discriminator",
              "case",
              "select",
              "selectKey",
              "insert",
              "update",
              "delete",
              "sql",
              "include",
              "bind",
              "if",
              "choose",
              "when",
              "otherwise",
              "trim",
              "where",
              "set",
              "foreach",
              "script"));

  /**
   * @param cfg {String[]} cfg.reservedWords Reserved words in SQL {String[]}
   *     cfg.reservedTopLevelWords Words that are set to new line separately {String[]}
   *     cfg.reservedNewlineWords Words that are set to newline {String[]} cfg.stringTypes String
   *     types to enable: "", "", ``, [], N"" {String[]} cfg.openParens Opening parentheses to
   *     enable, like (, [ {String[]} cfg.closeParens Closing parentheses to enable, like ), ]
   *     {String[]} cfg.indexedPlaceholderTypes Prefixes for indexed placeholders, like ? {String[]}
   *     cfg.namedPlaceholderTypes Prefixes for named placeholders, like @ and : {String[]}
   *     cfg.lineCommentTypes Line comments to enable, like # and -- {String[]} cfg.specialWordChars
   *     Special chars that can be found inside of words, like @ and # cfg.mybatis Whether MyBatis
   *     dynamic SQL is supported on top of the dialect: XML tags like &lt;if&gt;, #{} and ${}
   *     placeholders, XML entities and CDATA sections
   */
  public Tokenizer(DialectConfig cfg) {
    this.NUMBER_PATTERN =
        compile(
            "^((-\\s*)?[0-9]+(\\.[0-9]+)?([eE]-?[0-9]+(\\.[0-9]+)?)?|0x[0-9a-fA-F]+|0b[01]+)\\b");
    this.OPERATOR_PATTERN =
        compile(
            RegexUtil.createOperatorRegex(
                new JSLikeList<>(Arrays.asList("<>", "<=", ">=")).with(cfg.operators)));

    this.BLOCK_COMMENT_PATTERN = compile("^(/\\*(?s).*?(?:\\*/|$))");
    // A kind of token without any type, like line comments, is not recognized at all
    this.LINE_COMMENT_PATTERN =
        cfg.lineCommentTypes.isEmpty()
            ? null
            : compile(RegexUtil.createLineCommentRegex(new JSLikeList<>(cfg.lineCommentTypes)));

    this.RESERVED_TOP_LEVEL_PATTERN =
        compile(RegexUtil.createReservedWordRegex(new JSLikeList<>(cfg.reservedTopLevelWords)));
    this.RESERVED_TOP_LEVEL_NO_INDENT_PATTERN =
        compile(
            RegexUtil.createReservedWordRegex(new JSLikeList<>(cfg.reservedTopLevelWordsNoIndent)));
    this.RESERVED_NEWLINE_PATTERN =
        compile(RegexUtil.createReservedWordRegex(new JSLikeList<>(cfg.reservedNewlineWords)));
    this.RESERVED_PLAIN_PATTERN =
        compile(RegexUtil.createReservedWordRegex(new JSLikeList<>(cfg.reservedWords)));

    this.WORD_PATTERN = compile(RegexUtil.createWordRegex(new JSLikeList<>(cfg.specialWordChars)));
    this.STRING_PATTERN =
        cfg.stringTypes.isEmpty()
            ? null
            : compile(RegexUtil.createStringRegex(new JSLikeList<>(cfg.stringTypes)));

    this.OPEN_PAREN_PATTERN =
        cfg.openParens.isEmpty()
            ? null
            : compile(RegexUtil.createParenRegex(new JSLikeList<>(cfg.openParens)));
    this.CLOSE_PAREN_PATTERN =
        cfg.closeParens.isEmpty()
            ? null
            : compile(RegexUtil.createParenRegex(new JSLikeList<>(cfg.closeParens)));

    this.INDEXED_PLACEHOLDER_PATTERN =
        RegexUtil.createPlaceholderRegexPattern(
            new JSLikeList<>(cfg.indexedPlaceholderTypes), "[0-9]*");
    this.IDENT_NAMED_PLACEHOLDER_PATTERN =
        RegexUtil.createPlaceholderRegexPattern(
            new JSLikeList<>(cfg.namedPlaceholderTypes), "[a-zA-Z0-9._$]+");
    this.STRING_NAMED_PLACEHOLDER_PATTERN =
        cfg.stringTypes.isEmpty()
            ? null
            : RegexUtil.createPlaceholderRegexPattern(
                new JSLikeList<>(cfg.namedPlaceholderTypes),
                RegexUtil.createStringPattern(new JSLikeList<>(cfg.stringTypes)));

    if (cfg.mybatis) {
      // #{} and ${} placeholders
      this.MYBATIS_PLACEHOLDER_PATTERN = compile("^([#$]\\{[^}]*\\})");
      // <if test="...">, </if>, <include refid="..."/> ... Attributes must have quoted values
      // (as XML requires) and those values may contain '>'
      this.TAG_PATTERN =
          compile(
              "^<(/?)([A-Za-z_][\\w.:-]*)((?:\\s+[A-Za-z_][\\w.:-]*\\s*=\\s*(?:\\\"[^\\\"]*\\\"|'[^']*'))*)\\s*(/?)>");
      this.CDATA_OPEN_PATTERN = compile("^(<!\\[CDATA\\[)");
      this.CDATA_CLOSE_PATTERN = compile("^(\\]\\]>)");
      // <!-- ... -->
      this.MARKUP_COMMENT_PATTERN = compile("^(<!--(?s).*?(?:-->|$))");
      // <!DOCTYPE ...> and <?xml ...?>
      this.MARKUP_DECL_PATTERN = compile("^(<!DOCTYPE[^>]*>|<\\?(?s).*?\\?>)");
      // &lt; &gt; &amp; &quot; &apos; &#60; &#x3C; (optionally followed by '='), e.g. &lt;=
      this.ENTITY_PATTERN = compile("^((?:&(?:lt|gt|amp|quot|apos|#x[0-9a-fA-F]+|#[0-9]+);=?)+)");
    } else {
      this.MYBATIS_PLACEHOLDER_PATTERN = null;
      this.TAG_PATTERN = null;
      this.CDATA_OPEN_PATTERN = null;
      this.CDATA_CLOSE_PATTERN = null;
      this.MARKUP_COMMENT_PATTERN = null;
      this.MARKUP_DECL_PATTERN = null;
      this.ENTITY_PATTERN = null;
    }
  }

  /**
   * Compiles a pattern matching a token. Tokens are matched at the start of the remaining input and
   * the input is advanced by the length of the match, so a pattern able to match the empty string
   * would make {@link #tokenize(String)} loop forever.
   */
  private static Pattern compile(String regex) {
    Pattern pattern = Pattern.compile(regex);
    if (pattern.matcher("").find()) {
      throw new IllegalArgumentException("Token pattern matches the empty string: " + regex);
    }
    return pattern;
  }

  /**
   * Takes a SQL string and breaks it into tokens. Each token is an object with type and value.
   *
   * @param input input The SQL string
   * @return {Object[]} tokens An array of tokens.
   */
  public JSLikeList<Token> tokenize(String input) {
    List<Token> tokens = new ArrayList<>();
    Token token = null;
    this.inCdata = false;
    int length = input.length();

    // Keep processing the string until it is empty
    int position = 0;
    while (position < length) {
      // grab any preceding whitespace
      int tokenStart = position;
      while (tokenStart < length && Character.isWhitespace(input.charAt(tokenStart))) {
        tokenStart++;
      }
      if (tokenStart == length) {
        break;
      }
      String whitespaceBefore = input.substring(position, tokenStart);

      // Get the next token and the token type
      token = this.getNextToken(new Suffix(input, tokenStart), token);
      // Advance the position
      position = tokenStart + token.value.length();

      tokens.add(token.withWhitespaceBefore(whitespaceBefore));
    }
    return new JSLikeList<>(tokens);
  }

  private Token getNextToken(CharSequence input, Token previousToken) {
    return Util.firstNotnull(
        // Must precede comments: in MySQL "#" starts a line comment, but a #{} placeholder is not
        () -> this.getMybatisPlaceholderToken(input),
        // Must precede comments as well: "<!--" would otherwise be taken for a "--" line comment
        () -> this.getMarkupToken(input),
        () -> this.getCommentToken(input),
        () -> this.getStringToken(input),
        () -> this.getOpenParenToken(input),
        () -> this.getCloseParenToken(input),
        () -> this.getPlaceholderToken(input),
        () -> this.getNumberToken(input),
        () -> this.getReservedWordToken(input, previousToken),
        () -> this.getWordToken(input),
        () -> this.getTagToken(input),
        () -> this.getOperatorToken(input));
  }

  private Token getCommentToken(CharSequence input) {
    return Util.firstNotnull(
        () -> this.getLineCommentToken(input), () -> this.getBlockCommentToken(input));
  }

  private Token getLineCommentToken(CharSequence input) {
    return this.getTokenOnFirstMatch(input, TokenTypes.LINE_COMMENT, this.LINE_COMMENT_PATTERN);
  }

  private Token getBlockCommentToken(CharSequence input) {
    return this.getTokenOnFirstMatch(input, TokenTypes.BLOCK_COMMENT, this.BLOCK_COMMENT_PATTERN);
  }

  private Token getStringToken(CharSequence input) {
    return this.getTokenOnFirstMatch(input, TokenTypes.STRING, this.STRING_PATTERN);
  }

  private Token getOpenParenToken(CharSequence input) {
    return this.getTokenOnFirstMatch(input, TokenTypes.OPEN_PAREN, this.OPEN_PAREN_PATTERN);
  }

  private Token getCloseParenToken(CharSequence input) {
    return this.getTokenOnFirstMatch(input, TokenTypes.CLOSE_PAREN, this.CLOSE_PAREN_PATTERN);
  }

  private Token getPlaceholderToken(CharSequence input) {
    return Util.firstNotnull(
        () -> this.getIdentNamedPlaceholderToken(input),
        () -> this.getStringNamedPlaceholderToken(input),
        () -> this.getIndexedPlaceholderToken(input));
  }

  private Token getIdentNamedPlaceholderToken(CharSequence input) {
    return this.getPlaceholderTokenWithKey(
        input, this.IDENT_NAMED_PLACEHOLDER_PATTERN, v -> v.substring(1));
  }

  private Token getStringNamedPlaceholderToken(CharSequence input) {
    return this.getPlaceholderTokenWithKey(
        input,
        this.STRING_NAMED_PLACEHOLDER_PATTERN,
        v ->
            this.getEscapedPlaceholderKey(
                v.substring(2, v.length() - 1), v.substring(v.length() - 1)));
  }

  private Token getIndexedPlaceholderToken(CharSequence input) {
    return this.getPlaceholderTokenWithKey(
        input, this.INDEXED_PLACEHOLDER_PATTERN, v -> v.substring(1));
  }

  // MyBatis placeholders, the key being the property name:
  // "#{user.name, jdbcType=VARCHAR}" has key "user.name"
  private Token getMybatisPlaceholderToken(CharSequence input) {
    if (this.MYBATIS_PLACEHOLDER_PATTERN == null) {
      return null;
    }
    return this.getPlaceholderTokenWithKey(
        input,
        this.MYBATIS_PLACEHOLDER_PATTERN,
        v -> {
          String content = v.substring(2, v.length() - 1);
          int commaIndex = content.indexOf(',');
          return (commaIndex < 0 ? content : content.substring(0, commaIndex)).trim();
        });
  }

  private Token getTagToken(CharSequence input) {
    if (this.TAG_PATTERN == null || this.inCdata) {
      return null;
    }
    Matcher matcher = this.TAG_PATTERN.matcher(input);
    if (!matcher.find() || !MYBATIS_TAGS.contains(matcher.group(2))) {
      return null;
    }
    TokenTypes type;
    if (!matcher.group(1).isEmpty()) {
      type = TokenTypes.TAG_CLOSE;
    } else if (!matcher.group(4).isEmpty()) {
      type = TokenTypes.TAG_SELF_CLOSE;
    } else {
      type = TokenTypes.TAG_OPEN;
    }
    return new Token(type, matcher.group(0));
  }

  private Token getMarkupToken(CharSequence input) {
    if (this.CDATA_OPEN_PATTERN == null) {
      return null;
    }
    if (this.inCdata) {
      // Inside a CDATA section only its end is markup, everything else is plain SQL
      return this.getCdataCloseToken(input);
    }
    return Util.firstNotnull(
        () -> this.getCdataOpenToken(input),
        () -> this.getMarkupCommentToken(input),
        () -> this.getMarkupDeclToken(input));
  }

  private Token getCdataOpenToken(CharSequence input) {
    Token token = this.getTokenOnFirstMatch(input, TokenTypes.CDATA_OPEN, this.CDATA_OPEN_PATTERN);
    if (token != null) {
      this.inCdata = true;
    }
    return token;
  }

  private Token getCdataCloseToken(CharSequence input) {
    Token token =
        this.getTokenOnFirstMatch(input, TokenTypes.CDATA_CLOSE, this.CDATA_CLOSE_PATTERN);
    if (token != null) {
      this.inCdata = false;
    }
    return token;
  }

  private Token getMarkupCommentToken(CharSequence input) {
    return this.getTokenOnFirstMatch(input, TokenTypes.MARKUP_COMMENT, this.MARKUP_COMMENT_PATTERN);
  }

  private Token getMarkupDeclToken(CharSequence input) {
    return this.getTokenOnFirstMatch(input, TokenTypes.MARKUP_DECL, this.MARKUP_DECL_PATTERN);
  }

  private Token getPlaceholderTokenWithKey(
      CharSequence input, Pattern regex, Function<String, String> parseKey) {
    Token token = this.getTokenOnFirstMatch(input, TokenTypes.PLACEHOLDER, regex);
    if (token != null) {
      return token.withKey(parseKey.apply(token.value));
    }
    return token;
  }

  private String getEscapedPlaceholderKey(String key, String quoteChar) {
    return key.replaceAll(RegexUtil.escapeRegExp("\\") + quoteChar, quoteChar);
  }

  // Decimal, binary, or hex numbers
  private Token getNumberToken(CharSequence input) {
    return this.getTokenOnFirstMatch(input, TokenTypes.NUMBER, this.NUMBER_PATTERN);
  }

  // Punctuation and symbols
  private Token getOperatorToken(CharSequence input) {
    return Util.firstNotnull(
        () -> this.getEntityToken(input),
        () -> this.getTokenOnFirstMatch(input, TokenTypes.OPERATOR, this.OPERATOR_PATTERN));
  }

  // XML entities standing for operators, like "&lt;" for "<"
  private Token getEntityToken(CharSequence input) {
    if (this.ENTITY_PATTERN == null) {
      return null;
    }
    return this.getTokenOnFirstMatch(input, TokenTypes.OPERATOR, this.ENTITY_PATTERN);
  }

  private Token getReservedWordToken(CharSequence input, Token previousToken) {
    // A reserved word cannot be preceded by a "."
    // this makes it so in "mytable.from", "from" is not considered a reserved word
    if (previousToken != null && previousToken.value != null && previousToken.value.equals(".")) {
      return null;
    }
    return Util.firstNotnull(
        () -> this.getToplevelReservedToken(input),
        () -> this.getNewlineReservedToken(input),
        () -> this.getTopLevelReservedTokenNoIndent(input),
        () -> this.getPlainReservedToken(input));
  }

  private Token getToplevelReservedToken(CharSequence input) {
    return this.getTokenOnFirstMatch(
        input, TokenTypes.RESERVED_TOP_LEVEL, this.RESERVED_TOP_LEVEL_PATTERN);
  }

  private Token getNewlineReservedToken(CharSequence input) {
    return this.getTokenOnFirstMatch(
        input, TokenTypes.RESERVED_NEWLINE, this.RESERVED_NEWLINE_PATTERN);
  }

  private Token getTopLevelReservedTokenNoIndent(CharSequence input) {
    return this.getTokenOnFirstMatch(
        input, TokenTypes.RESERVED_TOP_LEVEL_NO_INDENT, this.RESERVED_TOP_LEVEL_NO_INDENT_PATTERN);
  }

  private Token getPlainReservedToken(CharSequence input) {
    return this.getTokenOnFirstMatch(input, TokenTypes.RESERVED, this.RESERVED_PLAIN_PATTERN);
  }

  private Token getWordToken(CharSequence input) {
    return this.getTokenOnFirstMatch(input, TokenTypes.WORD, this.WORD_PATTERN);
  }

  private static String getFirstMatch(CharSequence input, Pattern regex) {
    if (regex == null) {
      return null;
    }

    Matcher matcher = regex.matcher(input);
    if (matcher.find()) {
      return matcher.group(1);
    } else {
      return null;
    }
  }

  private Token getTokenOnFirstMatch(CharSequence input, TokenTypes type, Pattern regex) {
    String firstMatch = getFirstMatch(input, regex);

    if (firstMatch != null) {
      return new Token(type, firstMatch);
    } else {
      return null;
    }
  }

  /**
   * The part of a string from some index on, as passed to the token patterns. It is a view instead
   * of a copy, so that tokenizing does not copy the remaining input again for every token.
   */
  private static final class Suffix implements CharSequence {
    private final String string;
    private final int from;

    Suffix(String string, int from) {
      this.string = string;
      this.from = from;
    }

    @Override
    public int length() {
      return this.string.length() - this.from;
    }

    @Override
    public char charAt(int index) {
      return this.string.charAt(this.from + index);
    }

    @Override
    public CharSequence subSequence(int start, int end) {
      return this.string.substring(this.from + start, this.from + end);
    }

    @Override
    public String toString() {
      return this.string.substring(this.from);
    }
  }
}
