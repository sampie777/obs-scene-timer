# OBS Scene Timer

_Friendly basic application to keep track of time during your live streams_

_Author: Samuel-Anton Jansen_

![Screenshot](img/screenshot1_v2.2.0.png)

_Screenshot with 3 minutes and 19 seconds left on the countdown_

Use cases:

* Playing a media file in OBS but not sure when it ends? This timer will keep track of time!
* Need a timer that starts directly when you switch scenes? This timer will start immediately!
* Want to limit scene durations to a specific time? This timer will help you keep track of time!


## OBS Scene Timer application setup

1. **Download and install** the native package for your OS (`.dmg` for macOS, `.exe`/`.msi` for Windows, `.deb` for Linux) from [Downloads](https://github.com/sampie777/obs-scene-timer/releases). Native installers bundle their own Java runtime, so you don't need to install Java separately. *(Running or building from source requires Java 21+.)*
1. Make sure your OBS websocket is discoverable by the computer you will run this application on. If it's the same computer, no worries.
1. **Launch OBS Scene Timer** using the installed application (or via `./gradlew run` when running from source).
1. **Edit the settings** if needed via `Application -> Settings` (`CTRL + ALT + S`) or by editing the _obs-scene-timer.properties_ file. This file is created on first launch (hover over the bottom-left status bar to see its exact path). Don't edit the file while the application is running, as changes may be overwritten. Some settings require an application restart.

> OBS 28+ uses a new websocket protocol incompatible with older versions of OBS Scene Timer (< 2.0.0).
> If you're using an older version of OBS (< v28), you have to manually install [obs-websocket](https://github.com/obsproject/obs-websocket/releases) (v4.x.x) next to OBS. You also should use an OBS Scene Timer version **below** 2.x.x (e.g. v1.7.1). 

## How it works

1. The **application will connect** on start up with an (already) running OBS websocket server, as specified in the properties.
1. All available OBS **scenes will be loaded**, and the time limit for each scene can be adjusted. If you are running OBS on the same computer as this application, the application will try to automatically set the maximum time limit for each scene with a video file(s) as source. Note that it might not be able to do this magic for all video sources.
1. When the current **scene changes, the timer will reset** and start counting again from 0 seconds. You can also reset the timer to 0 by clicking the reset button. Also, the list of scenes will be reloaded.
1. When a time limit greater than 0 is set for the current scene, a **countdown** will also be displayed including a track/progress bar.
1. When the **countdown approaches the time limit**, the screen will turn yellow/orange.
1. When the **countdown has reached 0**, the screen will turn red, and the countdown will continue to count the elapsed time since the time limit has passed (negative number).

Note that time limits are set in seconds. Time limits can be set using the `hh:mm:ss` or `mm:ss` notation. If just an amount of seconds inserted, it will be automatically converted to the `(h):mm:ss` format. For example, inserting 62 will be converted to 1:02. Arrow keys can also be used to increase/decrease time limits.

More info: https://obsproject.com/forum/resources/obs-scene-timer.920/

#### Reset time limit input

If you've adjusted the time limit for a scene for which the time limit was already automatically calculated, your changes will override the automatic calculations. To reset the time limit for the scene (so time limits will be automatically calculated), click the reset button next to the input or enter the value `-1` as time limit. The input will then automatically calculate its default value. 

#### Reloading scenes
If you've added a new media source, please use `Application -> Reload scenes` (`CTRL + ALT + R`) to reload the new changes.

##### Valid media sources

This plugin only calculates source lengths for the following OBS sources:

- Media Source
- VLC Video Source

### Features

#### Web client

When the Remote Sync server is enabled, OBS Scene Timer serves the built-in web client directly at `http://localhost:4050` (or `http://<server-host>:<remoteSyncServerPort>`). You can also open it via `Tools -> Remote sync -> Open web overlay`, or download the standalone HTML file at [Downloads](https://github.com/sampie777/obs-scene-timer/releases).

This client can be opened in any modern web browser, used as an **OBS Browser source** (for display in multiview or as a transparent stream overlay), or opened as a **custom OBS panel** (Views / Docks / Custom Browser Docks...).

##### Configuration

Configuring this client can be done by modifying the source code, or by passing query parameters. The latter are arguments passed inside the URL. The following parameters are available:

- `address` sets the address for the websocket to connect to (the address of the master OBS Scene Timer). When served over HTTP, it defaults to the current host; otherwise it defaults to `ws://localhost:4050`.
- `scale` scales the text in percentage. Default is `100`, normal scale.
- `alignment` specifies how the two clocks must be aligned: `horizontal` or `vertical` (default). Note that if the page size gets too small, the clocks will auto realign themselves to fit in the page.
- `transparent` enables transparent background mode (`true`/`false`, default `false`) for OBS Browser Sources, with high-contrast warning colors and auto-hiding connection status once connected.
- `scene` shows or hides the current scene name display (`true`/`false`, default `true`).
- `progress` shows or hides the progress bar for timed scenes (`true`/`false`, default `true`).

The first parameter starts with `?` and the next parameters are stitched together with `&`.

For example:
- `http://localhost:4050/?transparent=true&scale=75` loads the built-in overlay with a transparent background for an OBS Browser Source.
- `http://localhost:4050/?scale=50` connects to the serving host and scales the text to `50`%.
- `http://localhost:4050/?alignment=horizontal&scale=50` displays the clocks next to each other at `50`% scale.
- `file:///path/to/file/obs-scene-timer-client-v0.2.html?address=ws://localhost:4050&scale=150` connects a local HTML file to `localhost:4050` and scales the text to `150`%.

Setting options by query parameter (URL) overrules the values set in script.

I found that using a scale of 40% works perfectly fine for using the client as OBS dock, and 100% (and 1080 x 1920 px) for a OBS Browser source.

Make sure "Remote Sync server" is running in OBS Scene Timer! See below.

#### Network Scanner

When using OBS Scene Timer on another computer as OBS projector itself, it can be quite a struggle to figure out the correct IP address of the OBS projector computer. Head to the menu `Tools -> Network Scanner` (`CTRL + ALT + W`) to let OBS Scene Timer scan for any possible OBS projector hosts on your local network. This scanning is done by querying the default OBS websocket port 4455 on all `192.168.*.*` IP addresses available on your local network(s) (as well as `localhost`).

The default timeout used for the scanning progress is 200 ms. This value can be increased in the Network Scanner window if no OBS websockets are detected. Users of slow local networks may need to increase this value. 

#### Remote sync

You can run multiple instances of OBS Scene Timer on different computers in a master/slave configuration. To set this up, you need to run 1 instance of OBS Scene Timer as the server. All the other instances should be running as client. In the properties (`remoteSyncServerHost` and `remoteSyncServerPort`), you can configure the host address and port of the server instance. The default port is `4050`.

To run an instance as server or client, in the menu go to `Tools -> Remote sync` and start/stop the server or client.

The clients will purely rely on the information they get from the server. The server will send all clients a message when the timer changes (every second) or when switching scenes. This message includes the elapsed time, remaining time, current scene, and even tell if the client must show the time limit approaching/exceeded warnings. 
Due to network delays, the clients may be slightly lagging behind. 

When a client instance is started while previously connected to OBS itself, that connection will be closed.

##### API

###### Connection

A client can connect to the Remote Sync websocket connection on `ws://<remoteSyncServerHost>:<remoteSyncServerPort>/`, for example: `ws://localhost:4050/`. 

###### Messages

Messages are sent in JSON format. Currently, only one type of message is sent: 

**TimerMessage**

| Field | Type | Description |
| --- | --- | --- | 
| `sceneName` | string | Name of the current active scene. |
| `elapsedTime` | string | Formatted timestamp of the elapsed time of the current active scene. |
| `elapsedTimeRaw` | long | Number of elapsed seconds of the current active scene. |
| `timerState` | TimerState | The current state of the timer. See #TimerState for more info. |
| `isTimed` | boolean | True if the current active scene has a configured time limit. |
| `remainingTime` | string | Formatted timestamp of the remaining time (if applicable) of the current active scene. |
| `remainingTimeRaw` | long | Number of remaining seconds (if applicable) of the current active scene. |
| `maximumTime` | long | Total number of seconds of the scene, a.k.a. scene time limit. |
| `timestamp` | datetime | Timestamp of when this message was sent. |
| `messageType` | string | Specifies the type of the message sent. |

Example message: 

```json
{
  "sceneName": "Scene 1",
  "elapsedTime": "00:00:10",
  "elapsedTimeRaw": 10,
  "timerState": "NEUTRAL",
  "isTimed": true,
  "remainingTime": "00:00:20",
  "remainingTimeRaw": 20,
  "maximumTime": 30,
  "timestamp": "2020-06-04T16:49:58.670Z",
  "messageType": "TimerMessage"
}
```

**TimerState**

TimerState is an enum with any of the following values:

| Value | Description |
| --- | --- |
| NEUTRAL | Timer is just minding it's own business. |
| APPROACHING | Timer is approaching the configured time limit. (Approaching rules are specified in the settings.) |
| EXCEEDED | Timer has exceeded the configured time limit. |

#### Grouping

Scenes can be grouped together. The result of this is that the timer doesn't reset when the new scene from a scene change is in the same group as the previous scene. This may be useful in scenarios where you want the timer to continue counting when switching between multiple camera-angle-scenes, for example.

Scenes can be grouped in numerous groups using the Group Settings window under `Tools -> Group settings` (`CTRL + ALT + G`). Add a scene to a group by checking the checkbox in the desired group column and on the same row as the desired scene. (Assigning only one scene to a group is useless.)

Scenes which are assigned to a group, will appear in _Italic_ font (in the list). Also, when hovering above their label, a tool tip text will be shown containing the groups the scene is assigned to.

#### Themes

An application theme can be set in `Application -> Settings`. Both `Dark` (`DarkTheme`, default) and `Light` (`LightTheme`) themes are available. You can develop your own theme by extending the `BaseTheme` class and creating a pull request to the `develop` branch.

#### Notifications

When an error or something else interesting occurs, a notification of this event will be available. Click on the bell icon in the bottom status bar (or use `Application -> Notifications` / `CTRL + ALT + N`) to view all notifications. The unread notification count is displayed next to the bell icon.

#### Scene Timestamp logging

A built in logging mechanism can be enabled (see Properties chapter) to log the timestamp and scene name every time the active scene changes. The output is a `;` separated `.csv` file whose name starts with `sceneLogger_`. When the application starts, it will create a new file in the application data directory with a timestamp, e.g.: `sceneLogger_2020-04-19_11-27-41.csv`.

#### Auto reconnect

When connection to OBS is lost, OBS Scene Timer will continue keeping track of time, no matter what. Even after connection with OBS is re-established, the time for the same scene is still correct. Of course, the application cannot detect any scene changes while disconnected with OBS. 

OBS Scene Timer will not attempt to reconnect immediately, but after a configurable interval (default 3 seconds, as specified in the properties).

#### Hot keys

List of hotkeys:

| Key | Action |
| --- | ----- |
| `ALT + R` | Reset timer to `0:00:00` |
| `F11` | Toggle fullscreen |
| `ESC` | Close popup dialog |
| `CTRL + ALT + R` | Reload scenes |
| `CTRL + ALT + N` | Open Notifications |
| `CTRL + ALT + S` | Open Settings |
| `CTRL + ALT + I` | Open Info |
| `CTRL + ALT + G` | Open Group settings |
| `CTRL + ALT + W` | Open Network Scanner |
| `CTRL + Q` | Quit application |

#### Logging

Application logs are written to `<system temp directory>/obs-scene-timer.log`; the exact path is shown in `Application -> Info` (`CTRL + ALT + I`).

Automatic error reporting is enabled by default. This function sends anonymous error reports to the developer when an error occurs. This is done in the background and can be disabled in the settings.

### Properties

In the application data directory (hover over the bottom-left status bar to see the full path; e.g. `~/Library/Application Support/OBS Scene Timer` on macOS, `%APPDATA%\OBS Scene Timer` on Windows, or `~/.config/obs-scene-timer` on Linux), the _obs-scene-timer.properties_ file is stored. Every time the application runs, it loads its configuration from this file. You can edit this file in any text editor, or configure supported settings in the GUI via `Application -> Settings` (which also saves to _obs-scene-timer.properties_). Deleting this file resets all properties to their defaults.

Don't run the application while editing the _obs-scene-timer.properties_ file, as your changes won't be loaded until the next launch and the running application will overwrite the file when saving. If you need to edit settings while the application is running, use `Application -> Settings`. Note that some settings require an application restart.

> Note: if you've been using OBS Scene Timer version 1.5.0 and/or previous versions, the properties file was named _user.properties_. 

#### Explanation

All configuration properties in _obs-scene-timer.properties_ are explained below:

_OBS connection & scene settings_

* `obsHost` (string) (default: `localhost`): Hostname or IP address of the OBS websocket server. This server can be on any computer in the same network or over the internet, as long as it can be reached by OBS Scene Timer.
* `obsPort` (number, `0–65535`) (default: `4455`): Port of the OBS websocket server.
* `obsPassword` (string) (default: `<empty>`): The password needed to connect to the OBS websocket. Please note that this **password is stored as plain text** in the properties file and therefore is readable by anyone with access to this file.
* `obsReconnectionTimeout` (milliseconds) (default: `3000`): If connection with OBS failed or is lost, OBS Scene Timer will try to reconnect after this time in milliseconds.
* `autoCalculateSceneLimitsBySources` (boolean) (default: `true`): If enabled and OBS Scene Timer is running on the same computer as OBS (`localhost` / `127.0.0.1`), OBS Scene Timer will scan video sources (`Media Source` and `VLC Video Source`) to automatically determine each scene's duration.
* `sumVlcPlaylistSourceLengths` (boolean) (default: `true`): When auto-calculating durations for a `VLC Video Source`, sums the durations of all playlist items when `true`, or uses only the longest item in the playlist when `false`.
* `reverseSceneOrder` (boolean) (default: `false`): *(Properties file only)* By default, OBS returns scenes in reverse UI order so OBS Scene Timer reverses them back; set to `true` to keep the raw order returned by OBS.

_GUI & window layout settings_

* `theme` (string) (default: `DarkTheme`): Visual theme of the application (`DarkTheme` or `LightTheme`).
* `windowRestoreLastPosition` (boolean) (default: `true`): Restores the last saved window position, size, and state on startup.
* `mainWindowAlwaysOnTop` (boolean) (default: `false`): Keeps the main application window on top of other windows.
* `mainWindowTitle` (string) (default: `{sceneName}: {timerElapsed}`): On each timer update (every second), the window title is updated using this template. Plain text can be mixed with variables `{sceneName}`, `{timerElapsed}`, `{timerRemaining}`, and `{sceneLimit}`. For example: `Timer Application - {sceneName} - {timerElapsed} / {timerRemaining}` results in _"Timer Application - Intro scene - 0:00:15 / 0:01:29"_. When disconnected, the title shows _"OBS Scene Timer"_.
* `mainWindowLocation` (x,y) (default: `0,0`): *(Managed automatically)* Last saved window position on screen.
* `mainWindowSize` (width,height) (default: `900,600`): *(Managed automatically)* Last saved window width and height in dp.
* `mainWindowsIsMaximized` (boolean) (default: `false`): *(Managed automatically)* Whether the window was maximized when closed.
* `mainWindowsIsFullscreen` (boolean) (default: `false`): *(Managed automatically)* Whether the window was in fullscreen mode when closed.
* `mainPanelDividerLocation` (number) (default: `370`): *(Managed automatically)* Position/width in dp of the divider between the scene list and the timer panel.

_Timer settings & styling_

* `timerStartDelay` (milliseconds, min `-1000`) (default: `-300`): Offset added to the first 1-second timer tick (`max(0, 1000 + timerStartDelay)` ms). Negative values make the timer tick earlier to compensate for OBS scene transition and network delays; positive values delay the start further.
* `timerCountUpFontSize` (number) (default: `80`): Font size (pt) of the elapsed time timer (always visible).
* `timerCountDownFontSize` (number) (default: `100`): Font size (pt) of the remaining time countdown timer (visible when a time limit is set for the current scene).
* `smallMinLimitForLimitApproaching` (seconds) (default: `20`): Don't show time-limit-approaching warnings for time limits smaller than this value.
* `smallTimeDifferenceForLimitApproaching` (seconds) (default: `10`): Show the time-limit-approaching warning this many seconds before reaching the time limit (used when the scene limit is `>= smallMinLimitForLimitApproaching` and `< largeMinLimitForLimitApproaching`).
* `largeMinLimitForLimitApproaching` (seconds) (default: `60`): Use `largeTimeDifferenceForLimitApproaching` instead of the small threshold for time limits greater than or equal to this value.
* `largeTimeDifferenceForLimitApproaching` (seconds) (default: `30`): Show the time-limit-approaching warning this many seconds before reaching the time limit (only for scenes with a time limit `>= largeMinLimitForLimitApproaching`).
* `timerFlashForRemainingTimeLessThan` (seconds) (default: `10`): When the remaining time is equal to or less than this value (while in approaching state), the timer screen flashes red. Set to `0` to disable flashing.
* `timerFlashDurationInMilliSeconds` (milliseconds) (default: `100`): *(Properties file only)* Duration of the red timer flash before returning to the approaching color.
* `maxGroups` (number) (default: `32`): *(Properties file only)* Maximum number of scene groups available in Group Settings.
* `sceneProperties` (JSON) (default: `{"tScenes":[]}`): *(Managed via GUI)* Stores per-scene manual time limit overrides and group assignments.
* *(Deprecated: `timerBackgroundColor`, `approachingLimitColor`, and `exceededLimitColor` are kept only for legacy properties compatibility and are unused by themes; use `theme` instead.)*

_Logging settings_

* `enableSceneTimestampLogger` (boolean) (default: `false`): Enables logging every scene change to a `.csv` file in the application data directory. Useful for diagnostics afterwards.
* `enableAutomaticErrorReporting` (boolean) (default: `true`): Sends anonymous error reports to the developer via Rollbar when errors occur.

_Remote sync settings_

* `remoteSyncServerEnabled` (boolean) (default: `false`): Whether this instance starts as a remote sync server.
* `remoteSyncServerPort` (number) (default: `4050`): Port the remote sync server runs on (and the port the remote sync client connects to).
* `remoteSyncClientEnabled` (boolean) (default: `false`): Whether this instance starts as a remote sync client.
* `remoteSyncServerHost` (string) (default: `localhost`, initialized from `obsHost`): Hostname or IP address of the remote sync server that the client connects to.
* `remoteSyncClientReconnectionTimeout` (milliseconds) (default: `3000`): If connection with the remote sync server failed or is lost, OBS Scene Timer will try to reconnect after this time in milliseconds.

_Other settings_

* `updatesCheckForUpdates` (boolean) (default: `true`): Checks GitHub Releases for new versions on startup and shows an update notification when a newer version is available.

---

### Hidden features

Use the following command line arguments:

* `--offline`: Start OBS Scene Timer without connecting to OBS.
* `--clear-update-history`: Clear the update history in order to force display new updates.

## Contribution

Feel free to contribute by opening a pull request to the `develop` branch or opening an issue.

Building and running from source requires **Java 21+** (and `jpackage` from JDK 21+ if creating native installers, plus `fakeroot` on Linux). Please try to add/edit tests for the code you've worked on:

* Run from source: `./gradlew run` (or `./gradlew run --args="--offline"`)
* Run tests: `./gradlew test`
* Build native installer for your OS: `./gradlew packageDistributionForCurrentOS` (outputs to `build/compose/binaries/main/`)

If you build this project yourself, copy `src/main/resources/nl/sajansen/obsscenetimer/secrets.properties.template` to `src/main/resources/nl/sajansen/obsscenetimer/secrets.properties` (and optionally fill in a base64-encoded `rollbarAccessToken`).

## Donation

If you don't want to code, but still want to contribute, consider [buying me a coffee](https://www.buymeacoffee.com/sajansen) so I can afford to spend more time working on these projects :)
