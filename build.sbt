// Standalone reproduction for playframework/anorm#560 (PR #712).
//
// Runs against a real in-memory H2 database (real JDBC NULL, not acolyte) to
// show that reading a present-but-NULL non-nullable column currently throws a
// *misleading* "column not found" error, and that PR #712 changes it to the
// *accurate* UnexpectedNullableFound — while the optional `.?` path still
// yields None either way.
//
// The anorm version is selected by the ANORM_VERSION env var so the same code
// can be run against the released library and against a locally-published build
// of the PR branch. See README.md.

ThisBuild / scalaVersion := "2.13.18"

val anormVersion = sys.env.getOrElse("ANORM_VERSION", "3.0.0")

lazy val repro = (project in file("."))
  .settings(
    name := "anorm-560-repro",
    libraryDependencies ++= Seq(
      // anorm shades scala-arm into its own jar. A locally-published build
      // (`sbt publishLocal`) still lists it as a phantom SNAPSHOT dep in its
      // Ivy descriptor, so exclude it — the classes are already inside the
      // anorm jar. No-op for released versions, whose POM omits scala-arm.
      ("org.playframework.anorm" %% "anorm" % anormVersion)
        .exclude("com.jsuereth", "scala-arm_2.13"),
      "com.h2database" % "h2" % "2.3.232"
    ),
    run / fork                := true,
    run / javaOptions        += s"-Danorm.version=$anormVersion",
    Compile / mainClass       := Some("Main")
  )
