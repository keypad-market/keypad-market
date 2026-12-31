# Keypad Market

A small app store for Android phones with a keypad and no touchscreen. Everything in it works with the arrows and number
keys, is free, and has no ads and no accounts.

![Keypad Market on a TCL Flip 2](docs/store.png)

It has more than 30 apps: puzzles, board and card games, action games and a few tools. The [full list and their source
code](https://github.com/keypad-market/apps) are in their own repository.

## Which phones

- Android 11 or later. KaiOS phones, such as most Nokia flip phones, can't run it
- Made for and tested on one phone: the **TCL Flip 2 (T408DL)**. Other keypad phones with Android may work

## Install it

You only do this once. After that the phone installs apps by itself.

### With WhatsApp

The easiest way, if the phone has WhatsApp. It needs no cable and no settings codes.

1. On a computer or smartphone with WhatsApp, download
   [keypad-market.apk](https://github.com/keypad-market/keypad-market/releases/latest/download/keypad-market.apk)
2. Send it as a **document** to the person with the keypad phone, or to yourself if it is your own
3. On the keypad phone, open the file in WhatsApp. The first time, Android asks you to allow installs from WhatsApp: turn on
   "Allow from this source" and press Back, which takes you back to the file. Open it again if nothing happens
4. Choose Install. If it starts on Cancel, press Right and then OK

Then open Keypad Market and [allow it to install apps](#allow-the-store-to-install-apps) too. Android asks this separately for
each app that installs others.

### With a computer and a USB cable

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

When you are done, turn USB debugging off again.

### Allow the store to install apps

Open Keypad Market, wait for the list, and press OK on an app. The first time, Android asks for permission: press
OK again, turn on "Allow from this source", press Back, and press OK on the app once more.

Android then asks before every install. It starts on Cancel, so press Right and then OK.

If the phone has no screen for "Allow from this source", connect it to a computer with USB debugging on, as above, and type:

```
adb shell appops set io.github.djmcc34.keypadmarket REQUEST_INSTALL_PACKAGES allow
```

## Using it

| Key | Does |
|---|---|
| Up / Down | Move through the list |
| OK or 5 | Install, Update or Open |
| Left / Right | Switch category |
| # | Search |
| * | Look for new apps and updates right now |
| Soft key | Menu, with search and help |
| 0 | Uninstall. **This also deletes the app's saved games and data** |

Search looks through names, categories and descriptions, and forgives a small typo. It searches the list saved on the phone, so it
works offline and what you type is not sent anywhere.

Updates are named at the top of the screen, also those of the store itself. It closes while it updates, so open it again after.

The store looks for updates every time you open it. That takes a few kilobytes, and the list is only downloaded
when it has changed. It never goes online in the background.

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

The store's own code is under the [MIT License](LICENSE): use it, change it and share it for any purpose, as long as copies keep the
copyright and license notice. Its libraries, from AndroidX and
Kotlin, are under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).
