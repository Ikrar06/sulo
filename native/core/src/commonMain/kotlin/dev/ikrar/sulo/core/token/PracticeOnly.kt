package dev.ikrar.sulo.core.token

/** Only for the practice server on the home network: tests, and an app built to try things out. Never in a release. */
@RequiresOptIn(level = RequiresOptIn.Level.ERROR)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.CONSTRUCTOR)
public annotation class PracticeOnly
