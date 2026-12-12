package com.github.vertical_blank.sqlformatter

import kotlin.test.assertFailsWith
import org.spekframework.spek2.Spek
import org.spekframework.spek2.style.specification.describe

object ModifiedFormatterTest :
  Spek({
    describe("ModifiedFormatter") {
      it("With fat arrow operator") {
        {
          val result =
            SqlFormatter.standard()
              .extend { it.plusOperators("=>") }
              .format("SELECT * FROM TABLE WHERE A => 4")
          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                TABLE
              WHERE
                A => 4
              """
                .trimIndent()
            )
        }
      }

      it("With := operator") {
        val result =
          SqlFormatter.standard()
            .extend { it.plusOperators(":=") }
            .format("SELECT * FROM TABLE WHERE A := 4")
        expect(result)
          .toBe(
            """
            SELECT
              *
            FROM
              TABLE
            WHERE
              A := 4
            """
              .trimIndent()
          )
      }

      it("With empty line comment types") {
        val result =
          SqlFormatter.standard()
            .extend { it.withLineCommentTypes(emptyList()) }
            .format("SELECT a -- x\nFROM t")

        expect(result)
          .toBe(
            """
            SELECT
              a - - x
            FROM
              t
            """
              .trimIndent()
          )
      }

      it("With empty string types") {
        val result =
          SqlFormatter.standard()
            .extend { it.withStringTypes(emptyList()) }
            .format("SELECT 'a b' FROM t")

        expect(result)
          .toBe(
            """
            SELECT
              ' a b '
            FROM
              t
            """
              .trimIndent()
          )
      }

      it("With empty parenthesis types") {
        val result =
          SqlFormatter.standard()
            .extend { it.withOpenParens(emptyList()).withCloseParens(emptyList()) }
            .format("SELECT count(a) FROM t")

        expect(result)
          .toBe(
            """
            SELECT
              count ( a )
            FROM
              t
            """
              .trimIndent()
          )
      }

      it("With an unknown string type") {
        assertFailsWith<IllegalArgumentException> {
          SqlFormatter.standard().extend { it.plusStringTypes("bogus") }.format("SELECT 'a'")
        }
      }
    }
  })
