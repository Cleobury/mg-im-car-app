# How it works

One Android app module, written in Kotlin with Jetpack Compose. There is no server: the phone talks straight to MG's gateway.

```mermaid
flowchart LR
  UI[Compose screens] --> VM[CarViewModel]
  VM --> Repo[CarRepository]
  Widget[Widget] --> Workers[WorkManager workers]
  Workers --> Repo
  Repo --> Ctl[CarController]
  VM --> Ctl
  Ctl --> Client[SaicClient]
  Client --> MG[(MG gateway)]
  Repo --> Store[(Store)]
  Repo --> Log[(Efficiency log)]
  Store --> VM
  Store --> Widget
```

## Two ways to read the car

| Read | Wakes the car | Used for |
| --- | --- | --- |
| Saved status | No | Opening the app, the one-minute refresh, background refresh |
| Live status | Yes | Wake car, tapping the widget's status line, after locking or unlocking |

The saved status can be older than a live reading the app already has. `CarRepository.mergeCached` skips it when it is, and doesn't let it undo a lock or unlock the app has just made.

The app keeps the last raw replies and decodes them into a `CarSnapshot` when it needs them. Screens and the widget therefore always show the same thing.

## Efficiency log

`History.kt` writes a line to a CSV file per car whenever mileage, range or battery changes. It only uses values from a single reply, so it never mixes old and new figures.

## Secrets

`Store` encrypts the password and session token with AES-GCM. The key lives in the Android Keystore and can't leave the phone.

## Code map

Paths are under `app/src/main/java/dev/mgwidget`.

| File | Purpose |
| --- | --- |
| `SaicCrypto.kt` | Hashing, encryption and signing for the gateway |
| `SaicClient.kt` | Sign in, vehicle list, status, charging and commands |
| `CarController.kt` | Saved sign-in, automatic sign-in again, sending commands |
| `CarRepository.kt` | Fetching, merging and saving replies |
| `CarData.kt` | Decoding replies into `CarSnapshot` |
| `Commands.kt` | Every known command, and which ones the app offers |
| `History.kt` | Mileage log and efficiency sums |
| `Store.kt` | Settings, saved replies and encrypted secrets |
| `CarWidget.kt`, `WidgetArt.kt` | Widget, background workers and widget drawing |
| `ui/MainActivity.kt` | Navigation and the tab bar |
| `ui/CarViewModel.kt` | Screen state, refreshes and commands |
| `ui/Glass.kt` | Wave headers, glass panels, gradient buttons, switches and sliders |
| `ui/Theme.kt` | Colours and text styles |
| `ui/HomeScreen.kt` | Home and Car details. Edit `HOME_TILES` to change the small tiles |
| `ui/CarMap.kt` | The map. This is the only file to change for another map provider |

## Changing the look

- Use `AppButton`, `AppIconButton`, `AppSwitch` and `AppSlider` from `Glass.kt`, not the plain Material ones.
- Wrap each new screen in `Page(title, onBack)` and put its content in `ScreenColumn`.
- Home and Controls should fit a Pixel 10 without scrolling. A test checks this.
