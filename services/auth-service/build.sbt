name := """authservice"""
organization := "com.example"

version := "1.0-SNAPSHOT"

lazy val root = (project in file(".")).enablePlugins(PlayJava)

scalaVersion := "2.13.18"

libraryDependencies ++= Seq(
  guice,
  javaJdbc,
  "com.auth0" % "java-jwt" % "4.4.0",
  "com.microsoft.sqlserver" % "mssql-jdbc" % "12.4.2.jre11",
  "org.mindrot" % "jbcrypt" % "0.4"
)