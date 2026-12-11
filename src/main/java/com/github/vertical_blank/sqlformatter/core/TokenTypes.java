package com.github.vertical_blank.sqlformatter.core;

/** Constants for token types */
public enum TokenTypes {
  WORD,
  STRING,
  RESERVED,
  RESERVED_TOP_LEVEL,
  RESERVED_TOP_LEVEL_NO_INDENT,
  RESERVED_NEWLINE,
  OPERATOR,
  OPEN_PAREN,
  CLOSE_PAREN,
  LINE_COMMENT,
  BLOCK_COMMENT,
  NUMBER,
  PLACEHOLDER,
  /** Opening tag of a MyBatis dynamic SQL element, like {@code <if test="...">} */
  TAG_OPEN,
  /** Closing tag of a MyBatis dynamic SQL element, like {@code </if>} */
  TAG_CLOSE,
  /** Self-closing tag, like {@code <include refid="..."/>} or {@code <bind .../>} */
  TAG_SELF_CLOSE,
  /** Start of a CDATA section: {@code <![CDATA[} */
  CDATA_OPEN,
  /** End of a CDATA section: {@code ]]>} */
  CDATA_CLOSE,
  /** XML comment, like {@code <!-- ... -->} */
  MARKUP_COMMENT,
  /** XML declaration-like markup kept as is: {@code <?xml ...?>} or {@code <!DOCTYPE ...>} */
  MARKUP_DECL;
}
