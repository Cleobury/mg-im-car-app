# MG Car Keys

An unofficial Android app and home screen widget for the MG IM6. It locks and unlocks the car, controls climate and charging, and shows battery, range and efficiency at a glance.

> [!IMPORTANT]
> This is a personal project. It isn't made, approved or supported by MG, SAIC or IM Motors. It uses a private API that the community worked out, so MG can break it at any time, and using it may go against the iSmart terms. Use it at your own risk.

| Home (dark) | Home (light) | Controls | Climate | Charging |
| --- | --- | --- | --- | --- |
| ![Home, dark](docs/images/home-dark.png) | ![Home, light](docs/images/home-light.png) | ![Controls](docs/images/controls.png) | ![Climate](docs/images/climate.png) | ![Charging](docs/images/charging.png) |

The screenshots use made-up data. You can [use your own car picture and icon](docs/building.md#use-your-own-car-picture-and-icon).

## What it does

- **At a glance**: battery, range, charging, lock state, number plate and when the car last reported.
- **Lock and unlock** from the app or the widget. Unlocking asks first by default.
- **Climate**: A/C with temperature and airflow, defrost, window ventilation, heated and ventilated seats, heated steering wheel.
- **Charging**: start and stop, maximum charge, scheduled charging.
- **Efficiency**: logs mileage, range and battery on the phone, and works out mi/kWh.
- **Map**: where the car is, with directions, and find my car (horn and lights).
- **Widget**: battery, range and a padlock button, refreshed in the background.

It offers only what the official iSmart app offers on the IM6. It doesn't replace the phone key: the "Digital key" button opens the official app.

## Will it work with my car?

It has been used with one car, a UK MG IM6. Other MG models on the iSmart service use the same servers, but the commands and status codes differ between models, so expect some to be wrong. [What we know about the IM6](docs/im6-api.md) lists what is confirmed.

## Get started

1. On a phone with Android 12 or newer, download the APK from [Releases](https://github.com/Cleobury/mg-im-car-app/releases).
2. Open it and [install it](docs/user-guide.md#install).
3. Sign in with your iSmart account.

You can also [build it yourself](docs/building.md).

MG allows one sign-in per account, so this app and the official one can sign each other out. See [signing in](docs/user-guide.md#sign-in).

## Your data

- Your password and session token are encrypted on the phone with a key held in the Android Keystore.
- The app sends your sign-in only to MG's own servers. With region auto-detect on, it tries each regional MG server until one knows the account.
- There are no analytics and no server of ours. Map tiles come from OpenStreetMap.
- The efficiency log stays on the phone.

## Docs

- [User guide](docs/user-guide.md)
- [How it works](docs/how-it-works.md)
- [IM6 API notes](docs/im6-api.md)
- [Building and testing](docs/building.md)

## Credits and licence

The protocol is ported from [saic-python-client-ng](https://github.com/SAIC-iSmart-API/saic-python-client-ng) by the SAIC-iSmart-API project (MIT). See [third-party notices](THIRD_PARTY_NOTICES.md).

This project has no open source licence of its own yet, so the original parts are all rights reserved. The third-party parts keep their own licences.

MG, IM and iSmart, and the IM logo, are trade marks of their owners. The car picture and the logo are not covered by any licence from this project.
