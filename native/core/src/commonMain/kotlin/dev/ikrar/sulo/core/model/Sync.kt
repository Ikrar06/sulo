package dev.ikrar.sulo.core.model

public enum class SyncTrigger(public val source: RequestSource) {
    BACKGROUND(RequestSource.BACKGROUND),
    STARTUP(RequestSource.STARTUP),
    IDLE(RequestSource.IDLE),
    MANUAL(RequestSource.MANUAL),
    ONBOARDING(RequestSource.ONBOARDING),
    SESSKEY(RequestSource.SESSKEY),
    RELOGIN(RequestSource.RELOGIN),
    WATCH(RequestSource.WATCH),
    POPUP(RequestSource.POPUP),
}
