# Tinta

<p align="center"><img src="docs/banner.svg" width="100%" alt="Tinta — Drucken ohne Internetverlust"></p>

<h1 align="center">Tinta</h1>

<p align="center"><b>Drucken auf dem HP LaserJet Pro MFP M125nw, ohne dass dein Handy das Internet verliert.</b></p>

<p align="center">Kein Konto. Keine Werbung. Keine Cloud. Deutsch, English, العربية.</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-7.0%2B-B85C38?style=for-the-badge&logo=android&logoColor=FFF8EF" alt="Android 7.0+">
  <img src="https://img.shields.io/badge/Sprachen-DE%20%C2%B7%20EN%20%C2%B7%20AR-5E6B4F?style=for-the-badge" alt="Deutsch, English, Arabic">
  <img src="https://img.shields.io/badge/Gr%C3%B6%C3%9Fe-5%2C5%20MB-B85C38?style=for-the-badge" alt="5,5 MB">
  <img src="https://img.shields.io/badge/Preis-kostenlos-5E6B4F?style=for-the-badge" alt="Kostenlos">
  <img src="https://img.shields.io/badge/Lizenz-MIT-2B211C?style=for-the-badge" alt="MIT">
</p>

<p align="center">
  <a href="../../releases/latest"><img src="https://img.shields.io/badge/APK%20herunterladen-Releases-B85C38?style=for-the-badge&logo=github&logoColor=FFF8EF" alt="APK herunterladen"></a>
</p>

---

## Was Tinta macht

Die alte HP-App verbindet dein Handy mit dem WLAN des Druckers. Dieses WLAN hat kein Internet. Also ist dein Handy offline, sobald du druckst.

Tinta dreht das um: Der Drucker hängt am Heimnetz, dein Handy auch. Tinta spricht den Drucker über den Router an. Dein Handy bleibt im Internet, während 20 Seiten drucken. Du kannst weiter schreiben, streamen und Fotos ansehen.

Tinta ist für ein Gerät gebaut: **HP LaserJet Pro MFP M125nw** (CZ173A). Die App druckt Fotos und PDF-Dateien, liest Tonerstand und Zustand, prüft das Netzwerk und übersetzt die Oberfläche in drei Sprachen.

## Funktionen

| | |
|---|---|
| **Verbinden ohne Internetverlust** | Drucker und Handy am selben Router. Tinta findet den Drucker per mDNS und einem kurzen Scan des Heimnetzes. |
| **Drucken** | Mehrere Fotos (bis 20) oder eine PDF-Datei. Kopien, Papier A4/Letter/A5, Rand. |
| **Zwei Wege zum Drucker** | IPP/AirPrint auf Port 631, danach Rohdruck auf Port 9100. Ein Weg funktioniert bei diesem Modell. |
| **Status** | Zustand, Tonerstand in Prozent und gedruckte Seiten direkt vom Drucker (LEDM). |
| **Scannen** | Best effort über AirScan/eSCL mit Vorschau, Speichern und Teilen. Dieses Modell scannt nicht übers Netz, die App sagt das ehrlich. |
| **Diagnose** | Internet, Drucker, Ports 631/9100/80 und die Drucker-Weboberfläche mit einem Tipp. |
| **Sprachen** | Deutsch, English, العربية. Arabisch läuft von rechts nach links. |
| **Design** | Warme Palette, Serif-Überschriften, eigene Icons, keine Emojis, kein Lila-Verlauf. |
| **Datenschutz** | Alles bleibt auf dem Handy. Keine Konten, keine Cloud, keine Analyse. |

## Screenshots

<table>
  <tr>
    <td width="50%"><img src="docs/01-connect.webp" width="100%" alt="Verbinden"></td>
    <td width="50%"><img src="docs/02-home.webp" width="100%" alt="Start mit Status"></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/03-print.webp" width="100%" alt="Drucken"></td>
    <td width="50%"><img src="docs/05-home-arabic.webp" width="100%" alt="Arabisch, von rechts nach links"></td>
  </tr>
</table>

Die Bilder kommen aus der App im Android-Emulator. Für den Status lief ein kleiner Testserver, weil hier kein Drucker steht. Beschriftung: Deutsch und Arabisch.

## Download und Installation

Die APK liegt nur unter **[Releases](../../releases/latest)**.

1. Auf der Release-Seite `tinta-v1.0.0.apk` herunterladen.
2. Die Datei auf dem Handy öffnen.
3. Android fragt nach der Erlaubnis für unbekannte Apps. Für den Browser oder Dateimanager erlauben.
4. Installieren und öffnen.

Die APK ist mit dem Debug-Schlüssel signiert. Sie lässt sich direkt installieren, ist aber nicht für den Play Store gedacht.

### Erste Verbindung in drei Schritten

1. Drucker einschalten und ins Heimnetz bringen. Der M125nw hat kein Menü für WLAN-Passwörter. Nutze WPS: WLAN-Taste am Drucker 5 Sekunden halten, dann WPS am Router drücken.
2. In Tinta **Drucker suchen** tippen.
3. Drucker auswählen. Fertig.

Kein Router in der Nähe? Dann der Direktmodus. Tinta verbindet sich mit dem Drucker-WLAN, und du lässt mobile Daten an. Die App erklärt das im Hilfe-Bildschirm.

---

## Technik

- **Sprache:** Kotlin, Android Views, Material Components, Coroutines. minSdk 24, targetSdk 34.
- **Drucken:** eigener IPP-Client (RFC 8010/8011) mit `Print-Job` und `application/pdf`, Fallback auf TCP 9100.
- **Status:** LEDM-XML unter `/DevMgmt/ProductStatusDyn.xml`, `/ConsumableConfigDyn.xml`, `/ProductUsageDyn.xml`, `/ProductConfigDyn.xml`, dazu IPP `Get-Printer-Attributes`.
- **Finden:** `NsdManager` für `_ipp._tcp`, `_pdl-datastream._tcp`, `_printer._tcp` plus begrenzter Scan des /24-Netzes.
- **Scannen:** eSCL (`/eSCL/ScannerStatus`, `/eSCL/ScanJobs`, `NextDocument`).
- **PDF:** `android.graphics.pdf.PdfDocument`, Bilder werden auf 2200 px verkleinert.
- **Kein Netz nach außen:** Nur der Drucker im lokalen Netz wird angesprochen.

<details>
<summary>Selbst bauen</summary>

```bash
git clone https://github.com/zzu6404-crypto/tinta-printer.git
cd tinta-printer
gradle assembleDebug   # Gradle 8.7, JDK 17, Android SDK 34
```

Es liegt kein Gradle-Wrapper im Repo. Entweder `gradle` direkt nutzen oder einmal `gradle wrapper` ausführen, danach geht auch `./gradlew assembleDebug`.

Die APK liegt danach unter `app/build/outputs/apk/debug/app-debug.apk`.

Voraussetzungen: JDK 17, Android SDK 34. In GitHub Actions baut der Workflow `.github/workflows/release.yml` die APK bei jeder neuen Release und hängt sie an.

</details>

<details>
<summary>Projektbaum</summary>

```
app/src/main/java/com/tinta/printer/
  MainActivity.kt        Navigation und Sprachtabs
  ConnectFragment.kt     Drucker suchen und speichern
  HomeFragment.kt        Status, Schnellstart, Verlauf
  PrintFragment.kt       Fotos und PDF senden
  ScanFragment.kt        AirScan, Speichern, Teilen
  SettingsFragment.kt    Sprache, Drucker, Standardwerte
  HelpFragment.kt        Diagnose und Anleitungen
  Store.kt               Einstellungen und Verlauf lokal
  Lang.kt                Deutsch, English, العربية
  Paper.kt               Papierformate für PDF und IPP
  engine/                IPP, LEDM, mDNS, Scan, PDF
app/src/main/res/
  layout/                Bildschirme
  values/ values-en/ values-ar/   Texte
  drawable/              eigene Icons und Flächen
docs/                    Banner und Screenshots
```
</details>

## Grenzen und Hinweise

- **Kein echter Drucker im Test.** Tinta wurde gegen die dokumentierten Schnittstellen des M125nw gebaut (AirPrint/IPP, Port 9100, LEDM). Ob dein Gerät eine PDF über IPP annimmt, hängt von der Firmware ab. Wenn nicht, greift der Rohdruck auf Port 9100. Beides ist ehrlich als Fehler sichtbar, wenn es nicht klappt.
- **Scannen** ist bei diesem Modell über das Netz nicht vorgesehen. Die App versucht es und erklärt die Grenze.
- **Screenshots** kommen aus dem Emulator mit einem lokalen Testserver für den Status.
- Tinta ist ein eigenes Projekt. Keine Verbindung zu HP. HP, LaserJet und AirPrint gehören ihren Rechten.
- Lizenz: MIT, siehe [LICENSE](LICENSE).
