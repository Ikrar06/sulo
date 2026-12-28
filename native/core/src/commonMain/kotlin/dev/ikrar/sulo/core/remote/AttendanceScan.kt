package dev.ikrar.sulo.core.remote

/** The scanner's switch. Off unless the config says true: missing, odd or never read is off. */
public fun isAttendanceScanAllowed(config: RemoteConfig): Boolean =
    config.enabled && config.mobile.child("attendanceScan").switch("enabled", default = false)

/** The maintainer can send everyone to SIKOLA's own pages instead. */
public fun areMaterialsAllowed(config: RemoteConfig): Boolean = config.mobile.child("materials").switch("enabled", default = true)
