# User guide

## Install

You need Android 12 or newer.

1. On your phone, open [Releases](https://github.com/Cleobury/mg-im-car-app/releases) and download the `.apk` file from the newest one.
2. Open the file. If Android asks, allow your browser or file app to install apps.
3. Google Play Protect may warn that it doesn't know the app, because it isn't from the Play Store. Install it only if you're happy with that.

**To check the download**, compare its SHA-256 with the one in the release notes. On Windows, use `Get-FileHash <file>` in PowerShell.

**To update**, install the newer APK over the old one. Your sign-in, settings and efficiency log are kept. The app doesn't check for updates itself.

If Android says the app conflicts with an existing one, the installed copy was built on a different computer. You have to uninstall it first, which clears the sign-in, settings and efficiency log.

## Sign in

1. Open the app. The first screen is Settings.
2. Enter your MG iSmart email and password.
3. Leave the region on **Auto-detect**, unless you know which server your account is on.
4. Tap **Sign in**, choose your car, and save.

**Signed out of the official app?** MG allows one active sign-in per account, so the two apps can sign each other out. A second iSmart account that the car is shared with avoids this. We haven't confirmed whether a shared account can lock and unlock an IM6.

**Take care with wrong passwords.** Too many failed attempts can lock the account for a while.

## Home

Home shows the car's state and the controls used most.

- **Car reported 08:50** is when the car last sent its status to MG. It isn't when the app last checked. A parked car can go hours without reporting.
- **Number plate**: tap to add, change or copy it.
- **Locked / Unlocked**: tap to do the opposite.
- **Climate**: choose a temperature, then switch it on.
- **Defrost**, **Driver seat**, **Find**: tap to use. Driver seat and Find open a short menu first.
- **Efficiency** and **Doors, tyres and more** open their own screens.

The app reads MG's saved status when you open it and every minute while it's on screen. This doesn't wake the car. For live figures, open **Doors, tyres and more** and tap **Wake car**.

## Other screens

| Screen | What's there |
| --- | --- |
| Controls | Lock, unlock, check the lock state, find my car, digital key |
| Climate | A/C, airflow, defrost, fan only, window ventilation, seats, steering wheel |
| Charging | Start or stop, maximum charge (40 to 100%), schedule |
| Map | The car's last position, directions, copy coordinates |
| Car details | Doors, windows, tyres, mileage, 12 V battery, temperatures, Wake car |
| Efficiency | mi/kWh since the last charge, over 7 and 30 days, and overall |
| Settings | Registration, battery size, theme, units, background refresh, sign in |
| Diagnostics | Raw replies and a test button for each command (at the end of Settings) |

"Reported" under a control is what the car says. "State unknown" means the car doesn't report it.

## Efficiency

The app logs the mileage, range and battery each time they change. It needs a few drives before it can show a figure. Stretches that include charging are left out.

The sums assume 96.5 kWh of usable battery. Change this in Settings if yours is different. The car reports whole percentages, so figures over longer distances are more accurate.

## Widget

Add it from **Settings > Add widget to homescreen**.

- **Padlock**: locks straight away, and asks before unlocking. Turn the question off in Settings with "Ask before unlocking".
- **Status line**: tap to ask the car for live figures. This wakes it.
- **Car**: opens the app.
- **Key**: opens the official app for its phone key.

It refreshes every 30 minutes by default. If it falls behind, tap **Allow background refresh** in Settings so Android doesn't delay it. "Last background refresh" in Settings shows when it last ran.

## If something goes wrong

| Message | Meaning |
| --- | --- |
| Sign-in failed | Check the email and password in the official app first, then the region |
| Code 4 | The car didn't answer. It may be asleep or out of signal |
| Code 6 | MG's service is unavailable |
| Code 8 | The car refused, for example because a door is open |

Diagnostics can copy or share a report. It leaves out your password and session token, but it does include the car's replies, such as its location and identifiers. **Remove those before posting it anywhere public.**
