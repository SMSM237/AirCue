# AirCue

Copyright © 2026 SMSM. The combined application is distributed under GPL-3.0-or-later, without warranty. See [GPL v3](COPYING). Independently authored SMSM components are also available under the [MIT license](LICENSE).

## LibrePods

Copyright (C) 2025 LibrePods contributors. GNU General Public License version 3 or later.
SMSM adapted portions of [LibrePods](https://github.com/librepods-org/librepods) from Kotlin to Java on 2026-12-13. The [original files](https://github.com/librepods-org/librepods/tree/89356c08cea3db0b6b54792d9329d09a87cc85fa/android) at revision 89356c08cea3 carry the [upstream license](https://github.com/librepods-org/librepods/blob/89356c08cea3db0b6b54792d9329d09a87cc85fa/LICENSE).

* [AACPManager.kt](https://github.com/librepods-org/librepods/blob/89356c08cea3db0b6b54792d9329d09a87cc85fa/android/app/src/main/java/me/kavishdevar/librepods/bluetooth/AACPManager.kt) supplies the packet construction, identifiers and listening-mode parsing adapted in [Aacp.java](app/src/main/java/dev/smsm/aircue2/Aacp.java).
* [BluetoothConnectionManager.kt](https://github.com/librepods-org/librepods/blob/89356c08cea3db0b6b54792d9329d09a87cc85fa/android/app/src/main/java/me/kavishdevar/librepods/bluetooth/BluetoothConnectionManager.kt) supplies the secure classic L2CAP constructor variants adapted in [ClassicSocket.java](app/src/main/java/dev/smsm/aircue2/ClassicSocket.java).
* [AirPodsService.kt](https://github.com/librepods-org/librepods/blob/89356c08cea3db0b6b54792d9329d09a87cc85fa/android/app/src/main/java/me/kavishdevar/librepods/services/AirPodsService.kt) supplies the connection UUID, PSM, handshake order and mode mapping underlying [PodLink.java](app/src/main/java/dev/smsm/aircue2/PodLink.java). [Libre.java](app/src/main/java/dev/smsm/aircue2/Libre.java) uses the package-scoped SET_ANC_MODE command accepted by the exported receiver in a running LibrePods service. AirCue sends only a mode value. It does not infer confirmation from sending a broadcast. Only listening-mode control is retained. No BLE scanning, force takeover, key retrieval, root module, ear detection or audio routing is included.

## AndroidHiddenApiBypass

Copyright (C) 2021-2025 LSPosed. [AndroidHiddenApiBypass 6.2](https://github.com/LSPosed/AndroidHiddenApiBypass/tree/v6.2) is an unmodified Maven dependency under the [Apache License 2.0](app/src/main/assets/Apache-2.0.txt). It is used only to construct the Android BluetoothSocket for classic L2CAP in this app when ordinary constructor lookup is unavailable. It neither grants Bluetooth permission nor changes the system Bluetooth stack.

AirCue is an independent project. AirPods is a trademark of Apple Inc.
