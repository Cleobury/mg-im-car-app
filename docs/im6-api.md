# IM6 API notes

What we found while using the unofficial iSmart API with a UK MG IM6, between November and December 2026. The message formats come from [saic-python-client-ng](https://github.com/SAIC-iSmart-API/saic-python-client-ng). Values may differ on other models and other software versions.

## Servers

An IM6 account may not be on the main MG Europe server (`gateway-mg-eu.soimt.com`). There, sign-in returned code 1000036, "account is not registered", and auto-detect found the account on another gateway. `Regions` in `SaicClient.kt` has the full list.

## Reading

| Endpoint | Wakes the car | Notes |
| --- | --- | --- |
| `vehicle/status/cache` | No | Fewer fields, and can be hours old |
| `vehicle/status` | Yes | Full status and position |
| `vehicle/charging/mgmtData` | Yes | Battery and charging |
| `vehicle/charging/status` | Yes | Charging status |
| `vehicle/list` | No | Cars on the account |

Live reads are asked for again with the `event-id` from the previous reply until the car answers.

## Decoding

| Field | Meaning |
| --- | --- |
| `lockStatus` | 1 = locked |
| `extendedData1` | Battery % |
| `fuelRangeElec` | Range as the car shows it, in tenths of a km |
| `bmsEstdElecRng` | Reads higher than the car shows, so don't use it for range |
| `mileage` | Tenths of a km |
| `batteryVoltage` | 12 V battery, in tenths of a volt |
| Tyre pressures | Multiply by 4 for kPa |
| Temperatures | °C. -128 = not reported |
| `latitude`, `longitude` | Millionths of a degree |
| `statusTime` | When the car reported, in seconds |

We haven't confirmed whether the saved status includes `mileage` on the IM6.

## Commands that work

Sent to `vehicle/control`, unless noted.

| Command | Format |
| --- | --- |
| Lock | Type 1 |
| Unlock | Type 2, lock id 3 |
| Find my car | Type 0, params 1, 2 and 3 |
| Window ventilation | Type 3, param 13 = 1 to open slightly, 0 to close |
| Heated front seats | Type 5, param 17 (left) or 18 (right), level 0 to 3 |
| Heated rear seats | Type 5, param 25 (left) or 26 (right), 3 = on, 0 = off |
| A/C, fan, defrost | Type 6, param 19 = airflow or mode, param 20 = temperature |
| Heated steering wheel | Type 8, param 24 |
| Ventilated front seats | Type 22, param 27 (left) or 28 (right), level 0 to 3 |
| Start or stop charging | `charging/control`, `chrgCtrlReq` 1 or 2 |
| Maximum charge | `charging/setting`, 1 to 7 for 40 to 100% |
| Charging schedule | `charging/reservation`, 1 = between times, 2 = off, 3 = until the maximum charge |

The temperature value is `2 + °C - 16`, from 16 to 28 °C.

There are two climate schemes, which you can switch in Diagnostics. **Standard** uses param 19 as the airflow speed. **IM** uses it as a mode, with the A/C on.

## Commands that don't

| Command | What happened |
| --- | --- |
| Unlock boot (type 2, lock id 2) | Accepted, but the powered tailgate doesn't lift |
| Power tailgate (type 9) | Code 4 after about a minute, with the car awake |

The official app can't open the boot or the charge flap on the IM6 either.

`CommandCatalog.hidden` lists other commands that are in the code but aren't confirmed on the IM6. The app has no buttons for them.
