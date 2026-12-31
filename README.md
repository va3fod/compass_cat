# Compass Cat for the Pixel Watch 5

**Navigate with Precision: A compass for the Pixel Watch 5**

**Version 2.4** (`versionCode` 24) · package `com.compass_cat` · Wear OS 7 on the Pixel Watch 5, and Wear OS 5 or later on earlier watches

![Compass Cat on a commercial flight, reading 376 km/h](docs/compass-cat-flight.jpg)

*On a commercial flight. The watch showed **376 km/h** and **1139 m**.*

![Compass Cat on the trail](docs/compass-cat-trail.jpg)

*On the trail.*

![Compass Cat indoors, on true north](docs/compass-cat-indoors.jpg)

*Indoors, on true north.*

![The current Compass Cat face](docs/compass-cat-face.jpg)

Compass Cat turns a Pixel Watch 5 into a navigation compass for the trail. It is built for both round sizes, 41 mm (408×408) and 45 mm (456×456), on Wear OS 7. The same build still runs on the Pixel Watch 3 and 4, and on other watches with Wear OS 5 or later.

More apps by Val: [Val apps hub](https://va3fod.github.io/)

## Support the Developer ☕

If Compass Cat brings value to your adventures, please consider making a small contribution to help keep development going. Every little bit helps and means the world to me!

**Send support via PayPal, Zelle, or Interac to:**
`aschiuta@gmail.com`

## Pixel Watch 5

Compass Cat 2.3 targets Wear OS 7 (Android 17, API 37), the system on the Pixel Watch 5.

*   **Both sizes:** 41 mm at 408×408 and 45 mm at 456×456. The face scales to the round display.
*   **Crown:** Turn the crown to rotate the bezel. **BRG** is that bearing.
*   **Location:** The watch asks for coarse and fine location together, which Wear OS 7 requires before GPS features work. Approximate location is enough for declination, speed, altitude, and a waypoint.
*   **Ambient:** With the wrist down, the face switches to a low-power grayscale compass. On the Pixel Watch 5 OLED, burn-in protection keeps the rose slightly inside the round edge.

## Install

The [v2.4 release](https://github.com/va3fod/compass_cat/releases/tag/v2.4) has the source for this version. No v2.4 APK is attached yet, because a build here would be signed with a different debug key than [CompassCat-2.3.apk](https://github.com/va3fod/compass_cat/releases/download/v2.3/CompassCat-2.3.apk). Until a matching signed build is published, install [CompassCat-2.3.apk](https://github.com/va3fod/compass_cat/releases/download/v2.3/CompassCat-2.3.apk) from the [v2.3 release](https://github.com/va3fod/compass_cat/releases/tag/v2.3). That build is about 7 MB, uses the same debug signature as earlier sideloads, and is not minified, so `adb install -r` replaces the app already on the watch.

Connect the Pixel Watch with wireless debugging, then install or replace the current app:

    adb install -r CompassCat-2.3.apk

The package id is `com.compass_cat`. If a copy from before the rename is still on the watch, remove that old app:

    adb uninstall com.compass_gpt

## Key Features

*   **Compass rose:** N, E, S, and W with degree ticks. The crown rotates the bezel, and **BRG** is that bezel bearing. **HDG** is the direction 12 o'clock is pointing, in the same magnetic or true reference.
*   **Bezel lock:** Double-tap the center. A locked bezel ignores the crown. The magnetic / true tap still converts the course. A small lock sits under the top index.
*   **Both norths at once:** A **filled triangle** marks Magnetic North. In the normal theme it is red, and True North is a **blue filled triangle**. In the red and green themes both markers use that color: magnetic stays filled, true north is an outline. Neither marker is hidden.
*   **Reference toggle:** Tap the cat icon to switch the course between magnetic (`°M`, 🐈) and true (`°T`, 🐾). The direction you are following stays the same. True bearing is magnetic bearing plus declination, and the bezel turns by that amount. If the letter N was on the red triangle, it lands on the blue one. West declination (a negative number on the face) lowers the true reading and turns the card clockwise.
*   **Waypoint needle:** After you save a waypoint, the **yellow needle** points along the true bearing to it. Double-tap the edge to clear it. Within 20 m the needle is replaced by **HERE**, so a point under your feet does not aim you north. With no waypoint saved, that needle is hidden. The fixed marker at 12 o'clock is the bezel bearing index, not a waypoint.
*   **Themes:** Long-press the center to cycle **Normal** (white and black), **Tactical Red**, and **NVG Green**.
*   **GPS readouts:** Speed (km/h), altitude (m), local time, magnetic declination, and latitude / longitude. Speed, altitude, and declination stay blank until a sane fix arrives. A single wild speed or height is ignored. After a good height fix, altitude follows the watch barometer.
*   **Level bubble:** A clinometer on the right side of the face.
*   **Calibration warning:** A figure-8 and **CALIBRATE (8)** appear when the rotation sensor is unreliable.
*   **Ambient mode:** Always-on display uses a grayscale face with simplified ticks and the text readouts. Live north markers stay hidden in ambient mode so a stale heading is not shown.
*   **Battery use:** The rotation sensor runs at the UI sampling rate, GPS updates every 15 seconds while the app is active, and GPS slows to once a minute in ambient mode.
*   **About screen:** Long-press the cat icon for 2 seconds to show the app credits, the app version (read from the build, currently **v2.4**), and support details. Double-tap to return to the compass.
*   **Squirrel Chase:** Double-tap the cat icon on the compass to start the easter egg. Double-tap anywhere to leave it. The meow stops when you leave the app.

## How to Use

1.  **Main compass:**
    *   **Red triangle** = Magnetic North.
    *   **Blue triangle** = True North.
    *   **Yellow needle** = saved waypoint. It is drawn only after a waypoint is set.

2.  **Two-second long presses.** A ring fills while the hold is counting:
    *   **Center:** cycle themes (Normal, then Red, then Green).
    *   **Edge / bezel:** save a waypoint at your current location.
    *   **Cat icon:** open the callsign screen. It stays up until you double-tap.

3.  **Short taps:**
    *   **Cat icon, single tap:** toggle magnetic (`°M`, 🐈) and true (`°T`, 🐾). The bezel turns by the declination so the same course is shown in the other reference.
    *   **Cat icon, double tap:** start **Squirrel Chase**. Double-tap again to leave.
    *   **Center, double tap:** lock or unlock the bezel.
    *   **Edge, double tap:** clear the saved waypoint.

4.  **Calibration:**
    *   If you see the figure-8 or **CALIBRATE (8)**, move the watch through a large figure-8 until the warning clears.

## Technology Stack

*   **Language:** Kotlin
*   **Platform:** Pixel Watch 5 on Wear OS 7 (API 37). Also runs on Wear OS 5 and 6, including the Pixel Watch 3 and 4.
*   **Sensors:** `TYPE_ROTATION_VECTOR`, GPS, and the barometer when the watch has one
*   **UI:** Custom `View` drawing on `Canvas`

## Changelog

### v2.4
*   **Privacy:** Removed callsign from credits (privacy). The long-press About screen now shows **Val**. 31 Dec 2026.

### v2.3
*   **Heading:** **HDG** is the direction 12 o'clock points. **BRG** stays the bezel course.
*   **GPS:** Speed, altitude, and declination stay blank until a sane sample. Spikes such as a 376 km/h reading or a 1000 m city altitude are dropped. Altitude then follows the barometer.
*   **Waypoint:** Double-tap the edge to clear it. Within 20 m the face says **HERE** instead of pointing north.
*   **Bezel lock:** Double-tap the center. The crown cannot move a locked course. The set course, theme, reference, and waypoint are kept across a restart.
*   **Night themes:** Magnetic north stays a filled triangle and true north becomes an outline, both in the theme color, so red and green mode do not paint the two norths the same shape.
*   **Clock:** Local time keeps ticking when GPS is off.
*   **Ambient:** The grayscale face shifts a few pixels each minute.
*   **Squirrel Chase:** It runs on its own frame loop, and a double-tap leaves it. The meow stops if you leave the app.
*   **Install size:** The sideload APK is the release build, about 7 MB. It uses the same debug signature as earlier installs, and it is not minified.

### v2.2
*   **Smooth bezel:** Crown and bezel motion eases onto the target angle instead of jumping one detent at a time. The dial is rotated as a cached image so the ticks stay smooth.
*   **Magnetic / true course:** Tapping the cat icon converts the set bearing. True = magnetic + declination, and the bezel turns with the number. The red and blue triangles stay where the sensors put them. With no GPS declination yet, only the °M / °T letter changes.
*   **Stillness:** The face skips sensor redraws that would move the needle by less than a pixel.

### v2.1
*   **Pixel Watch 5**: Targets Wear OS 7 (Android 17, API 37). Still runs on Wear OS 5 and 6, including the 41 mm (408×408) and 45 mm (456×456) round displays.
*   **Location**: Requests coarse and fine location together, which Android 12 and later require before a fine-location grant. Approximate location is enough for declination and the waypoint.
*   **Crown**: Rotary scroll is handled on the focused compass, with the same bezel sensitivity as v2.0.
*   **Ambient**: Honors low-bit ambient (anti-aliasing off) and burn-in protection (the rose stays 10 px inside the round edge).

### v2.0
*   **Version 2.0**: The on-watch callsign screen, Gradle `versionName`, and this README all report 2.0 (`versionCode` 20). The displayed version is read from the build.
*   **North markers**: Magnetic North is the red triangle and True North is the blue triangle. Both stay visible. The cat icon only changes which one the BRG readout uses.
*   **Waypoint needle**: The yellow needle is shown only after a waypoint is saved, and it uses true bearing against the true heading.
*   **Callsign screen**: Long-press the cat icon to open it. It stays until a double-tap.
*   **Ambient and lifecycle**: Always-on display keeps the grayscale readouts and hides live north markers while the rotation sensor is paused.
*   **Package**: `com.compass_cat`. The installable APK is on the GitHub release.

### v1.8
*   **Restored UI Rendering**: Fixed a logic error in `onDraw` that caused readouts and triangles to disappear in v1.7.
*   **Stability**: Verified all primary compass elements are correctly layered and visible.

### v1.7
*   **Drift Mitigation**: Enhanced sensor stability by ensuring strict adherence to filtered rotation data.
*   **Robustness Improvements**: Optimized internal math to prevent orientation jumps during magnetic interference.

### v1.6
*   **Fixed Declination Orientation**: Corrected the visual relationship between Magnetic and True North (Magnetic is CCW of True North for negative/West declination).
*   **Restored Smoothness**: Re-synchronized the canvas rotation with the original filtering logic to ensure perfectly stable movement.

### v1.5
*   **Corrected Declination Logic**: Fixed the orientation of True North relative to Magnetic North.
*   **New North Indicators**: Replaced traditional needles with intuitive triangle markers on the inner compass ring.
*   **Dual North Display**: Both True (Blue Triangle) and Magnetic (Red Triangle) North are now visible at all times.
*   **Reference Toggle**: Clicking the cat icon now switches the bearing reference and readouts between Magnetic and True North without hiding the other.

### v1.4
*   **Persistent Secret Screen**: The "Support the Developer" screen now stays visible until you **double-tap** to return to the compass view.

### v1.3
*   **Support the Developer**: Added donation information to the README and the "Secret" screen on the watch.
*   **Battery Optimizations**: Reduced sensor sampling rate (15Hz vs 50Hz+) to save power.
*   **Adaptive GPS**: Smarter location update frequency to preserve battery during long trips.
*   **Ambient Mode**: Added a low-power grayscale UI for always-on display support.
*   **Version Info**: Added app version display to the "Secret" callsign screen.

### v1.1
*   Added **Night Mode** (Tactical Red) and **NVG Green** themes.
*   Added **Waypoint / Return to Start** functionality with yellow needle.
*   Added **Live GPS Coordinates** (Lat/Lon) to readouts.
*   Improved **Calibration Warning** with figure-8 visual.
*   Standardized all long-presses to 2 seconds.
*   Callsign persistence (stays 2s after release).
*   Fixed fireworks animation speed and sparkle effect.
