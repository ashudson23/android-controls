# Android Controls

App service to customise functionalities on Android Devices.

## Build and deploy for device

### Prerequisites

- **JDK 17** (installed via Homebrew `openjdk@17`)
- **Android SDK** (`platforms/android-36`, `build-tools/36.0.0`, `platform-tools`) configured in `local.properties` (`sdk.dir=/Users/<user>/Library/Android/sdk`)
- **ADB** with **USB Debugging** enabled on the target Android device

Build, install, and launch debug APK on android device:
```sh
make deploy
```

If multiple devices are connected, the get list of adb devices:
```sh
make devices
```
And deploy to a specific device with `DEVICE=<device-id>`, eg:
```sh
make deploy DEVICE=A1PH4N0123
```

## Problem 1

Wacom Movink 11 volume buttons are unintuitive (for me) in portrait mode (since they don't adapt to orientation). This may be true for other tablets too, but for now, this is the only device I own that has this awkward bottom right / top left volume set up.

It possibly feels awkward because of where the volume widget appears when the side buttons are pressed in each orientation. Or because the device is intended to be used in landscape or right-handed. So the typical button order is switched.

### Portrait View

Volume up would typically be at the top but is actually at the bottom.

```
+----+
|    |
|    o <- Volume Down
|    o <- Volume Up
+----+
```

It makes sense in this portrait view in the 180.

### Landscape View

For the landscape view, volume up and down make sense.

```
Vol Down ↘ ↙ Vol up
+--------o-o-+
|            |
|            |
+----------- +
```

But doesn't make sense to me in the 180.

### Solution

Service that can be run on the Android device that allows for customisation of the hardware buttons per orientation. Likely will be an accessibility feature.

Not possible to change the orientation of the volume widget, though it's possible to hide the widget (that's not a solution).

If possible (and need to research this) should be customisable in the setting menu. Since this will allow for further features as required.

>  Replacing the volume widget shouldn't interrupt the combo key presses (like screen capture etc).

## Problem 2

Some android applications use wifi (and mobile data) when they really don't need to. Especially offline apps that don't need an internet connection (maybe for ads and telemetry). But, I don't want to airplane mode the whole device.

### Solution

App firewall that can control which apps can use wifi and/or mobile data. This should be customisable in the setting menu. 

Although Movink doesn't have mobile data, it's still useful for other devices that do. Likely this will have to be a pass-through VPN approach.

> Parental apps should be omitted from the 'firewall' list to avoid circumventing parental controls.
