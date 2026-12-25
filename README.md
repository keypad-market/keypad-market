# Keypad Market

A small app store for Android phones with a keypad and no touchscreen. Everything in it works with the arrows and number
keys, is free, and has no ads and no accounts.

![Keypad Market on a TCL Flip 2](docs/store.png)

It has 25 apps: puzzles, board and card games, action games and a few tools. The [full list and their source
code](https://github.com/keypad-market/apps) are in their own repository.

## Which phones

- Android 11 or later. KaiOS phones, such as most Nokia flip phones, can't run it
- Made for and tested on one phone: the **TCL Flip 2 (T408DL)**. Other keypad phones with Android may work

## Install it

You need a computer and a USB cable, only this once. After that the phone installs apps by itself.

**1. Get the files on your computer**

- [keypad-market.apk](https://github.com/keypad-market/keypad-market/releases/latest/download/keypad-market.apk)
- [Android platform-tools](https://developer.android.com/tools/releases/platform-tools), from Google. Unzip it, and put
  `keypad-market.apk` in the `platform-tools` folder

**2. Turn on USB debugging on the phone**

On the TCL Flip 2, dial `*#*#33284#*#*` like a phone number. On other phones it is usually in Settings, under Developer
options.

**3. Connect the phone and install**

Connect the cable and open a terminal in the `platform-tools` folder. On Windows, click the address bar of the folder, type
`cmd` and press Enter. Then type:

```
adb install keypad-market.apk
```

On a Mac or Linux, type `./adb` instead of `adb`. The phone asks whether to trust the computer: choose Allow, and type the
line again if it failed the first time. It is done when it says `Success`.

**4. Allow it to install apps**

Open Keypad Market, press `*` to get the list, and press OK on an app. The first time, Android asks for permission: press
OK again, turn on "Allow from this source", press Back, and press OK on the app once more.

Android then asks before every install. It starts on Cancel, so press Right and then OK.

If the phone has no screen for "Allow from this source", type this on the computer:

```
adb shell appops set io.github.djmcc34.keypadmarket REQUEST_INSTALL_PACKAGES allow
```

When you are done, turn USB debugging off again.

## Using it

| Key | Does |
|---|---|
| Up / Down | Move through the list |
| OK or 5 | Install, Update or Open |
| Left / Right | Switch category |
| * | Get the latest list, with new apps and updates |
| Soft key | Menu, with help |
| 0 | Uninstall. **This also deletes the app's saved games and data** |

The store can't update itself. For a new version, repeat step 3 with the new file and `adb install -r keypad-market.apk`.

## If something goes wrong

| Message | What to do |
|---|---|
| `adb` is not recognized | The terminal isn't in the `platform-tools` folder |
| `no devices/emulators found` | Check that USB debugging is on. Some cables only charge: try another one |
| `unauthorized` | Look at the phone and allow the computer |
| "The APK does not match the app list" | Press * to get the latest list, then try again |
| "Conflicts with an app already installed" | You have a copy from somewhere else. Uninstall that one first. This deletes its data |

Anything else: [open an issue](https://github.com/keypad-market/keypad-market/issues).

## Is it safe?

The store only downloads over HTTPS from this project's GitHub pages, and checks every file against a fingerprint in
[the list](catalog/catalog.json) before installing. Android asks you before every install. All the source code is public.

The store's own code has no open source license: you may read it, but ask before reusing it. Its libraries, from AndroidX and
Kotlin, are under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).
