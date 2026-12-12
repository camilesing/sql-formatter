package com.github.vertical_blank.sqlformatter

import com.github.vertical_blank.sqlformatter.core.FormatConfig
import com.github.vertical_blank.sqlformatter.languages.Dialect
import kotlin.test.assertFailsWith
import org.amshove.kluent.shouldBeEqualTo
import org.spekframework.spek2.Spek
import org.spekframework.spek2.style.specification.describe

object MyBatisFormatterTest :
  Spek({
    val formatter = SqlFormatter.of(Dialect.MySql).mybatis()

    describe("MyBatisFormatter") {
      with(formatter) {
        it("keeps short <if> elements on one line and indents <where>") {
          val result =
            format(
              """
              SELECT * FROM users
              <where>
                <if test="name != null">AND name = #{name}</if>
                <if test="email != null">AND email = #{email}</if>
              </where>
              ORDER BY id DESC
              """
                .trimIndent()
            )

          expect(result)
            .toBe(
              """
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
              """
                .trimIndent()
            )
        }

        it("puts longer <foreach> elements on their own lines") {
          val result =
            format(
              """
              SELECT * FROM users WHERE id IN
              <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
              """
                .trimIndent()
            )

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                users
              WHERE
                id IN
                <foreach collection="ids" item="id" open="(" separator="," close=")">
                  #{id}
                </foreach>
              """
                .trimIndent()
            )
        }

        it("formats <set> of UPDATE") {
          val result =
            format(
              """
              UPDATE users
              <set>
                <if test="name != null">name = #{name},</if>
                <if test="email != null">email = #{email}</if>
              </set>
              WHERE id = #{id}
              """
                .trimIndent()
            )

          expect(result)
            .toBe(
              """
              UPDATE
                users
                <set>
                  <if test="name != null">name = #{name},</if>
                  <if test="email != null">email = #{email}</if>
                </set>
              WHERE
                id = #{id}
              """
                .trimIndent()
            )
        }

        it("formats <choose>, <when> and <otherwise>") {
          val result =
            format(
              """
              SELECT * FROM users
              <choose>
                <when test="name != null">name = #{name}</when>
                <otherwise>'anonymous'</otherwise>
              </choose>
              """
                .trimIndent()
            )

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                users
                <choose>
                  <when test="name != null">name = #{name}</when>
                  <otherwise>'anonymous'</otherwise>
                </choose>
              """
                .trimIndent()
            )
        }

        it("formats <trim> containing <if>") {
          val result =
            format(
              """
              SELECT * FROM users
              <trim prefix="WHERE" prefixOverrides="AND |OR ">
                <if test="name != null">AND name = #{name}</if>
              </trim>
              """
                .trimIndent()
            )

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                users
                <trim prefix="WHERE" prefixOverrides="AND |OR ">
                  <if test="name != null">AND name = #{name}</if>
                </trim>
              """
                .trimIndent()
            )
        }

        it("keeps VALUES of a batch insert in parentheses") {
          val result =
            format(
              """
              INSERT INTO users (name, email) VALUES
              <foreach collection="list" item="u" separator=",">
                (#{u.name}, #{u.email})
              </foreach>
              """
                .trimIndent()
            )

          expect(result)
            .toBe(
              """
              INSERT INTO
                users (name, email)
              VALUES
                <foreach collection="list" item="u" separator=",">
                  (#{u.name}, #{u.email})
                </foreach>
              """
                .trimIndent()
            )
        }

        it("places self-closing tags like <bind> and <include> on their own lines") {
          val result =
            format(
              """
              <select id="find" resultType="User">
                <bind name="pattern" value="'%' + name + '%'"/>
                SELECT
                  <include refid="userColumns"/>
                FROM users
                WHERE name LIKE #{pattern}
              </select>
              """
                .trimIndent()
            )

          expect(result)
            .toBe(
              """
              <select id="find" resultType="User">
                <bind name="pattern" value="'%' + name + '%'"/>
                SELECT
                  <include refid="userColumns"/>
                FROM
                  users
                WHERE
                  name LIKE #{pattern}
              </select>
              """
                .trimIndent()
            )
        }

        it("formats <script> of annotation based mappers") {
          val result =
            format(
              "<script>SELECT * FROM users <where><if test='name != null'>AND name = #{name}</if></where></script>"
            )

          expect(result)
            .toBe(
              """
              <script>
                SELECT
                  *
                FROM
                  users
                  <where>
                    <if test='name != null'>AND name = #{name}</if>
                  </where>
              </script>
              """
                .trimIndent()
            )
        }

        it("keeps the content of CASE inside an element in the usual multi-line form") {
          val result = format("SELECT <if test=\"a\">CASE WHEN x THEN 1 ELSE 2 END</if> FROM t")

          expect(result)
            .toBe(
              """
              SELECT
                <if test="a">
                  CASE
                    WHEN x THEN 1
                    ELSE 2
                  END
                </if>
              FROM
                t
              """
                .trimIndent()
            )
        }

        it("breaks an element when it does not fit into maxColumnLength") {
          val result =
            format(
              "SELECT * FROM t WHERE 1 = 1 <if test=\"a\">AND a = #{a}</if>",
              FormatConfig.builder().maxColumnLength(10).build(),
            )

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                t
              WHERE
                1 = 1
                <if test="a">
                  AND a = #{a}
                </if>
              """
                .trimIndent()
            )
        }

        it("keeps #{} and ${'$'}{} placeholders as they are") {
          val result = format("select * from t where a = #{a,jdbcType=VARCHAR} and b = ${'$'}{b}")

          expect(result)
            .toBe(
              """
              select
                *
              from
                t
              where
                a = #{a,jdbcType=VARCHAR}
                and b = ${'$'}{b}
              """
                .trimIndent()
            )
        }

        it("uppercases SQL keywords only") {
          val result =
            format(
              "select * from t where a = #{a,jdbcType=VARCHAR} and b = ${'$'}{b} limit 1",
              FormatConfig.builder().uppercase(true).build(),
            )

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                t
              WHERE
                a = #{a,jdbcType=VARCHAR}
                AND b = ${'$'}{b}
              LIMIT
                1
              """
                .trimIndent()
            )
        }

        it("replaces #{} and ${'$'}{} placeholders with named params") {
          val result =
            format(
              "SELECT * FROM t WHERE a = #{a} AND b = ${'$'}{b}",
              mapOf("a" to "'x'", "b" to "tbl"),
            )

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                t
              WHERE
                a = 'x'
                AND b = tbl
              """
                .trimIndent()
            )
        }

        it("looks keyed placeholders up by name, so indexed params do not replace them") {
          val result = format("SELECT * FROM t WHERE a = ? AND b = #{b}", listOf("'x'", "'y'"))

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                t
              WHERE
                a = 'x'
                AND b = #{b}
              """
                .trimIndent()
            )
        }

        it("keeps a keyed placeholder whose parameter is missing") {
          val result = format("SELECT * FROM t WHERE a = #{a} AND b = #{b}", mapOf("b" to "'y'"))

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                t
              WHERE
                a = #{a}
                AND b = 'y'
              """
                .trimIndent()
            )
        }

        it("does not mistake #{} for a MySQL line comment") {
          val result = format("SELECT a # note\nFROM t -- trailing\nWHERE x = #{x}")

          expect(result)
            .toBe(
              """
              SELECT
                a # note
              FROM
                t -- trailing
              WHERE
                x = #{x}
              """
                .trimIndent()
            )
        }

        it("formats XML entities used as operators") {
          val result = format("SELECT * FROM t WHERE age &gt; 18 AND a &lt;= b AND c &lt;&gt; d")

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                t
              WHERE
                age &gt; 18
                AND a &lt;= b
                AND c &lt;&gt; d
              """
                .trimIndent()
            )
        }

        it("formats < and > written directly as operators") {
          val result = format("SELECT * FROM t WHERE a<b AND c>5 AND create_time<#{end} AND d<e")

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                t
              WHERE
                a < b
                AND c > 5
                AND create_time < #{end}
                AND d < e
              """
                .trimIndent()
            )
        }

        it("keeps < and > written directly inside attribute values") {
          val result = format("SELECT * FROM t WHERE 1 = 1 <if test=\"a < b\">AND a < b</if>")

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                t
              WHERE
                1 = 1
                <if test="a < b">AND a < b</if>
              """
                .trimIndent()
            )
        }

        it("formats the content of CDATA sections") {
          val result = format("SELECT * FROM t WHERE create_time <![CDATA[ <= ]]> #{endTime}")

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                t
              WHERE
                create_time <![CDATA[ <= ]]> #{endTime}
              """
                .trimIndent()
            )
        }

        it("spreads long CDATA sections over several lines") {
          val result =
            format(
              "SELECT * FROM t WHERE <![CDATA[ create_time >= '2020-01-01' AND create_time < '2021-01-01' ]]>"
            )

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                t
              WHERE
                <![CDATA[
                  create_time >= '2020-01-01'
                  AND create_time < '2021-01-01'
                ]]>
              """
                .trimIndent()
            )
        }

        it("keeps a short CDATA section inline when it holds an unpaired parenthesis") {
          val result =
            format("SELECT * FROM t WHERE x = 1 <![CDATA[ ) OR a > 0 ]]> AND d = 3 ORDER BY e")

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                t
              WHERE
                x = 1 <![CDATA[ ) OR a > 0 ]]>
                AND d = 3
              ORDER BY
                e
              """
                .trimIndent()
            )
        }

        it("does not let an unpaired parenthesis inside a CDATA section change what follows") {
          val result =
            format(
              "SELECT * FROM t WHERE x = 1 <![CDATA[ ) AND aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa > 0 ]]> AND f = 3 ORDER BY g"
            )

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                t
              WHERE
                x = 1
                <![CDATA[
                  )
                  AND aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa > 0
                ]]>
                AND f = 3
              ORDER BY
                g
              """
                .trimIndent()
            )
        }

        it("keeps XML comments on a line of their own") {
          val result = format("SELECT a, <!-- name --> b FROM t")

          expect(result)
            .toBe(
              """
              SELECT
                a,
                <!-- name -->
                b
              FROM
                t
              """
                .trimIndent()
            )
        }

        it("does not touch the element when it belongs to an extended operator") {
          val result =
            SqlFormatter.of(Dialect.MySql)
              .mybatis()
              .extend { it.plusOperators("=>") }
              .format("SELECT * FROM t WHERE a => 4 <if test=\"b\">AND b = #{b}</if>")

          expect(result)
            .toBe(
              """
              SELECT
                *
              FROM
                t
              WHERE
                a => 4
                <if test="b">AND b = #{b}</if>
              """
                .trimIndent()
            )
        }

        it("formats a whole mapper file") {
          val result =
            format(
              """
              <?xml version="1.0" encoding="UTF-8"?>
              <!DOCTYPE mapper PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN" "http://mybatis.org/dtd/mybatis-3-mapper.dtd">
              <mapper namespace="com.example.UserMapper">
              <!-- users -->
              <resultMap id="BaseResultMap" type="User"><id column="id" property="id"/><result column="name" property="name"/></resultMap>
              <sql id="cols">id, name</sql>
              <select id="find" resultMap="BaseResultMap">SELECT <include refid="cols"/> FROM users <where><if test="name != null">AND name = #{name}</if></where></select>
              </mapper>
              """
                .trimIndent()
            )

          expect(result)
            .toBe(
              """
              <?xml version="1.0" encoding="UTF-8"?>
              <!DOCTYPE mapper PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN" "http://mybatis.org/dtd/mybatis-3-mapper.dtd">
              <mapper namespace="com.example.UserMapper">
                <!-- users -->
                <resultMap id="BaseResultMap" type="User">
                  <id column="id" property="id"/>
                  <result column="name" property="name"/>
                </resultMap>
                <sql id="cols">id, name</sql>
                <select id="find" resultMap="BaseResultMap">
                  SELECT
                    <include refid="cols"/>
                  FROM
                    users
                    <where>
                      <if test="name != null">AND name = #{name}</if>
                    </where>
                </select>
              </mapper>
              """
                .trimIndent()
            )
        }
      }
    }

    describe("MyBatis with other dialects") {
      it("keeps PostgreSQL named placeholders next to MyBatis placeholders") {
        val result =
          SqlFormatter.of("mybatis:postgresql")
            .format("SELECT * FROM t WHERE a = :a AND b = #{b} AND c = ${'$'}{c}")

        expect(result)
          .toBe(
            """
            SELECT
              *
            FROM
              t
            WHERE
              a = :a
              AND b = #{b}
              AND c = ${'$'}{c}
            """
              .trimIndent()
          )
      }

      it("keeps T-SQL variables and temp tables") {
        val result =
          SqlFormatter.of("mybatis:tsql").format("SELECT * FROM #temp WHERE a = @a AND b = #{b}")

        expect(result)
          .toBe(
            """
            SELECT
              *
            FROM
              #temp
            WHERE
              a = @a
              AND b = #{b}
            """
              .trimIndent()
          )
      }
    }

    describe("MyBatis dialect names") {
      val sql = "SELECT * FROM t WHERE 1 = 1 <if test=\"a\">AND a = #{a}</if>"

      it("resolves \"mybatis\" to MyBatis with Standard SQL") {
        SqlFormatter.of("mybatis").format(sql) shouldBeEqualTo
          SqlFormatter.standard().mybatis().format(sql)
      }

      it("resolves \"mybatis:<dialect>\"") {
        SqlFormatter.of("mybatis:mysql").format(sql) shouldBeEqualTo
          SqlFormatter.of(Dialect.MySql).mybatis().format(sql)
        SqlFormatter.of("MYBATIS-PLSQL").format(sql) shouldBeEqualTo
          SqlFormatter.of(Dialect.PlSql).mybatis().format(sql)
      }

      it("resolves \"<dialect>:mybatis\"") {
        SqlFormatter.of("mysql:mybatis").format(sql) shouldBeEqualTo
          SqlFormatter.of(Dialect.MySql).mybatis().format(sql)
      }

      it("is reachable through SqlFormatter.mybatis") {
        SqlFormatter.mybatis(Dialect.MySql).format(sql) shouldBeEqualTo
          SqlFormatter.of(Dialect.MySql).mybatis().format(sql)
        SqlFormatter.mybatis("mysql").format(sql) shouldBeEqualTo
          SqlFormatter.of(Dialect.MySql).mybatis().format(sql)
      }

      it("differs from the plain dialect") {
        SqlFormatter.of(Dialect.MySql).format(sql) shouldBeEqualTo
          ("SELECT\n" +
            "  *\n" +
            "FROM\n" +
            "  t\n" +
            "WHERE\n" +
            "  1 = 1 < if test = \"a\" >\n" +
            "  AND a = #{a}</if>")
      }

      it("fails for an unknown dialect") {
        assertFailsWith<RuntimeException> { SqlFormatter.of("mybatis:unknown") }
      }
    }
  })
