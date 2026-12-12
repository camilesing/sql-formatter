package com.github.vertical_blank.sqlformatter.core;

import com.github.vertical_blank.sqlformatter.core.util.JSLikeList;
import com.github.vertical_blank.sqlformatter.core.util.Util;
import com.github.vertical_blank.sqlformatter.languages.DialectConfigurator;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public abstract class AbstractFormatter implements DialectConfigurator {
  private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s+");
  private static final Pattern NEWLINE_PATTERN = Pattern.compile("\\n");

  private final FormatConfig cfg;
  private final Indentation indentation;
  private final InlineBlock inlineBlock;
  private final Params params;
  protected Token previousReservedToken;
  private JSLikeList<Token> tokens;
  private int index;

  /** True between the tokens <![CDATA[ and ]]> of a CDATA section. */
  private boolean inCdata;

  /** Whether the current CDATA section is formatted as an inline block. */
  private boolean cdataInline;

  /** Number of inline blocks that do not belong to parentheses inside the current CDATA section. */
  private int cdataOuterDepth;

  /** Number of block levels opened by parentheses inside the current CDATA section. */
  private int cdataBlockLevels;

  /**
   * @param cfg FormatConfig
   */
  public AbstractFormatter(FormatConfig cfg) {
    this.cfg = cfg;
    this.indentation = new Indentation(cfg.indent);
    this.inlineBlock = new InlineBlock(cfg.maxColumnLength);
    this.params = cfg.params;
    this.reset();
  }

  // Clears whatever the previous query left behind, so that an instance can be used again even
  // after a query with unbalanced parentheses or an unterminated CDATA section
  private void reset() {
    this.indentation.resetIndentation();
    this.inlineBlock.clear();
    this.previousReservedToken = null;
    this.index = 0;
    this.inCdata = false;
    this.cdataInline = false;
    this.cdataOuterDepth = 0;
    this.cdataBlockLevels = 0;
  }

  public Tokenizer tokenizer() {
    return new Tokenizer(this.dialectConfig());
  }

  /**
   * Reprocess and modify a token based on parsed context.
   *
   * @param token The token to modify
   * @return token
   */
  protected Token tokenOverride(Token token) {
    // subclasses can override this to modify tokens during formatting
    return token;
  }

  /**
   * Formats whitespaces in a SQL string to make it easier to read.
   *
   * @param query The SQL query string
   * @return formatted query
   */
  public String format(String query) {
    this.reset();
    this.tokens = this.tokenizer().tokenize(query);
    String formattedQuery = this.getFormattedQueryFromTokens();

    return formattedQuery.trim();
  }

  private String getFormattedQueryFromTokens() {
    // The query is built by appending, so that formatting stays linear in the length of the query
    StringBuilder formattedQuery = new StringBuilder();

    int _index = -1;
    for (Token token : this.tokens) {
      this.index = ++_index;

      token = this.tokenOverride(token);

      if (token.type == TokenTypes.LINE_COMMENT) {
        this.formatLineComment(token, formattedQuery);
      } else if (token.type == TokenTypes.BLOCK_COMMENT) {
        this.formatBlockComment(token, formattedQuery);
      } else if (token.type == TokenTypes.RESERVED_TOP_LEVEL) {
        this.formatToplevelReservedWord(token, formattedQuery);
        this.previousReservedToken = token;
      } else if (token.type == TokenTypes.RESERVED_TOP_LEVEL_NO_INDENT) {
        this.formatTopLevelReservedWordNoIndent(token, formattedQuery);
        this.previousReservedToken = token;
      } else if (token.type == TokenTypes.RESERVED_NEWLINE) {
        this.formatNewlineReservedWord(token, formattedQuery);
        this.previousReservedToken = token;
      } else if (token.type == TokenTypes.RESERVED) {
        this.formatWithSpaces(token, formattedQuery);
        this.previousReservedToken = token;
      } else if (token.type == TokenTypes.OPEN_PAREN) {
        this.formatOpeningParentheses(token, formattedQuery);
      } else if (token.type == TokenTypes.CLOSE_PAREN) {
        this.formatClosingParentheses(token, formattedQuery);
      } else if (token.type == TokenTypes.TAG_OPEN) {
        this.formatOpeningTag(token, formattedQuery);
      } else if (token.type == TokenTypes.TAG_CLOSE) {
        this.formatClosingTag(token, formattedQuery);
      } else if (token.type == TokenTypes.TAG_SELF_CLOSE) {
        this.formatSelfClosingTag(token, formattedQuery);
      } else if (token.type == TokenTypes.CDATA_OPEN) {
        this.formatOpeningCdata(token, formattedQuery);
      } else if (token.type == TokenTypes.CDATA_CLOSE) {
        this.formatClosingCdata(token, formattedQuery);
      } else if (token.type == TokenTypes.MARKUP_COMMENT || token.type == TokenTypes.MARKUP_DECL) {
        this.formatMarkup(token, formattedQuery);
      } else if (token.type == TokenTypes.PLACEHOLDER) {
        this.formatPlaceholder(token, formattedQuery);
      } else if (token.value.equals(",")) {
        this.formatComma(token, formattedQuery);
      } else if (token.value.equals(":")) {
        this.formatWithSpaceAfter(token, formattedQuery);
      } else if (token.value.equals(".")) {
        this.formatWithoutSpaces(token, formattedQuery);
      } else if (token.value.equals(";")) {
        this.formatQuerySeparator(token, formattedQuery);
      } else {
        this.formatWithSpaces(token, formattedQuery);
      }
    }

    return formattedQuery.toString();
  }

  private void formatLineComment(Token token, StringBuilder query) {
    this.addNewline(query.append(this.show(token)));
  }

  private void formatBlockComment(Token token, StringBuilder query) {
    this.addNewline(query);
    this.addNewline(query.append(this.indentComment(token.value)));
  }

  private String indentComment(String comment) {
    return NEWLINE_PATTERN
        .matcher(comment)
        .replaceAll(Matcher.quoteReplacement("\n" + this.indentation.getIndent()));
  }

  private void formatTopLevelReservedWordNoIndent(Token token, StringBuilder query) {
    this.indentation.decreaseTopLevel();
    this.addNewline(query);
    query.append(this.equalizeWhitespace(this.show(token)));
    this.addNewline(query);
  }

  private void formatToplevelReservedWord(Token token, StringBuilder query) {
    this.indentation.decreaseTopLevel();

    this.addNewline(query);

    this.indentation.increaseToplevel();

    query.append(this.equalizeWhitespace(this.show(token)));
    this.addNewline(query);
  }

  private void formatNewlineReservedWord(Token token, StringBuilder query) {
    // Inside an inline MyBatis element or CDATA section the condition stays on the same line,
    // e.g. <if test="x">a = 1 OR b = 2</if>
    if (this.inlineBlock.isActive()) {
      this.formatWithSpaces(token, query);
    } else if (Token.isAnd(token) && Token.isBetween(this.tokenLookBehind(2))) {
      this.formatWithSpaces(token, query);
    } else {
      this.addNewline(query);
      query.append(this.equalizeWhitespace(this.show(token))).append(' ');
    }
  }

  // Replace any sequence of whitespace characters with single space
  private String equalizeWhitespace(String string) {
    return WHITESPACE_PATTERN.matcher(string).replaceAll(" ");
  }

  private static final Set<TokenTypes> preserveWhitespaceFor =
      EnumSet.of(
          TokenTypes.OPEN_PAREN,
          TokenTypes.LINE_COMMENT,
          TokenTypes.OPERATOR,
          TokenTypes.RESERVED_NEWLINE,
          TokenTypes.TAG_OPEN,
          TokenTypes.TAG_CLOSE,
          TokenTypes.TAG_SELF_CLOSE,
          TokenTypes.CDATA_CLOSE);

  // Opening parentheses increase the block indent level and start a new line
  private void formatOpeningParentheses(Token token, StringBuilder query) {
    this.formatOpening(token, query);
  }

  // Opening MyBatis tags (<if test="...">) start on a line of their own
  private void formatOpeningTag(Token token, StringBuilder query) {
    this.formatOpening(token, query);
  }

  // <![CDATA[ behaves like an opening parenthesis
  private void formatOpeningCdata(Token token, StringBuilder query) {
    this.formatOpening(token, query);
  }

  // Opening parentheses, MyBatis tags and CDATA sections start an inline block when short enough.
  // Otherwise they increase the block indent level and start a new line.
  // A MyBatis tag always starts on a line of its own, a CDATA section only when it is not inline.
  private void formatOpening(Token token, StringBuilder query) {
    this.inlineBlock.beginIfPossible(this.tokens, this.index);
    boolean inline = this.inlineBlock.isActive();
    boolean tag = token.type == TokenTypes.TAG_OPEN;
    boolean cdata = token.type == TokenTypes.CDATA_OPEN;
    if (cdata) {
      this.inCdata = true;
      this.cdataInline = inline;
      this.cdataOuterDepth = this.inlineBlock.depth();
      this.cdataBlockLevels = 0;
    }

    if (tag || (cdata && !inline)) {
      this.addNewline(query).append(this.show(token));
    } else {
      // Take out the preceding space unless there was whitespace there in the original query
      // or another opening parens or line comment
      if (token.whitespaceBefore.isEmpty()
          && !Optional.ofNullable(this.tokenLookBehind())
              .map(t -> preserveWhitespaceFor.contains(t.type))
              .orElse(false)) {
        Util.trimSpacesEnd(query);
      }
      query.append(this.show(token));
    }

    if (!inline) {
      this.indentation.increaseBlockLevel();
      // A parenthesis inside a CDATA section must not close the block of the section itself,
      // so the blocks it opens are counted separately
      if (!cdata && this.inCdata) {
        this.cdataBlockLevels++;
      }
      if (tag || cdata || !this.cfg.skipWhitespaceNearBlockParentheses) {
        this.addNewline(query);
      }
    } else if (cdata) {
      query.append(' ');
    }
  }

  // Closing parentheses decrease the block indent level
  private void formatClosingParentheses(Token token, StringBuilder query) {
    this.formatClosing(token, query);
  }

  // Closing MyBatis tags (</if>) end the line when the element is not inline
  private void formatClosingTag(Token token, StringBuilder query) {
    this.formatClosing(token, query);
  }

  // ]]> behaves like a closing parenthesis
  private void formatClosingCdata(Token token, StringBuilder query) {
    if (!this.inCdata) {
      // ]]> without <![CDATA[: nothing of its own to close
      this.formatClosing(token, query);
      return;
    }

    this.inCdata = false;
    this.inlineBlock.endCdata();
    if (this.cdataInline) {
      // Keep the spacing of the content, like in <![CDATA[ a < 3 ]]>
      query.append(this.show(token)).append(' ');
      return;
    }
    // The block of the section and the ones an unpaired parenthesis inside it left open
    for (int i = 0; i <= this.cdataBlockLevels; i++) {
      this.indentation.decreaseBlockLevel();
    }
    this.cdataBlockLevels = 0;
    this.addNewline(query).append(this.show(token)).append(' ');
  }

  private void formatClosing(Token token, StringBuilder query) {
    boolean markup = token.type != TokenTypes.CLOSE_PAREN;
    // A parenthesis inside a CDATA section may only close what was opened inside it as well
    boolean parenInsideCdata = token.type == TokenTypes.CLOSE_PAREN && this.inCdata;

    if (this.inlineBlock.isActive()) {
      if (!parenInsideCdata || this.inlineBlock.depth() > this.cdataOuterDepth) {
        this.inlineBlock.end();
        this.formatWithSpaceAfter(token, query);
        return;
      }
    } else if (!parenInsideCdata || this.cdataBlockLevels > 0) {
      this.indentation.decreaseBlockLevel();
      if (parenInsideCdata) {
        this.cdataBlockLevels--;
      }
      if (markup || !this.cfg.skipWhitespaceNearBlockParentheses) {
        this.addNewline(query).append(this.show(token)).append(' ');
      } else {
        this.formatWithoutSpaces(token, query);
      }
      return;
    }
    // An unpaired parenthesis inside a CDATA section is plain text
    this.formatWithSpaces(token, query);
  }

  // Self-closing tags (<include refid="..."/>, <bind .../>) are placed on a line of their own,
  // unless they are part of an inline block
  private void formatSelfClosingTag(Token token, StringBuilder query) {
    if (this.inlineBlock.isActive()) {
      this.formatWithSpaces(token, query);
      return;
    }
    this.addNewline(query).append(this.show(token)).append(' ');
  }

  // XML comments, <?xml ...?> and <!DOCTYPE ...> are kept as they are on a line of their own
  private void formatMarkup(Token token, StringBuilder query) {
    this.addNewline(query);
    this.addNewline(query.append(this.indentComment(this.show(token))));
  }

  // A placeholder whose parameter is missing keeps its original text,
  // so that formatting cannot silently replace it with a null literal
  private void formatPlaceholder(Token token, StringBuilder query) {
    Object value = this.params.get(token);
    query.append(value != null ? value : token.value).append(' ');
  }

  // Commas start a new line (unless within inline parentheses or SQL "LIMIT" clause)
  private void formatComma(Token token, StringBuilder query) {
    trimSeparatingSpace(query);
    query.append(this.show(token)).append(' ');

    if (!this.inlineBlock.isActive() && !Token.isLimit(this.previousReservedToken)) {
      this.addNewline(query);
    }
  }

  private void formatWithSpaceAfter(Token token, StringBuilder query) {
    trimSeparatingSpace(query);
    query.append(this.show(token)).append(' ');
  }

  private void formatWithoutSpaces(Token token, StringBuilder query) {
    trimSeparatingSpace(query);
    query.append(this.show(token));
  }

  private void formatWithSpaces(Token token, StringBuilder query) {
    query.append(this.show(token)).append(' ');
  }

  private void formatQuerySeparator(Token token, StringBuilder query) {
    this.indentation.resetIndentation();
    trimSeparatingSpace(query);
    query.append(this.show(token));
    query.append(Util.repeat("\n", Optional.ofNullable(this.cfg.linesBetweenQueries).orElse(1)));
  }

  // Converts token to string (uppercasing it if needed)
  private String show(Token token) {
    if (this.cfg.uppercase
        && (token.type == TokenTypes.RESERVED
            || token.type == TokenTypes.RESERVED_TOP_LEVEL
            || token.type == TokenTypes.RESERVED_TOP_LEVEL_NO_INDENT
            || token.type == TokenTypes.RESERVED_NEWLINE
            || token.type == TokenTypes.OPEN_PAREN
            || token.type == TokenTypes.CLOSE_PAREN)) {
      return token.value.toUpperCase();
    } else {
      return token.value;
    }
  }

  private StringBuilder addNewline(StringBuilder query) {
    Util.trimSpacesEnd(query);
    int length = query.length();
    if (length == 0 || query.charAt(length - 1) != '\n') {
      query.append('\n');
    }
    return query.append(this.indentation.getIndent());
  }

  // Takes out the space separating the previous token from the next one. When the next token
  // already starts on an indented line, like after a line comment or a top-level keyword, the
  // indentation is kept so that the token does not end up at the beginning of the line.
  private static void trimSeparatingSpace(StringBuilder query) {
    int start = query.length();
    while (start > 0 && (query.charAt(start - 1) == ' ' || query.charAt(start - 1) == '\t')) {
      start--;
    }
    if (start == 0 || query.charAt(start - 1) != '\n') {
      query.setLength(start);
    }
  }

  protected Token tokenLookBehind() {
    return this.tokenLookBehind(1);
  }

  protected Token tokenLookBehind(int n) {
    return this.tokens.get(this.index - n);
  }

  protected Token tokenLookAhead() {
    return this.tokenLookAhead(1);
  }

  protected Token tokenLookAhead(int n) {
    return this.tokens.get(this.index + n);
  }
}
