package nl.sajansen.obsscenetimer

import nl.sajansen.obsscenetimer.config.Config

fun resetConfig() {
    Config.obsHost = "localhost"
    Config.obsPort = 4455
    Config.sceneProperties.tScenes.clear()
    Config.groupNames.names.clear()
    Config.groupColors.colors.clear()
    Config.groupCount = -1
    Config.remoteSyncClientEnabled = false
    Config.mainWindowsIsMaximized = false
    Config.mainWindowAlwaysOnTop = false
    Config.remoteSyncServerEnabled = false
    Config.autoCalculateSceneLimitsBySources = true
    Config.liveMediaSyncEnabled = true
    Config.largeMinLimitForLimitApproaching = 60
    Config.smallMinLimitForLimitApproaching = 20
    Config.smallTimeDifferenceForLimitApproaching = 10
    Config.timerFlashForRemainingTimeLessThan = 10
    Config.timerCountUpFontSize = 80
    Config.timerCountDownFontSize = 100
}