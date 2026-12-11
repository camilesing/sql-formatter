package com.github.vertical_blank.sqlformatter.core;

import com.github.vertical_blank.sqlformatter.core.util.JSLikeList;

/**
 * Bookkeeper for inline blocks.
 *
 * <p>Inline blocks are parenthized expressions that are shorter than maxColumnLength. These blocks
 * are formatted on a single line, unlike longer parenthized expressions where open-parenthesis
 * causes newline and increase of indentation.
 *
 * <p>MyBatis elements like {@code <if test="x">AND x = 1</if>} and CDATA sections are treated the
 * same way: they stay on a single line when short and simple enough.
 */
class InlineBlock {

  private int level;
  private final int maxColumnLength;

  InlineBlock(int maxColumnLength) {
    this.maxColumnLength = maxColumnLength;
    this.level = 0;
  }

  /**
   * Begins inline block when lookahead through upcoming tokens determines that the block would be
   * smaller than INLINE_MAX_LENGTH.
   *
   * @param tokens Array of all tokens
   * @param index Current token position
   */
  void beginIfPossible(JSLikeList<Token> tokens, int index) {
    if (this.level == 0 && this.isInlineBlock(tokens, index)) {
      this.level = 1;
    } else if (this.level > 0) {
      this.level++;
    } else {
      this.level = 0;
    }
  }

  /** Finishes current inline block. There might be several nested ones. */
  public void end() {
    this.level--;
  }

  /**
   * True when inside an inline block
   *
   * @return {Boolean}
   */
  boolean isActive() {
    return this.level > 0;
  }

  // Check if this should be an inline parentheses block
  // Examples are "NOW()", "COUNT(*)", "int(10)", key(`somecolumn`), DECIMAL(7,2),
  // or a short MyBatis element like <if test="x">AND x = 1</if>
  private boolean isInlineBlock(JSLikeList<Token> tokens, int index) {
    int length = 0;
    int level = 0;
    // Parentheses (and CASE ... END) keep the classic rules. MyBatis tags and CDATA sections
    // additionally allow reserved words that normally cause a newline, because e.g.
    // <if test="x">AND x = 1</if> reads better on a single line than spread over three lines.
    boolean parenBlock = tokens.get(index).type == TokenTypes.OPEN_PAREN;

    for (int i = index; i < tokens.size(); i++) {
      Token token = tokens.get(i);
      length += token.value.length();

      // Overran max length
      if (length > maxColumnLength) {
        return false;
      }

      if (isOpeningToken(token)) {
        level++;
      } else if (isClosingToken(token)) {
        level--;
        if (level == 0) {
          return true;
        }
      }

      // The opening token itself is never forbidden
      if (i > index && this.isForbiddenToken(token, parenBlock)) {
        return false;
      }
    }
    return false;
  }

  private static boolean isOpeningToken(Token token) {
    return token.type == TokenTypes.OPEN_PAREN
        || token.type == TokenTypes.TAG_OPEN
        || token.type == TokenTypes.CDATA_OPEN;
  }

  private static boolean isClosingToken(Token token) {
    return token.type == TokenTypes.CLOSE_PAREN
        || token.type == TokenTypes.TAG_CLOSE
        || token.type == TokenTypes.CDATA_CLOSE;
  }

  private static boolean isMarkupToken(Token token) {
    switch (token.type) {
      case TAG_OPEN:
      case TAG_CLOSE:
      case TAG_SELF_CLOSE:
      case CDATA_OPEN:
      case CDATA_CLOSE:
      case MARKUP_COMMENT:
      case MARKUP_DECL:
        return true;
      default:
        return false;
    }
  }

  // Reserved words that cause newlines, comments and semicolons
  // are not allowed inside inline parentheses block
  private boolean isForbiddenToken(Token token, boolean parenBlock) {
    if (token.type == TokenTypes.RESERVED_TOP_LEVEL
        || token.type == TokenTypes.BLOCK_COMMENT
        //                originally `TokenTypes.LINE_COMMENT` but this symbol is not defined
        //                token.type == TokenTypes.LINE_COMMENT ||
        || token.value.equals(";")) {
      return true;
    }
    if (parenBlock) {
      // Markup inside parentheses is formatted with newlines, like any other complex content
      return token.type == TokenTypes.RESERVED_NEWLINE || isMarkupToken(token);
    }
    // Inside a MyBatis element or CDATA section: nothing that needs a line of its own,
    // and no nested element (which would make the result hard to read).
    // Word parentheses like CASE are never inline, exactly as in plain SQL.
    return token.type == TokenTypes.RESERVED_TOP_LEVEL_NO_INDENT
        || token.type == TokenTypes.LINE_COMMENT
        || token.type == TokenTypes.MARKUP_COMMENT
        || token.type == TokenTypes.MARKUP_DECL
        || token.type == TokenTypes.TAG_OPEN
        || token.type == TokenTypes.CDATA_OPEN
        || (isOpeningToken(token) && token.value.length() > 1);
  }
}
