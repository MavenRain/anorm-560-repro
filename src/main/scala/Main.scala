import java.sql.{Connection, DriverManager}

import anorm._
import anorm.SqlParser._

/**
 * Reproduces playframework/anorm#560 against a real H2 database.
 *
 * Scenario [A] mirrors the original report (simondean): a non-optional read
 *   (`scalar[Int].single`) of a column that EXISTS in the result set but
 *   contains NULL. This is the only behaviour PR #712 changes.
 * Scenario [B] is the PR's regression check (`int(name).?.single`): the
 *   optional combinator must still yield `None`, before and after the fix.
 * Scenario [C] is a sanity read of a present, non-NULL value.
 */
object Main {
  def main(args: Array[String]): Unit = {
    val version = sys.props.getOrElse("anorm.version", "(unknown)")
    println(s"== anorm #560 / PR #712 reproduction ==")
    println(s"anorm under test: $version   (H2 in-memory, real JDBC)\n")

    Class.forName("org.h2.Driver")
    implicit val c: Connection =
      DriverManager.getConnection("jdbc:h2:mem:repro560;DB_CLOSE_DELAY=-1")

    // A column that EXISTS but holds NULL for id=1, and a real value for id=2.
    SQL"CREATE TABLE results (id INT NOT NULL, completed_average INT)".execute()
    SQL"INSERT INTO results (id, completed_average) VALUES (1, NULL)".executeUpdate()
    SQL"INSERT INTO results (id, completed_average) VALUES (2, 42)".executeUpdate()

    // ---- [A] non-optional read of the present-but-NULL column (the #560 bug)
    println("[A] scalar[Int].single on a present-but-NULL column:")
    try {
      val v = SQL"SELECT completed_average FROM results WHERE id = 1".as(scalar[Int].single)
      println(s"    unexpectedly succeeded with: $v")
    } catch {
      case e: Throwable =>
        val msg        = Option(e.getMessage).getOrElse("")
        val misleading = msg.contains("not found, available columns")
        val accurate   = msg.contains("UnexpectedNullableFound")
        val verdict =
          if (accurate) "ACCURATE  -> reports the column is NULL (PR #712 behaviour)"
          else if (misleading) "MISLEADING -> reports the column is missing (#560 bug, pre-fix)"
          else "OTHER"
        println(s"    threw ${e.getClass.getName}")
        println(s"    message: $msg")
        println(s"    => $verdict")
    }

    // ---- [B] optional `.?` read of the same column (must be None either way)
    println("\n[B] int(\"completed_average\").?.single on the same NULL column:")
    val b = SQL"SELECT completed_average FROM results WHERE id = 1".as(int("completed_average").?.single)
    val bVerdict = if (b.isEmpty) "None -> optional path intact" else s"$b -> REGRESSION (expected None)"
    println(s"    result: $bVerdict")

    // ---- [C] sanity: a present, non-NULL value still reads fine
    println("\n[C] scalar[Int].single on a present, non-NULL column (id=2):")
    val cc = SQL"SELECT completed_average FROM results WHERE id = 2".as(scalar[Int].single)
    println(s"    result: $cc")

    println()
  }
}
