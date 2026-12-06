# Legal notice / Intended use

## 1. Scope and intent

This project is a **personal, educational proof of concept**. Its purpose is **interoperability**: to let the owner of a vehicle display information from their own phone on the screen of a head unit they own, and to document the behaviour of that unit.

It is unofficial and **not affiliated with, endorsed or sponsored by** Peugeot, PSA, Stellantis or any automotive equipment manufacturer. Product names and trademarks are used **descriptively only**; no logos or brand assets are included.

## 2. Reverse engineering for interoperability

Where reverse engineering was performed, it was done on devices owned by the author, for the sole purpose of achieving interoperability with those devices, in the spirit of:

- **EU**: Directive 2009/24/EC, Article 6 (decompilation for interoperability);
- **US**: DMCA §1201(f) (reverse engineering for interoperability).

No firmware, map data, proprietary databases, licence files or other copyrighted material from the manufacturer is distributed in this repository.

## 3. Prohibited uses

This software must **not** be used for:

- altering odometer / mileage values;
- tampering with emission control, safety systems, immobiliser or anti-theft functions;
- circumventing licence or copy-protection mechanisms of maps, software or services;
- vehicle theft, fraud, or any activity illegal in your jurisdiction;
- commercial redistribution of manufacturer content.

The authors do not provide, support or condone such use.

## 4. Data protection (GDPR)

- The applications run **entirely on your devices**; there is no telemetry, no account, no analytics and no server operated by the authors.
- Notifications, position, battery and signal data are exchanged only over your **local network** (Bluetooth PAN / Wi-Fi).
- The only optional outbound request is **reverse geocoding** (Nominatim/OpenStreetMap) to turn coordinates into a street name; it can be left unused.
- You are responsible for the data displayed on the head unit while other people are in the vehicle.

## 5. Safety

- Do **not** interact with the application while driving.
- The software is **not** certified for safety-critical use and must not be relied upon for navigation safety, legal compliance or vehicle diagnostics.
- Displayed values (speed, altitude, fuel type, position) come from the head unit and may be inaccurate.

## 6. No warranty, no liability

The software is provided **“as is”**, without warranty of any kind, express or implied, including but not limited to merchantability, fitness for a particular purpose and non-infringement. In no event shall the authors be liable for any claim, damage or other liability arising from the use of the software, including **bricked devices**, loss of warranty, data loss or legal consequences.

Any modification of a head unit is done **at your own risk**.

## 7. Takedown / contact

If you are a rights holder and believe something in this repository infringes your rights, please open an issue or contact the maintainer before filing a complaint — content will be removed promptly if justified.
