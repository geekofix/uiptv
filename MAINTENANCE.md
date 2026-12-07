# MAINTENANCE — Projektstatus und Arbeitsweise

Diese Datei ist die verbindliche Referenz für alle Sitzungen (auch neue/andere Chat-Sitzungen).
Sie wird bei jeder relevanten Änderung aktualisiert.

## Ziel des Projekts

Die **exakte Version v0.1.11 (Release 11, „Legacy-GUI")** von UIPTV behutsam weiterentwickeln:
neue Features, kleine Code-Verbesserungen, Bugfixes.

**Nicht** Ziel:

- kein Rebranding
- keine Übernahme der 1.x-UI/-Struktur von Upstream (die gilt als zu träge, mehr Klicks, unübersichtlich)
- **niemals** Merges vom Upstream-`main` (steht auf 1.1.1, neues Design)
- Versionen/Releases/Veröffentlichungen nur auf ausdrückliche Anweisung des Nutzers
- Repo-Sichtbarkeit nicht eigenständig ändern

## Basis und Branches

| Branch | Rolle | Regel |
|---|---|---|
| `baseline-0.1.11` | **BASIS** — exakt Tag `v0.1.11` (Commit `20660bf`) plus nur die pacman-Bau-Skripte | **Darf nie überschrieben, gelöscht oder inhaltlich verändert werden.** Keine Feature-Commits hier. |
| `dev-0.1.11` | **Standard- und Arbeitsbranch** — alle Weiterentwicklungen | Features/Fixes hier committen; basiert auf `baseline-0.1.11` |
| `main` | Upstream-Zustand (1.1.1, neues Design) | Nur Referenz. Nicht anfassen. |

Gelöschte Altlasten (2026-11-25): `legacy` und `legacy-dev` (Upstream-Legacy-Linie). Sie zeigten auf
KDE/Wayland einen leeren linken Navigationsbereich (Reiter wurden unsichtbar gezeichnet, Ursache nie
geklärt; auch JavaFX-Pin auf 26.0.1 half nicht). Nutzer-Entscheidung: zurück auf exakte 0.1.11-Basis.
Die Commits existieren weiterhin im Original-Upstream (xixogo5105/uiptv, Branch `legacy`) und im
Git-Verlauf, falls je ein einzelner Fix zurückportiert werden soll.

## Installation (CachyOS / Arch / pacman)

GitHub Actions baut bei jedem Push auf `baseline-0.1.11`/`dev-0.1.11` automatisch:

- **`UIPTV-0.1.11-pacman`** → natives Arch-Paket (`uiptv-…pkg.tar.zst`)
  - Installation: `sudo pacman -U uiptv-…pkg.tar.zst`
  - Deinstallation: `sudo pacman -R uiptv`
  - App: Menüeintrag „UIPTV" oder Befehl `uiptv`; Programm liegt in `/opt/uiptv`
- Relevant ist der Workflow **„Baseline 0.1.11 Arch package"** (`.github/workflows/baseline-arch.yml`).
- Downloads (Artifacts) laufen nach **1 Tag** ab (Einstellung `ARTIFACT_RETENTION_DAYS`). Falls abgelaufen:
Workflow per `workflow_dispatch` (Reiter Actions → Run workflow) neu anstoßen.

Nutzerdaten (Datenbank etc.) liegen unter `~/.config/uiptv` (bzw. `~/uiptv` je nach Setup)

## Bisherige Historie (chronologisch)

1. `legacy`/`legacy-dev`-Struktur auf Basis des Upstream-Legacy-Zweigs aufgebaut → GUI-Problem auf
   KDE/Wayland (linke Reiterspalte leer) → verworfen, Branches gelöscht.
2. Arch-Paketbau etabliert: `scripts/arch/PKGBUILD` + Workflow; .pkg.tar.zst wird aus dem
   jpackage-APP_IMAGE in einem `archlinux:base-devel`-Container mit makepkg gepackt.
   Wichtige Lehre: makepkg akzeptiert **keine Verzeichnisse** in source=() — App-Image wird per
   `${startdir}` eingelesen.
3. `baseline-0.1.11` erstellt (Tag v0.1.11 + Paketbau-Skripte separiert), Nutzer hat das Paket
   installiert, alte Datenbank übernommen: **Funktioniert vollständig wie die frühere debtap-Installation.**

4. **Feature „Pin 1–5“ (Version 0.1.12, in Arbeit):** 5 farbige Pin-Stufen pro Account
   (Pin 1 = rot wie alter Pin, 2 = blau, 3 = grün, 4 = orange, 5 = violett), ersetzt die einzelne
   „Pin Account on Top“-Checkbox durch 5 Checkboxen (nur eine aktiv). Account-Tab erhält eine
   Tab-Leiste „All | 1–5“ (optisch wie die Kategorie-Tabs rechts); Zahlen-Reiter filtern nach
   Pin-Farbe; Sortierung pro Reiter, Standard A–Z; alte rote Pins werden automatisch Pin 1.
   DB: neue Spalte `Account.pinLevel` (Migration 0198).

5. **Feature „Standard-Importnamen + Account Info" (Version 0.1.13):** Importe heißen künftig
   `name (0001)` (Leerzeichen, vierstellig, beide Protokolle). Umbenennung erfolgt NICHT mehr automatisch
   beim Start, sondern manuell per Terminal-Befehl `uiptv -names` (mit Fortschrittsanzeige; beendet sich
   ohne GUI-Start).
   Update 2026-11-26: Der eigene Hauptreiter „Account Info" wurde WIEDER ENTFERNT (Nutzer-Wunsch); die
   Infos stehen nur noch im Account-Tab unten im „Kontoinformationen"-Panel. Account-Daten (Status,
   Ablaufdatum, Profil-JSON) werden NUR beim Import bzw. Cache-Reload abgerufen und in der DB
   (`AccountInfo`) gecacht — NIEMALS beim bloßen Anklicken eines Accounts. Das Panel liest nur aus
   der DB; die vier Zählwerte (Live/VOD/Serien/Kategorien) sind ebenfalls in `AccountInfo` gespeichert
   (Spalten liveCount/vodCount/seriesCount/categoriesCount, Migrationen 0199–0202; `-1`/NULL = noch nie
   gezählt → Anzeige „-„) und werden NUR beim Cache-Reload bzw. Import aktualisiert (persistiert in
   `ReloadCachePopup.reloadSingleAccount`); beim Klick wird nur noch der kleine AccountInfo-Datensatz
   gelesen — nichts gezählt, keine Server-Anfrage. Für Xtream ruft der Cache-Reload jetzt zusätzlich einmal `player_api`
   (user_info) ab und speichert Ablaufdatum (exp_date) + Status + Profil-JSON — damit steht auch für
   Xtream das Expiry Date im Panel.

6. **Channel-Liste: Tooltip + horizontales Scrollen (Version 0.1.13, VOM NUTZER BESTÄTIGT):** In der
   Senderliste (ganz rechts) zeigt ein Tooltip bei Berührung den vollständigen Sendernamen (max ~420px
   breit, mit Umbruch). Die Spalte bemisst sich an der längsten gemessenen Zeile + 20 % Scrollpuffer;
   passt alles ins Fenster, füllt die Spalte die Breite aus (keine Trennlinie), sonst erscheint die
   horizontale Scrollleiste. Wichtiger Fix auf dem Weg: die Zellen löschten ihren eigenen Zellen-Text
   nicht (setText(null) fehlte) — eine zweite, überlagerte Textebene schnitt die Namen an fester Stelle
   mit „…“ ab, deshalb halfen frühere Breiten-Änderungen nicht.

7. **Kontextmenü „Pin“ in der Account-Liste (Version 0.1.13):** Rechtsklick auf markierte Accounts
   (Mehrfachauswahl möglich) → Menü „Pin“ → „Pin 1“ bis „Pin 5“ oder „Pin entfernen“: alle markierten
   Accounts erhalten die gewählte Pin-Stufe bzw. keinen Pin. Notwendig, weil bei Mehrfachauswahl im
   Account-Tab nur der zuerst angeklickte Account im Formular erscheint.

8. **Nachbesserungen (Version 0.1.13, Nutzer-Feedback-Runde 2+3):** a) Kontoinfos-Panel aktualisiert sich
   NUN WIRKLICH automatisch: `AccountInfoService.save` benachrichtigt Listener, `ManageAccountUI` horcht
   darauf (Grund für den vorherigen Fehlschlag: der Reload-Popup-Callback lief nur beim Löschen von Accounts).
   b) Backfill der Zählwerte nutzt jetzt 4 gruppierte Sammel-Abfragen (je eine für ALLE Accounts) statt 4
   Abfragen pro Account — auch auf einer 7-GB-DB in Sekunden statt Minuten; der Backfill läuft STILL und
   wird komplett übersprungen, wenn keine Account-Zahlen fehlen (kein Flackern der Account-Info-Anzeige
   mehr, keine Abfragen bei jedem Start). c) Senderliste: passt die Spalte an die Viewport-Breite an,
   solange der längste Name hineinpasst (keine Trennlinie/leerer Bereich mehr); erst wenn der längste Name
   breiter ist, wird die Spalte namenslang und die horizontale Scrollleiste kommt. Die Breitenmessung
   nutzt jetzt das aktive Theme-Stylesheet inkl. UI-Zoom, damit die längsten Namen wirklich vollständig
   hineinpassen.

9. **Reload-Fehler-Dialog neu (Version 0.1.13):** Das Popup bei globalen Abruf-Fehlern ist neu gebaut:
   „Carry On“ wurde ENTFERNT (lud bei toten Portalen stur Kategorie für Kategorie und endete trotzdem in
   Fehlern). Der Dialog ist jetzt schmal (~560 px), Text oben, darunter die Buttons untereinander in voller
   Breite, je mit seiner Checkbox darunter: „Als schlecht markieren & Weiter“, Domänen-Variante (falls
   verfügbar), ganz unten „Stop all“. Neben beiden Mark-Bad-Optionen
   gibt es je eine Checkbox „Für alle weiteren Fehler übernehmen“ — ist sie gesetzt, gelten weitere
   Fehler-Popups des gesamten Durchlaufs automatisch (sichtbar als Logzeile im Reload-Fenster), ohne
   Nachfragen. „Stop all“ ohne Checkbox. Schließen mit X/Esc = Stop all. „Mark Bad & Next“ ist der
   Standard-Button (Enter).
   ZUSÄTZLICH: Wird das Reload-Fenster per X geschlossen, läuft der Durchlauf im Hintergrund weiter; die
   Popup-Instanz samt Zustand bleibt erhalten. Der Button „Reload-Status anzeigen“ im Tab „Import Bulk Accounts“
   öffnet IMMER das letzte Reload-Fenster samt vollem Zustand (auch wenn der Durchlauf schon beendet ist);
   existiert noch keins, öffnet er ein normales neues Popup. Kontextmenü „Reload Cache“ und der Button im
   Account-Tab öffnen bei laufendem Durchlauf dasselbe Fenster, sonst ein neues mit aktueller Auswahl.

10. **Cache-/DB-Hygiene (Version 0.1.13):** a) Kontextmenü der Account-Liste: neuer Eintrag „Delete Cache“,
   wirkt auf alle markierten Accounts (mit Bestätigungsdialog und Hintergrund-Ausführung). b) BUGFIX Account-Löschung:
   `AccountService.deleteAccountData` löschte VOD/Serien-Kanäle und -Kategorien (VodChannelDb, SeriesChannelDb,
   VodCategoryDb, SeriesCategoryDb) NIE und beim Live-Category-Filter blieben Zeilen anderer accountType übrig —
   die uiptv.db wuchs daher dauerhaft weiter. Jetzt werden alle Cache-Tabellen des Accounts geleert.
   c) SQLite gibt Dateigröße nur per VACUUM frei — neue Klasse `DatabaseMaintenance` führt nach Account-Löschung
   und Cache-Löschung (debounced, im Hintergrund) ein VACUUM aus, damit die Datei real schrumpft. VACUUM-Fehler
   werden nur geloggt (best-effort, nie blockierend).

11. **Export Log, Ablauf-Indikator, README-Disclaimer (Version 0.1.13):** a) Im Reload-Popup neben „Copy Log“
   neuer Button „Export Log“: speichert denselben Text als Datei, Dateiname vorgefertigt als
   `uiptv_export_log_YYYY_MM_DD_HH_MM_SS.txt` (Zeitstempel = Moment des Speicherns). b) Account-Spalte:
   Accountnamen werden AMBER gefärbt, wenn das Ablaufdatum ≤ 7 Tage entfernt ist, ROT bei bereits abgelaufen
   (Datenbasis: gecachtes AccountInfo.expireDate, Auswertung beim Refresh); Tooltip mit dem Ablaufdatum auf dem
   Namen. KEIN Backup-Mechanismus eingebaut (Nutzer-Entscheidung: Backup manuell, weil er selbst über die
   Notwendigkeit entscheiden will). c) README um Abschnitt „Purpose and disclaimer“ ergänzt: Schulungsprojekt,
   keine Inhalte/Playlists, Nutzung auf eigene Gefahr ohne Gewähr, Einhaltung der Gesetze des jeweiligen Landes,
   keine Verantwortung für Nutzung durch Dritte.

12. **Namenskorrektur „Xtream“ (Version 0.1.13):** Der Ökosystem-Begriff ist Xtream (von stream), der
   Upstream-Autor schrieb historisch „Xtreme“. Alle NUTZER-SICHTBAREN Texte wurden auf „Xtream“ korrigiert:
   Accounttyp-Anzeige „Xtream API“, Import-Modus-Combo, Logs, Fehlermeldungen, alle 28 Übersetzungsdateien,
   README (inkl. Formulierung „It supports Xtream, Stalker Portal, M3U, and RSS …“). I interne Java-Klassennamen
   (XtremeParser, XtremeCredentialsJson, MODE_XTREME-Konstante etc.) und i18n-Schlüssel (Kleinschreibung
   „xtreme…“) bleiben unverändert — kein Risiko, kein Renewame-Aufwand. Repo-Topics konnte der Agent nicht
   setzen (403, fehlende Admin-Rechte der Integration) — Nutzer setzt sie selbst; statt „xtreme“ bitte
   „xtream-codes“ verwenden (wie bei IPTVNator).

13. **BUGFIX „Failed: Unable to execute query“ bei Xtream-Reloads (Version 0.1.13):** Ursache war das in
   Runde 10 eingebaute VACUUM: Der Trigger hing an `ConfigurationService.clearCache`, was von den Reloadern
   MITTLERWEILE im Reload aufgerufen wird — das exklusive VACUUM lief also parallel zu den Kanal-Schreibvorgängen
   und brachte sie auf einer 7-GB-DB hinter den 10-s-Busy-Timeout („Unable to execute query“). Fixes:
   a) VACUUM wird NUR noch nach abgeschlossenen Aktionen getriggert — nach Ende des kompletten Reload-Durchlaufs,
   nach expliziten Cache-Löschungen (Kontextmenü/Settings-Button) und nach Account-Löschungen — plus 8 s Ruhephase.
   b) `persistAccountInfoCounts` ist best-effort (try/catch + Log) und kann einen Reload nie mehr fehlschlagen lassen.
   c) Reload-Fehlertexte zeigen jetzt die SQLite-Ursache statt der generischen Wrapper-Meldung
   („Failed: [SQLITE_BUSY] database is locked“ o. ä.), damit künftige Fehler sofort diagnostizierbar sind.

14. **Import-Namensschema, Duplikat-Schutz, Clean Accounts (Version 0.1.13):** a) Der M3U-Import vergab
   Legacy-Namen `host (1)`, `host (10)` — `UiptUtils.getUniqueNameFromUrl` übershen in der Umbenenn-Runde;
   jetzt 4-stellig (`host (0001)`). b) „Group Accounts“ ist default AB (manuell zuschaltbar); gruppierte
   Accounts behalten bewusst den nackten Server-Namen ohne Klammer (kennzeichnet gruppierte Einträge).
   c) Individual-Importe prüfen Vorhandensein: Stalker = Server+MAC, Xtream = Server+Username+Passwort,
   M3U = identischer Pfad; existierende werden übersprungen und nach dem Import als Liste gemeldet
   (Alert mit Namen; Annahme nicht in den Reload-Windows-Status — das kommt mit dem geplanten
   Gruppierungs-Rework). d) NEU „Clean Accounts“ (Settings → „Account Maintenance“): Popup normalisiert
   Kontennamen (wie `uiptv -names`) und löscht echte Dupletten (gleiche Kriterien wie c; NICHT nach
   Namen), inkl. Fortschrittsbalken, Restzeitschätzung, Log, Copy/Export Log, „Stop nach aktuellem
   Schritt“; am Ende VACUUM (debounced). Behalten wird jeweils der zuerst angelegte Account.

15. **BUGFIX Namens-Normalisierung (Version 0.1.13, Nutzer-Feedback):** Warum `uiptv -names` und Clean Accounts
   „renamed: 0“ meldeten, obwohl `(1)`-Einträge existierten: Der Algorithmus behielt die Originalnummer suffixierter
   Konten; kollidierte das formatierte Ziel (z. B. `(0001)` existiert bereits), wurde das Umbenennen STILL
   übersprungen — `(1)` konnte so nie repariert werden. Neu: kollidierende Legacy-Suffixe erhalten die nächste freie
   Nummer; nackte (gruppierte) Konten werden NICHT mehr nummeriert (behalten bewusst den nackten Namen); Matching
   toleriert Leerzeichen am Rand/im Namen. `de.test.eu (0030) -> de.test.eu (0029)` im Clean-Popup war KEIN Rename,
   sondern die Dupletten-Löschung (gelöscht: (0030), behalten: (0029)) — Dupletten-Erkennung funktioniert also.

16. **Duplikat-Werkzeuge (Version 0.1.13):** a) Terminal: `uiptv -duplicates` entfernt exakte Dupletten
   (Stalker Server+MAC inkl. MAC-Liste, Xtream Server+Zugangsdaten inkl. Credentials-JSON, M3U identischer
   Pfad) mit Fortschrittsanzeige; `uiptv -names` bleibt unverändert. b) Settings → „Account Maintenance“ hat
   jetzt ZWEI Buttons: „Clean Accounts“ (Namen normalisieren + Dupletten, wie bisher) und „Clear Duplicates“
   (nur Dupletten); beide nutzen dasselbe Popup (Fortschritt, Restzeit, Copy/Export Log, Stop nach aktuellem
   Schritt, abschließendes debounced VACUUM). c) Import-Duplikat-Schutz vergleicht jetzt auch MAC-Listen und
   Xtream-Credentials-JSON (nicht nur primäre Werte).

17. **BUGFIX SQLITE_BUSY beim Duplikate-Entfernen + Startverzögerung (Version 0.1.13):** Wie beim Reload-Problem
   hing ein VACUUM-Trigger IN `deleteAccountData` — jedes gelöschte Duplikat startete das exklusive VACUUM,
   die Folge-Löschungen liefen in den Lock („[SQLITE_BUSY] database is locked“), der Lauf starb (Terminal:
   Stacktrace/Exit; Popup: Fortschritt/Restzeit stand still, weil der Hintergrundthread tot war — kein
   Fehler im UI). Fixes: a) VACUUM nur noch am ENDE von Lösch-Batches (Kontextmenü-Löschloop, Delete-Account-
   Task, deleteAll, Cleanups — Letzteres war schon korrekt). b) Cleanup verzeiht Einzel-Fehler („FAILED: …“-Logzeile)
   und läuft weiter. c) Das gelegentliche Aufhängen nach dem ERSTEN Duplikat war genau dieser Lock-Tod.
   Die 10–15 s Startverzögerung war sehr wahrscheinlich das vom abgestürzten Lauf hinterlassene große WAL-File,
   das beim App-Start zurückgespielt wurde — nach einem sauberen Cleanup-Durchlauf prüfen.

18. **Expiry-Pin (Version 0.1.13):** Automatischer „Uhr-Pin“ (Level 6, nur automatisch vergebbar — die Pin-
   Checkboxen im Account-Formular bleiben 1–5) für Konten, die binnen 7 Tagen ablaufen oder bereits abgelaufen
   sind. Account-Spalte: sechster Reiter mit Uhr-Symbol (⏰) filtert Level 6; in der Zeile erscheint statt des
   Pin-Symbols eine rote Uhr. Auslöser: a) Terminal `uiptv -expiry` (Fortschritt + „expiry pin changed: …“),
   b) Settings → Account Maintenance → „Pin Expiring Accounts“ (dritter Button, geteiltes Popup mit
   Fortschritt/Restzeit/Copy/Export Log). Lauf: liest nur die winzige AccountInfo-Tabelle (1 Zeile/Konto) —
   auch bei 7-GB-DB in Sekundenbruchteilen bis wenigen Sekunden fertig; die Kanal-Tabellen werden NICHT
   berührt. Kollisions-Schutz: manuelle Pins 1–5 werden nie geändert; Speichern eines Uhr-Pin-Kontos im
   Account-Formular behält Level 6, wenn kein manueller Pin gewählt wurde; „Unpin“ im Kontextmenü setzt 0
   (nächster Scan pinnt ggf. wieder); erneutes Pinnen/Entpinnen läuft über den Scan.
   d) Der Scan läuft zusätzlich automatisch EINMAL beim App-Start (Daemon-Thread nach Tab-Initialisierung,
   still im Hintergrund, best-effort — Ausführung wie der manuelle Scan, nur ohne UI-Popup).
   e) Die Terminal-Befehle `-names`/`-duplicates`/`-expiry` sind Strg+C-sicher: ein Shutdown-Hook
   (TerminalInterruptGuard) wartet auf das Ende des aktuellen Kontos (max. 30 s, Logzeile
   „interrupted, exiting after the current account“) und beendet dann sauber; SQLite-Transaktionen
   garantieren, dass die DB auch bei Abbruch konsistent bleibt.

19. **Kontextmenü-Verify (Version 0.1.13):** „Verify“-Untermenü in der Account-Spalte (Rechtsklick) für
   Stalker- und Xtream-Konten, wirksam auf alle markierten Konten. Untermenü-Einträge = Verzögerungswahl
   (1 s – 30 min, Standard 10 s, wie im Settings-Verify). Ablauf pro Konto: alle MACs (Stalker) bzw. alle
   Username/Passwort-Kombinationen (Xtream, auch Gruppen-JSON) werden LIVE geprüft — Stalker wie bisher
   (Handshake + Kategorieabruf), Xtream NEU über player_api user_info (echter Login-Test, NICHT das
   gecachte Ablaufdatum; auth=0 bzw. HTTP 401/403 = INVALID). Anzeige im ProgressDialog wie Settings-Verify
   (Titel „Verifying Accounts...“), mit Kopfzeile pro Konto und Expiry/Status-Infozeilen. NEU: getrenntes
   „Server Status“-Fenster rechts im Dialog (erscheint nur bei Fehlern) mit Meldung + Kontoname +
   MAC/user:pass — Server nicht erreichbar/HTTP-Fehler wird als [ERROR] geloggt (Balkensegment amber statt
   rot/grün), damit „kurzzeitig down“ von „abgelaufen“ unterscheidbar ist. SERVER-MERKEN pro Lauf: Ein
   serverbezogener Fehler (unreichbar, Connection Reset, Timeout, HTTP 404, kaputte JSON-Antwort) markiert
   den Server für den Rest des Laufs — weitere MACs/Kombos desselben Servers werden sofort als „Skipped“
   geloggt (amber, ohne erneutes Warten); NICHT gemerkt werden Invalid/HTTP 401/403 (kontospezifisch).
   Verify-Timeout 10 s (statt 30 s Standard). Jede FEHLGESCHLAGENE Prüfung
   (INVALID oder Server-Fehler) erscheint rechts als Zeile mit CHECKBOX; „Delete Selected“-Button unten
   rechts löscht die angehakten KONTEN nach Bestätigung, danach VACUUM (identisch für Stalker und Xtream;
   der frühere automatische Lösch-Dialog am Ende wurde durch die Checkbox-Auswahl ersetzt — kein Ausschluss
   mehr bei gemischten Fehlern, Entscheidung liegt beim Nutzer). Dialog: 900×620, NICHT-modal (App bleibt
   während langsamer Server-Tests nutzbar), Copy/Export-Buttons pro Bereich (Dateinamen uiptv_verify_log_*
   bzw. uiptv_verify_status_* mit Zeitstempel), Verify-Anfragen mit 10 s Timeout; Fehler-Kategorien-Gruppierung
   (errorCategory: Connect timed out / Connection refused / Reset / Network unreachable / DNS resolution failed /
   HTTP xxx / JSON), Kopf-Checkbox je Kategorie mit Tooltip-Empfehlung (Delete/Retry/Wait/VPN), Auto-Scroll nur
   wenn unten gepinnt, Select All + Delete Selected (Löschen nach Bestätigung + VACUUM).
   Kern: `AccountVerificationService` (CredentialCheck-Record mit valid/serverError/errorMessage),
   `XtremeParser.fetchUserInfo` (mit RequestOptions), ProgressDialog.addProblemEntry/addErrorResult.

20. **VPN-Tag beim Bulk-Import (Version 0.1.14):** In Settings → Import Bulk Accounts unter „Start verification
   after parsing“ eine „VPN“-Checkbox + 3-Zeichen-Textfeld (Länderkürzel, z. B. US/USA). Angewählt erhält jeder
   importierte Account den Zusatz „ (VPN)“ bzw. „ (VPN: US)“ HINTER der vierstelligen Nummer — z. B.
   „anonym.com (0012) (VPN: US)“; alphabetische Sortierbarkeit bleibt erhalten. Nummernvergabe läuft im
   eigenen Namensraum (Nummern werden mit Suffix geprüft, Kollisionen mit ungetaggten Konten unmöglich);
   gilt für Stalker, Xtream und M3U sowie für gruppierte Imports (nackter Servername + Suffix). Duplikat-
   Erkennung unverändert (Server+MAC bzw. Server+Credentials bzw. Pfad). Suffix wird beim Clear zurückgesetzt.
   `uiptv -names` fasst getaggte Namen nicht an (matchSuffix erkennt (NNNN) am Ende nicht → wird als „nackt“
   übersprungen). Kern: AccountParser.setAccountNameSuffix, TextParserService.saveBulkAccounts-Überladung,
   ParseMultipleAccountUI.resolveVpnNameSuffix, UiptUtils.getUniqueNameFromUrl(url, suffix).

21. **Verify-Verbesserung 0.1.14 (Teil a) — Kategorie „Expired (API)“ (Version 0.1.14):** Xtream-Konten,
   deren player_api mit auth=0 antwortet, ABER user_info mit exp_date oder status=expired liefert, werden
   im Verify nicht mehr als „Result: Invalid“ mit Lösch-Empfehlung geführt, sondern als eigene Kategorie
   „Expired (API)“ (Gnadenfrist-Fall: API meldet abgelaufen, Streams laufen oft noch). Neues Feld `expired`
   am CredentialCheck-Record; errorCategory ergänzt („[expired (api)]“ → „Expired (API)“);
   ProgressDialog.adviceForCategory mit eigenem Tooltip (verifyAdviceExpired: Empfehlung, vor dem Löschen
   den Stream zu testen — KEIN Delete-Tooltip). Log-Zeile über manageResultExpiredApi („Result: [EXPIRED (API)]“).
   i18n: neue Keys manageResultExpiredApi + verifyAdviceExpired in messages.properties, _en, _en_GB, _de_DE
   (UTF-8, Doppelpunkte escaped, Em-Dash direkt; keine bestehenden Zeilen geändert). Balken-Segment bleibt
   rot (Login abgelehnt); Löschen weiterhin nur manuell über Checkboxen. Kern: AccountVerificationService
   (isXtremeExpiredAccount, CredentialCheck.expired), AccountListUI Verify-Zweig, ProgressDialog.adviceForCategory.

    **Teil b) Parallelisierung (max. 5 Server gleichzeitig):** Verify prüft markierte Konten nun mit bis zu
    5 festen Workern (ExecutorService) statt sequenziell. Konten werden vorab nach SERVER gruppiert (Schlüssel:
    Hostname kleingeschrieben, Schema/Port ignoriert — wie sp_checker _server_key, AccountListUI.verificationServerKey)
    und per Round-Robin abgearbeitet: NIE zwei Tests gleichzeitig gegen denselben Server; ein freier Worker rückt
    immer beim nächsten ANDEREN Server nach (wait/notify-Scheduler, claimNextAccount). Das bestehende Server-Merken
    (failedServers in AccountVerificationService) gilt weiterhin pro Server und ist jetzt synchronized (Threads).
    Ist ein Server tot/defekt, werden nur dessen Rest-Konten als „Skipped“ verbucht — alle anderen Server laufen
    parallel weiter. HTTP 429 (Rate Limit): betroffenes Konto wird als eigene Kategorie „HTTP 429“ verbucht
    (Tooltip verifyAdviceRateLimit: rate limit, try later — andere Konten nicht betroffen), markiert den Server NICHT
    als failed, kein automatischer Retry, der Rest läuft weiter. Threadsicherheit: SegmentedProgressBar.currentIndex
    ist jetzt AtomicInteger (addResult/addErrorResult aus 5 Threads). Log-Zeilen interleaven — deshalb führen die
    „Verifying (x/n)“-Zeilen jetzt den Kontonamen (neuer Key verifyCheckProgress in messages.properties/_en/_en_GB/_de_DE).
    Stop/Cancel erreicht alle Worker über das bestehende AtomicBoolean; laufende Checks dürfen auslaufen (max. 10 s).
    Auto-Scroll (isPinnedToBottom) unverändert; Pause-Uhr zeigt bei parallelen Konten den zuletzt gestarteten Countdown
    (kosmetisch, jeder Worker pausiert nur zwischen den eigenen Checks). Kern: AccountListUI.runParallelVerification/
    claimNextAccount/verifyAccountChecks, AccountVerificationService (synchronized, isRateLimited), SegmentedProgressBar.

    **Teil c) Echter Stream-Test („Streams active (expired)“):** Im Verify-Dialog neue Checkbox „Test streams (rejected logins)“
    (ProgressDialog unten, Standard AN; in ManageAccountUI-MAC-Verify ausgeblendet — dort eigene Logik). Läuft nur, wenn der
    LOGIN abgelehnt wurde (auth=0, HTTP 401/403, Stalker-Handshake versagt/Kategorien leer) — Valid-Konten kosten keine
    Zeit. Ablauf: ersten Live-Kanal holen (Xtream: get_live_streams → direkte Stream-URL via XtremeParser
    buildXtremeStreamUrl — Account-Modus wird für den Test auf itv erzwungen; Stalker: get_all_channels → erster Kanal →
    StalkerPortalPlayerService create_link mit Kandidaten, Fallback auf die einfache cmd-URL, „ffmpeg “-Präfix entfernt,
    Referer-Header = ServerPortalUrl/URL) und vom Stream die ersten ~2 KB lesen; HTTP 200/206 + ≥1 Byte = Stream liefert.
    Kurze Timeouts: 6 s connect / 5 s read (STREAM_TEST_REQUEST_OPTIONS, eigener Options-Satz, liest KEINEN Body vorab).
    DREI Stufen: 1) Valid (Login OK, unverändert), 2) NEU „Streams active (expired)“ — Login abgelehnt, Stream liefert
    Daten → eigene Kategorie mit Tooltip verifyAdviceStreamsActive („API expired but streams still deliver data — do
    not delete yet“), KEIN Löschen-Tooltip, 3) „Result: Invalid“ — Login UND Stream tot → löschbar (Löschen bleibt
    manuell). Mit aktivem Stream-Test werden API-expired Konten mit totem Stream als Invalid geführt (Gewissheit), mit
    abgeschaltetem Test gilt weiter die Baustein-1-Kategorie „Expired (API)“. Log-Zeilen je Test: verifyStreamTestActive
    („Stream test: first live channel delivers data“) bzw. verifyStreamTestDead; Segment-Balken unverändert (Gesamtzahl
    weiterhin vorab korrekt — Stream-Tests erzeugen KEINE eigenen Segmente). Neue i18n-Keys: verifyStreamTestCheckbox,
    manageResultStreamsActive, verifyAdviceStreamsActive, verifyStreamTestActive, verifyStreamTestDead (4 Dateien).
    Kern: AccountVerificationService.verifyAccount(account, withStreamTest), testXtremeStream/testStalkerStream/
    firstStalkerLiveChannel/resolveStalkerStreamUrl/deliversStreamData, CredentialCheck.streamsActive,
    AccountListUI.verifyAccountChecks (Stufen-Logik), ProgressDialog (Checkbox + Tooltip-Case).

    **Teil d) Gruppierter Copy/Export des Server-Status:** Copy Log und Export Log im Server-Status-Bereich des
    Verify-Dialogs geben jetzt exakt die gruppierte Struktur aus, die im Fenster sichtbar ist — je Kategorie eine
    Überschriftenzeile „Kategorie (Anzahl)“ (z. B. „Result: Invalid (4)“), darunter eingerückt die Kontozeilen
    „Konto — Label“. Vorher wurde eine flache Liste ohne Gruppen kopiert, sodass einzelne Stati schwer zu finden
    waren. Das große Verifying-Log (uiptv_verify_log_*) bleibt unverändert; Reload-Accounts-Cache-Dialoge sind
    unberührt. Kern: ProgressDialog.buildGroupedStatusText, StatusGroup.entryTexts, Copy/Export-Buttons mit
    Supplier statt fixer Zeilenliste.

    **Teil e) Gruppen ein-/ausklappen:** Jede Kategorie-Überschrift im Server-Status hat einen kleinen Minus/Plus-Button
    (links vor der Kopf-Checkbox, Tooltip verifyToggleGroup, CSS-Klasse status-group-toggle), der die Konto-Einträge
    der Gruppe ein- und ausklappt — lange Kategorien lassen sich zusammenfalten, Kopfzeile mit Anzahl bleibt sichtbar.
    Copy/Export gibt weiterhin ALLE Einträge gruppiert aus, unabhängig vom Klappzustand. Kern:
    ProgressDialog.createStatusGroup (ToggleButton), application.css (.status-group-toggle).

22. **Drei UI-Fixes (Version 0.1.14):** (a) Bulk-Import-Checkbox „Convert M3U to Xtream (where possible)“ zeigte
    wörtlich den i18n-Key („autoWherePossibleConvertM3UToXtreame“), weil der Code noch den alten Key mit der
    „Xtreme“-Schreibweise nutzte, während die i18n-Dateien den korrigierten Key „…ToXtream“ enthalten — Code
    jetzt auf den korrigierten Key gestellt (Funktion der Box war nie geändert, nur die Anzeige war kaputt).
    (b) Account-Spalten-Sortierung: Start-Default bleibt alphabetisch aufsteigend; Klick-Zyklus = aufsteigend →
    absteigend → Einfügereihenfolge. Der dritte Modus (DEFAULT) sortiert wieder mit originalOrder (Reihenfolge aus
    AccountResolver.resolveAccounts = Einfügereihenfolge) statt Namens-Vergleich — Gepinnte oben, gruppiert nach
    Pin-Level 5→1, innerhalb eines Levels nach Einfügereihenfolge (wie Original v0.1.11 mit PinToTop+originalOrder).
    (c) NEU Tab neben dem Uhrtab (📥-Glyph, Tooltip accountListLastImportTab „Konten des letzten Imports“):
    zeigt ausschließlich die beim LETZTEN Import NEU erstellten Konten; jeder Import (ein oder hundert Konten)
    überschreibt die Liste komplett. Registry ist IN-MEMORY (nach App-Neustart leer bis zum nächsten Import) —
    Persistenz als möglicher Folgeschritt notiert. Kern: LastImportRegistry (set/contains, threadsicher),
    TextParserService.saveBulkAccounts registriert die neu erstellten Konten, AccountListUI (lastImportTab +
    applyAccountOrdering-Filter), AccountResolver.LAST_IMPORT_GLYPH. HINWEIS: Die versehentlich entfernte
    Überschrift „## Aktuell offene Punkte / ToDos“ ist hiermit wiederhergestellt.

23. **Popup-Größendeckelung (Version 0.1.14):** Bestätigungs-/Info-Dialoge, die viele Konten auflisten (Bulk-Löschung,
    „alle Konten existieren bereits“ beim Import), wuchsen mit dem Inhalt unbegrenzt — das Popup ragte über den
    Bildschirm hinaus und die Buttons waren nicht mehr erreichbar. Alle Alerts (Info/Bestätigung/Fehler aus
    UIptvAlert) bekommen jetzt: Inhaltstext mit Umbruch (wrapText, max. 540 px breit) in einem SCROLLBEREICH
    (max. 540×320 px, vertikal scrollbar, kein horizontaler Balken) UND zusätzlich eine harte Deckelung des
    Dialog-Panels gegen die Bildschirmgrenzen (90 % der primären Screen-Bounds). Kurze Meldungen bleiben unverändert
    kompakt, lange Listen scrollbar — Buttons immer sichtbar. Kern: UIptvAlert.constrainAlertContent.
    HINWEIS Follow-up (gleicher Tag): Erste Version griff NICHT — DialogPane.getContent() ist null, wenn der Text
    über den Alert-Konstruktor (contentText) gesetzt wurde; die Deckelung lief ins Leere. Fix: Text wird jetzt
    explizit als umgebrochenes Label im gedeckelten ScrollPane als Content-Knoten gesetzt (718d2550).

24. **Xtream-Group-Anpassung (Version 0.1.14):** Ziel: Group-Konten (mehrere User:Pass-Kombis in EINEM Account,
   xtremeCredentialsJson) genauso bedienbar wie Stalker-MACs. IST aus Vorarbeit (0.1.13-Sitzungen, undokumentiert):
   ManageAccountUI hat bereits xtremeUsername-Combo + „Manage“-Link + XtremeCredentialsManagementPopup (Liste mit
   User/Pass-Feldern, Add/Remove, Standard setzen) + Persistenz via saveAccount/applyXtremeCredentialsToAccount;
   Verify testet weiterhin ALLE Kombis.
    **Teil a) Dropdown zeigt Username\:Password (Klartext, Nutzer-Entscheidung — die generischen Felder zeigen es
    sowieso):** Vorher zeigte das Combo nur den Usernamen — mehrdeutig bei gleichem User mit verschiedenen
    Passwörtern, und man sah nicht, was ausgewählt ist. Jetzt zeigt das Dropdown jede Kombi als „user:pass“,
    Auswahl/Default/Seed/Save lösen über den vollen Schlüssel (user+pass) auf (nicht mehr per Username).
    Neuer i18n-Prompt-Key manageXtremeAccountComboPrompt („Username\:Password“ bzw. deutsch) — getrennt vom
    gemeinsamen manageUserNamePrompt des Username-Felds. Kern: ManageAccountUI.xtremeCredentialDisplayKey,
    resolveXtremeCredentialByDisplayKey, handleXtremeUsernameSelection, refreshXtremeUsernameItems.

    **Teil b) Verwaltungs-Popup auf MAC-Popup-Niveau gebracht:** XtremeCredentialsManagementPopup: NEU Verify-Button
    (prüft angewählte oder alle Kombis per player_api user_info im Hintergrund-Thread, 10 s Timeout; pro Zeile Status
    + Ablaufdatum mit farbigen Indikatoren wie beim MAC-Popup, auth=0 → „Expired“); Liste zeigt jetzt Username\:Password
    im Klartext; Default-Flag wird pro ENTRY getragen (statt mehrdeutig per Username — Duplikat-User mit verschiedenen
    Passwörtern bleiben unterscheidbar); Fenstertitel korrekt i18n (autoManageXtremeCredentials, behebt „Xtreme“-Tippfehler
    im Titel); alle 4 bisher hartcodierten Meldungen als i18n-Keys (xtremeCredentials*). Popup erhält baseAccount
    (für Verify-Probes); bestehender Unit-Test (XtremeCredentialsManagementPopupTest) angepasst und grün.

    **Teil c) Konsistenz — aktive Kombi wird genutzt:** applyXtremeCredentialsToAccount schrieb bisher IMMER die
    Default-Kombi als Account-Username/Password in die DB, selbst wenn im Dropdown eine andere gewählt war —
    damit wäre die Dropdown-Auswahl für Cache-Reload und Playback wirkungslos gewesen. Jetzt wird die GEWÄHLTE Kombi
    als aktive persistiert (Default == aktiv; Reload des Kontos markiert die aktive Kombi und wählt sie im Dropdown
    vor). Reload/EPG/Playback nutzen unverändert account.getUsername/getPassword aus der DB = aktive Kombi; Verify
    testet weiterhin ALLE Kombis. Kern: ManageAccountUI.applyXtremeCredentialsToAccount (activeEntry), Popup
    saveAndClose (per-entry isDefault).

    **Teil d) Group-Checkbox für M3U→Xtream-Konvertierung im Import:** Im Import-Modus „M3U Playlists“ gab es die
    Convert-Checkbox (get.php-Links → Xtream), aber jedes konvertierte Konto wurde EINZELN gespeichert. NEU zweite
    Checkbox „Group converted Xtream accounts by server“ (deutsch: „Konvertierte Xtream-Konten nach Server gruppieren“,
    Key autoGroupConvertedM3uToXtreme, nur im M3U-Modus sichtbar): konvertierte Konten werden pro Server-Hostname in
    EIN Group-Konto mit Credentials-Liste gemerged — exakt wie die Xtream-Bulk-Gruppierung, inkl. Merge in ein
    bestehendes Group-Konto desselben Hosts (Kombis werden ergänzt, Duplikate still übersprungen). Namen = Hostname +
    evtl. VPN-Suffix, identisch zu Xtream-Groups → Konvertierung und Xtream-Import landen im selben Konto. Ohne Haken
    bleibt alles wie bisher (einzelne Konten); reine M3U-URLs ohne get.php bleiben immer einzelne M3U-Konten. Kern:
    M3uParser.savePlaylists/groupConvertedXtremeAccount/mergeCredentials, ParseMultipleAccountUI.updateCheckboxesVisibility.

    **Teil e) Verify-Link neben Manage für Xtream-Konten:** Bei Stalker zeigt die Konto-Zeile in Settings → Accounts
    „Verify | Manage“ für die MAC-Liste; Xtream hatte nur „Manage“. Jetzt identische Leiste für Xtream: „Verify“ testet
    JEDE Username:Password-Kombi des Kontos per player_api user_info (10 s Timeout, Fortschrittsdialog mit Pause-Option,
    Stream-Test-Checkbox ausgeblendet), Log pro Kombi mit Gültigkeit + Ablaufdatum + Status (auth=0 → „Expired").
    Ergebnis-Fluss exakt wie MAC-Verify: alle gültig → Erfolgsmeldung; ALLE ungültig → Konto-Löschanfrage; teilweise
    ungültig → Liste der ungültigen Kombis + Frage, sie aus dem Konto zu entfernen (Default-Kombi ungültig → Hinweis,
    erster gültiger wird neuer Standard; Entfernen aktualisiert Dropdown + speichert). Neue i18n-Keys
    xtremeNoCredentialsToVerify, autoAllXtremeCredentialsValid, xtremeNoValidCredentialsFoundDeleteAccount,
    manageFoundInvalidXtremeCredentials, manageDefaultXtremeCredentialInvalidAndWillBeRemoved,
    manageDeleteInvalidXtremeCredentialsQuestion (4 Dateien). Kern: ManageAccountUI.verifyXtremeCredentials/
    verifySingleXtremeCredential/handleXtremeVerificationResults, xtremeUsernameContainer (Verify|Manage).

25. **Bulk-Import: Duplikat-Prüfung schnell + stabil (Version 0.1.14, 2026-12):** Nutzer-Report: Beim Import sehr
    vieler Test-Konten dauerte die Duplikat-Prüfung ewig und die App crashte mit „nicht genügend Speicher“.
    Ursachen: (a) JEDE Duplikat-Abfrage und jeder Unique-Name-Wurf schlug per Einzel-Query in der DB nach —
    findExistingAccount probiert pro Zeile bis zu 20 nummerierte Namens-Varianten („host (0001)“…) — bei tausenden
    Import-Zeilen also zehntausende Verbindungen/Queries; (b) das Duplikat-Popup setzte die GESAMTE Liste (bei
    Zehntausenden Namen) in ein einziges Label → OutOfMemory. Fixes (d2bb6e3f + 4e88d0f9): (a) TextParserService
    lädt einmalig ALLE Konten in eine Name→Account-Map; Duplikat-Suche, Unique-Namen und Group-Merges laufen gegen
    die Map (gespeicherte Konten werden nachgetragen) — DB-Queries nur noch pro Save; M3uParser bekam denselben
    Provider/Saver-Konstruktor wie Stalker/Xtreme-Parser und eigene Unique-Name-Schleife ohne DB-Zugriff.
    (b) Duplikat-Popup zeigt NUR die ANZAHL („{0} bereits vorhandene Konten wurden übersprungen — sie wurden nicht
    importiert“, Key importSkippedDuplicatesCount) — Namenslisten im Popup haben keinen Nutzen (Duplikate werden eh
    übersprungen) und crashen bei Zehntausenden als Riesen-Label; die vollständige Liste geht ins App-Log (3c343624;
    zwischenstand mit 500er-Kappung wurde direkt durch die reine Zählanzeige ersetzt). Ablauf unverändert: Duplikat-Popup → „Konten geparst“-Meldung → Verify-/
    Reload-Popup mit den NEUEN Konten. Kern: TextParserService.saveBulkAccounts (Map-Index),
    M3uParser(provider/saver), ParseMultipleAccountUI.summarizeDuplicatesForPopup.

26. **Verify-Popup: Löschen schließt den Dialog (Version 0.1.14, 2026-12):** Nutzer-Report: Nach „Select all“ +
    „Delete“ im Verify-Server-Status sah es so aus, als würde alles gelöscht — kurz darauf war das Popup aber wieder
    aktiv und Delete erneut drückbar. Ursache: Die Hintergrund-Verifizierung lief WEITER, fügte laufend neue Status-
    Einträge hinzu, und die bereits gelöschten Konten blieben als Checkboxen stehen — Delete wurde wieder frei und
    wirkte, als hätte der erste Klick nicht gegriffen. Fix (e03d022f): Nach BESTÄTIGTEM Löschen wird die Verifizierung
    gestoppt (stopRequested), der Dialog als abgeschlossen markiert und GESCHLOSSEN — ein Delete-Klick genügt,
    übrig bleibt nur das Reload-Status-Popup zum Selberschließen. Kern: AccountListUI.deleteVerifiedAccounts
    (jetzt mit progressDialog + stopRequested), handleVerifyAccounts-Callback.

    KORREKTUR (gleicher Tag): Der Nutzer-Report betraf NICHT das Verify-Popup, sondern das „Delete Problematic
    Accounts“-Popup aus dem ReloadCachePopup (erscheint nach Import/Reload für BAD/YELLOW-Konten, Select all + roter
    Delete). Dessen Bestätigungs-Alert („wirklich löschen?“) hatte KEINEN Owner — der Alert wurde aber vom
    APPLICATION-MODALen Popup blockiert: das YES kam nie an, es wurde GARNICHTS gelöscht, das Popup blieb aktiv und
    Delete war immer wieder drückbar (155baf30). Fix: Alert gehört jetzt dem Popup (initOwner), Delete-Button wird
    während der Bestätigung deaktiviert, Löschfehler werden pro Konto geloggt statt still abzubrechen, und nach
    bestätigtem Löschen schließt das Popup garantiert (finally) — ein Delete-Klick löscht alle markierten Konten.

27. **Automatisches VACUUM entfernt — nur noch manuell per Terminal (Version 0.1.14, 2026-12):** VACUUM setzt ein
    EXKLUSIVES Lock auf die gesamte SQLite-DB; das Hintergrund-Vacuum nach Löschungen kollidierte zeitweise mit
    Importen/Reloads („database is locked“, vermutliche Ursache der sporadischen Import-Fehler). Nutzer-Entscheidung:
    komplette Entfernung aus der App (alle requestVacuumAsync-Aufrufe + Klasse DatabaseMaintenance gelöscht, 7a95f00b).
    Aufräumen ist jetzt MANTELLE WARTUNG per Terminal, App vorher schließen (DB-Pfad: Standard ~/uiptv.db bzw.
    Pfad aus der Config-Datei): `sqlite3 ~/uiptv.db 'VACUUM;'` — optional danach `sqlite3 ~/uiptv.db
    'PRAGMA wal_checkpoint(TRUNCATE);'` und `sqlite3 ~/uiptv.db 'PRAGMA integrity_check;'`.
    VACUUM bringt nur Dateigröße, keine Integrität — selten nötig, z. B. nach Groß-Löschungen.

28. **NEU Terminal-Befehl `uiptv -portals` (Version 0.1.14, 2026-12):** Exportiert ALLE unique Stalker-Portal-Server
    in die Datei `~/stalker_portals.txt` — alphabetisch aufsteigend sortiert, jedes Portal genau EINMAL (egal wie
    viele Konten/MACs es gibt). Servername = Host aus der Account-URL inkl. Port (z. B. „portal.example.com\:8080“,
    ohne Schema; gleiches Portal ohne expliziten Port → nur Host); Fallback: Accountname ohne „ (NNNN)“-Suffix.
    Ausgabe am Ende: Anzahl Stalker-Konten + Anzahl unique Portale + Dateipfad. Startet keine GUI. Kern: Main.java
    (-portals, portalServerName). Ad-hoc-Alternative per sqlite3: SELECT DISTINCT … aus Account WHERE type=
    'STALKER_PORTAL' (Name-Basis müsste man sich dort selbst zuschneiden — der Befehl ist komfortabler).

29. **Suchleisten-Filterbefehle in der Account-Liste (Version 0.1.14, 2026-12):** Eingabe mit `!`-Prefix in der
    Suchleiste filtert nach Kanalanzahl (mindestens N): `!live 20000` → nur Konten mit ≥ 20000 Live-TV-Sendern;
    `!vod N` bzw. `!series N` analog, zusätzlich `!categories N` (Kategorie-Anzahl, Nutzer-Wunsch — oft der aussagekräftigere Filter; fca4ff7e). Quelle: AccountInfo.liveCount/vodCount/seriesCount (DB-Cache, beim Cache-Reload
    befüllt) — Filtern ist instant und offline. Konten ohne bekannte Zähler (nie gecacht/geloaded) oder mit 0
    scheinen im Filter nicht auf; unbekannte !-Befehle fallen auf die normale Textsuche zurück; Suchfeld leeren
    (oder Klick ins Feld leert es wie bisher) → wieder alles sichtbar. Kombinierbar mit dem Typ-Menü (Stalker/Xtream/…).
    Kern: SearchableFilterableTableView.filterByAccountType (Command-Parsing im Predicate),
    AccountListUI.AccountItem.applyInfoCounts + refreshExpiryIndicators (Zähler je Konto einmalig laden).
    **Teil b) Inhalts-Suche (8bc2dd53):** TEXT-Argument statt Zahl schaltet auf Inhaltssuche um: `!categories sweden`
    → nur Konten mit einer Kategorie, die „sweden“ enthält; `!channel NPO 1 HD` → nur Konten mit einem Live-Kanal,
    der „npo 1 hd“ enthält (Groß-/Kleinschreibung egal, Teilstring-Match). Zahl bleibt Zähler-Filter — damit sind
    `!categories` mit Zahl und Text klar unterscheidbar, ein zweites Prefix ist nicht nötig. Performance: Kategorie-
    Suche ist klein/schnell; Kanal-Suche scannt die Channel-Tabelle einmal pro Begriff → läuft im HINTERGRUND-Thread
    (Liste bleibt erst leer, bis Ergebnis da), Ergebnisse werden im Speicher gecacht (ContentSearchService, max 64
    Einträge). Kern: ContentSearchService, CategoryDb.findAccountIdsWithCategoryTitle, ChannelDb.findAccountIdsWithChannelName,
    SearchableFilterableTableView.startContentSearch.

30. **BUGFIX Legacy „username:password“ in Xtream-Username (Version 0.1.14, 2026-12):** Nutzer-Report: Xtream-Importe
    liefen auf „Network error“; im Account stand unter Username „user:pass“ statt nur „user“. Ursache: Ältere Fork-
    Versionen (vor der XtremeCredentialsJson-Umstellung) speicherten die Kombination im Username-Feld; diese alten
    Konten blieben bestehen, und NEUE gruppierte Importe mergen per Host-Name in genau diese kaputten Konten — der
    kombinierte Username wurde also übernommen und hielt sich ewig. Fix (681f1f7b): Heilung beim LESEN und SPEICHERN —
    XtremeCredentialsJson.parse repariert jeden Entry, AccountService.applySessionToken (läuft bei jedem
    getById/getAll) und sanitizeXtremeCredentials (jeder save) splitten den Account-Username, wenn der Teil nach dem
    LETZTEN Doppelpunkt exakt dem Passwort entspricht (keine False Positives bei normalen Usernamen). Kaputte
    Bestandskonten heilen damit automatisch und bleibend (nächster save persistiert); Username-Format wieder wie im
    Original: Username = nur Username, Password = nur Passwort. Verify-/Gruppierungs-Features bleiben unverändert.
    Unit-Tests: repairLegacyCombinedUsernameSplitsUserPass, parseRepairsLegacyCombinedEntryUsername.
    **Teil b) Reload/Import mit kaputten Request-URLs (34e063db):** trotz a) blieb „Network error“ beim Reload — zwei weitere Ursachen,
    per Vergleich mit dem ORIGINAL (origin/main = Upstream) bestätigt: 1) Xtream-Konten speichern die VOLLSTÄNDIGE get.php-URL
    (inkl. Query) als Konto-URL; die Player-API-Basis-Strippung entfernte nur „player_api.php“, NICHT aber „get.php?username=…&password=…“
    → jede Reload-Anfrage lief auf „…get.php?username=…/player_api.php?username=…“ → Network error (Verify nutzt andere Account-Objekte,
    deshalb lief es dort). Fix: normalizeBaseUrl (ui.XtremeParser) stript jetzt auch get.php — heilt ALLE Bestandskonten unabhängig
    vom URL-Inhalt. 2) Der Xtream-Parser zog Credentials aus losen Label-Regexes, die den Rest des Query-Strings verschluckten
    (Original hat dieselbe Schwäche!); jetzt werden get.php-Query-Parameter VOR den Labels ausgewertet (inkl. Splitting von
    username=USER:PASS), Label-Regexes stoppen an „&“, unlabeled „user:pass“-Tokens werden gesplittet, M3U-Konvertierung splittet
    den kombinierten Username-Parameter. Verhalten damit wie im Original (Username nur Username, Passwort nur Passwort,
    Basis + getrennte Credentials) — nur robuster gegenüber get.php-Links im Xtream-Modus.
    **Teil c) DER Network-Error-Beweis (0db059e3):** Nutzer baute per A/B-Test einen Pacman vom Original-0.1.11-Stand
    (Branch baseline-0.1.11-ab, identischer Code) — dort lief der Reload SAUBER, in unserer Version nicht. Der einzig
    reale Unterschied in der REQUEST-SEQUENZ: XtremeApiCacheReloader.reloadCache rief VOR der Kategorien-Abfrage
    XtremeParser.refreshAccountInfo(account) auf — ein ZUSÄTZLICHER player_api-Request exakt vor dem Kategorien-Request
    (im Nutzer-Log sichtbar: erst „action=“, dann „action=get_live_categories“ + Fehler). Xtream-Panels blocken/
    limitieren zwei sofortige Abfragen mit denselben Zugangsdaten (Rate-Limiting) → Kategorien-Request scheiterte.
    Fix: Aufruf entfernt — der Reload schickt exakt die Requests wie 0.1.11. Konto-Infos werden weiterhin aktualisiert
    beim Öffnen eines Kontos in Settings (refreshAccountInfoAsync) und beim Verify. LEHRE: scheinbar „identischer“ Code
    kann durch NUR EINEN zusätzlichen Request in der Sequenz anderes Laufzeitverhalten zeigen — A/B-Tests des Nutzers
    beats statischer Diff. KORREKTUR: Die Refresh-Account-Info-Theorie war NICHT die (Haupt-)Ursache — der echte Killer
    war Eintrag 31 (NPE), siehe dort.

31. **DER Reload-Killer: NPE bei null-Request-Options (357b5a04, Version 0.1.14, 2026-12):** Nutzer-Log-Beweis: „Cannot invoke
    HttpUtil$RequestOptions.readBody() because options is null“ — jede Xtream-Kanal-Abfrage (Global Lookup + ALLE Kategorie-
    Fetches) crashte mit NPE, BEVOR die Serverantwort gelesen wurde. Ursache: Das Verify-Feature führte einen Options-
    Parameter durch die Xtream-Request-Kette; ohne eigene Timeouts wird null durchgereicht, und HttpUtil.sendRequest
    dereferenzierte options im Response-Handler ungeschützt (nur buildRequest hatte einen null-Guard). 0.1.11 hatte den
    Parameter nicht (4-arg sendRequest → defaults). Erklärung für das verwirrende Bild: Kategorien kamen aus dem CACHE
    (kein Netz-Request, deshalb „93 Categories“ ok), der ERSTE echte Request (Global Lookup) knallte — Verify selbst war
    nie betroffen (übergibt immer eigene 10-s-Options). Fix: null-Guard in HttpUtil.sendRequest → RequestOptions.defaults()
    — die GANZE Bugklasse ist damit für alle Aufrufer beseitigt. LEHREN: (a) „byte-identischer Diff“-Aussagen sind wertlos,
    wenn man den Laufzeit-Beweis des Nutzers ignoriert — Nutzer-Log SOFORT auswerten statt Theorien; (b) beim Nachrüsten
    von Parametern durch bestehende Ketten müssen ALLE Übergabestellen null-sicher sein; (c) Ursachen-Anzeige
    (rootMessage + HTTP-Status-Logging) hätte diesen Bug in Minuten enthüllt — Diagnose-Logging zuerst einbauen.

32. **Verify entschärft: Stream-Tests raus, Kaskade aus, Timeouts angepasst (14d1e4f3, Version 0.1.14, 2026-12):**
    Nutzer-Entscheidung nach der Network-Error-Odyssee:
    a) **Stream-Tests ENTFERNT/DEAKTIVIERT** (Checkbox im Verify-Dialog weg, immer „false“): Stream-Probes können Server
    ins Rate-Limiting treiben UND liefern False Positives — viele Server spielen zuerst ein kurzes Intro-Video, ein
    „erfolgreicher“ Streamtest beweist also nichts über echte Sender. WIEDER EINBAUEN (Code bleibt erhalten, nur
    deaktiviert): AccountListUI.handleVerifyAccounts → `boolean withStreamTest = progressDialog.isStreamTestSelected();`
    + `progressDialog.setStreamTestVisible(true);` statt der False-Stubs; ProgressDialog-Konstruktor: die drei
    setVisible/setManaged(false)-Zeilen an der streamTestCheckBox entfernen. Test-Logik: AccountVerificationService.
    testStalkerStream/testXtremeStream(+STREAM_TEST_*-Optionen) — unangetastet vorhanden.
    b) **Server-Ausschluss-Kaskade DEAKTIVIERT:** markServerFailed ist ein dokumentierter No-Op — ein einzelner
    (transienter) Fehler übersprang bisher ALLE weiteren Konten/Kombis desselben Servers (funktionsfähige Konten
    wurden ungeprüft übersprungen). WIEDER EINBAUEN: in AccountVerificationService.markServerFailed die markierte Zeile
    `failedServers.add(account.getUrl());` wieder aktivieren (isServerKnownFailed-Prüfungen laufen dann wieder).
    c) **Timeouts:** Verify 10 s → 15 s (VERIFY_TIMEOUT_SECONDS); Default/Reload 30 s → 20 s (HttpUtil.
    DEFAULT_TIMEOUT_SECONDS, per Property `uiptv.http.timeout.seconds` weiter übersteuerbar).

33. **Früh-Abbruch im Kategorie-Fallback (865c6c1a, Version 0.1.14, 2026-12):** Nutzer-Report: Bei manchen Panels scheitert
    der Global Lookup UND jede einzelne Kategorie-Abfrage mit HTTP 404 (Panel liefert keine Kanäle pro Kategorie — z. B.
    testaccounts.to, 114 Kategorien). Der Fallback lief trotzdem alle Kategorien einzeln ab (Minuten Zeitverlust +
    114 sinnlose Requests). Fix: Nach 5 AUFEINANDERFOLGENDEN fehlgeschlagenen Kategorie-Fetches bricht die Schleife ab
    (Log: „Aborting the category fetch after 5 consecutive failed requests …“); Erfolge setzen den Zähler zurück —
    verstreute Einzelfehler lösen den Abbruch NICHT aus. Der Lauf endet danach ehrlich als Fehler (Kanäle nicht ladbar),
    aber in Sekunden statt Minuten. Kern: XtremeApiCacheReloader.fetchChannelsByCategory (MAX_CONSECUTIVE_CATEGORY_FAILURES).

34. **Fehlerursachen-gerechter Kategorie-Fallback (319157d3 + 09454004, Version 0.1.14, 2026-12):** Nutzer-Logs zeigten zwei
    weitere Failure-Muster: a) „Connection reset“ (Server blockt/überlastet — Abbruchmeldung behauptete fälschlich „liefert
    keine Kanäle pro Kategorie“) und b) „Connect to … failed / timed out“ (Server GANZ unerreichbar). Fixes: Die Abbruch-
    meldung nennt jetzt die ECHTE Ursache; zwischen Fehlern wächst die Pause (Backoff 300 ms → max 3 s, gibt gedrosselten
    Servern Erholungsraum); VERBINDUNGS-Fehler (connect timed out/failed, refused, unknown host, no route to host) brechen
    SOFORT nach dem ersten Fehlschlag ab (Server-weites Problem, weitere Kategorie-Versuche sinnlos) — HTTP-Fehler (404 etc.,
    potenziell kategorie-spezifisch) behalten das 5-in-Folge-Budget mit Reset bei Erfolg. Hinweis Nutzer-Frage: Die im Log
    angezeigte Kategoriezahl („Live TV Categories: 470“) kann aus dem CACHE stammen, wenn der Server unerreichbar ist —
    die Liste dient dann nur als Abfrageplan. CORE: XtremeApiCacheReloader.fetchChannelsByCategory, isConnectionLevelFailure,
    categoryFetchPauseMs.

35. **Rückbau: 0.1.11-Entscheidungsdialog bei Global-Lookup-Fehler WIEDER HERGESTELLT (0ad41c8b, Version 0.1.14, 2026-12):**
    Nutzer-Report (zutreffend): In 0.1.11 öffnete der Global-Lookup-Fehlschlag SOFORT den Entscheidungsdialog — „Mark Bad &
    Next“ beendete das Konto ohne JEDE Kategorie-Abfrage, nur „Carry On“ startete den Kategorie-Fallback. Mein Entfernen
    des Triggers (ee34c37a) ließ den Fallback stattdessen erst 5 Kategorien gegen 404 rennen, bevor der Abbruch kam — ein
    spürbarer Verhaltensunterschied zu 0.1.11. Der Trigger ist exakt wiederhergestellt; der „Carry On“-Pfad behält die
    Abbruch-Verbesserungen (5-in-Folge-Budget, Backoff, Sofortabbruch bei Verbindungsfehlern). Wichtig fürs Verständnis:
    Konten mit M3U→Xtream-Konvertierung von Panels ohne get_live_streams-Unterstützung (nur get.php) scheitern IMMER am
    Xtream-Reload — solche Anbieter besser als M3U-Typ importieren (Konvertier-Haken weg) oder im Dialog Mark Bad wählen.

## Aktuell offene Punkte / ToDos

- [x] Feature-Wunsch 1: Pin 1–5 mit Unterreitern im Account-Tab — umgesetzt in 0.1.12,
      vom Nutzer bestätigt (inkl. Fix: Pin-Reiterleiste bleibt beim Öffnen eines Accounts sichtbar)
- [x] Doku-Runde: README für den Fork neu geschrieben (Credit an Original-Autor/SPC, Hinweis auf
      die optisch andere Upstream-1.x-Linie, eigene Install-/Build-/Branch-Abschnitte);
      LICENSE um eigene Copyright-Zeile ergänzt; Upstream-Übersetzungs-Aufruf entfernt
- [x] branch protection für `baseline-0.1.11` aktiviert (2026-11-25):
      Branch per „Lock branch“ + „Do not allow bypassing the above settings“
      vollständig schreibgeschützt; dev-0.1.11 mit Standard-Einstellungen (nicht löschbar
      über UI-Regel abgedeckt, Force-Push nicht erlaubt).
      BITTE: nichts an dieser Konfiguration ändern.
- [ ] Repo ist ein öffentlicher Fork; Privatstellung nur über GitHub-Support („detach fork") möglich —
      bewusst vorerst akzeptiert (Nutzer-Entscheidung, „Option 2")
- [ ] Artifact-Aufbewahrung aktuell 1 Tag — auf Wunsch erhöhen
- [x] Verify-Verbesserung 0.1.14: alle 3 Bausteinen umgesetzt — (a) ERLEDIGT (Eintrag 21),
      (b) ERLEDIGT (Eintrag 21 Teil b), (c) ERLEDIGT (Eintrag 21 Teil c); Nutzer-Test mit echten
      ablaufenden Konten steht noch aus (Kategorie-Anzeige, Tempo/Interleaving, Stream-Test-Stufen).
- [ ] „Letzter Import“-Tab: aktuell in-memory (nach Neustart leer) — auf Wunsch persistieren (DB/Config).
- [ ] Stream-Test-Feinschliff nach Nutzer-Test: evtl. eigene Balken-Segmente für Stream-Tests und/oder
      Pause-Uhr bei Parallelbetrieb ausblenden (siehe Eintrag 21 Teil b/c);
      (c) echter Stream-Test: bei abgelehntem Login ersten Live-Kanal öffnen, ~2 KB lesen
      (Vorbild sp_checker stream_test_one; Xtream via buildXtremeStreamUrl, Stalker via
      StalkerPortalPlayerService create_link mit Fallback) → Stufen Valid / Streams active (expired) /
      Invalid. Detaillierter Prompt mit allen Infos existiert beim Nutzer (2026-11-28).

## Arbeitstechnik (Verbindlich!)

- Vor jedem Arbeitsschritt Repo-Zustand prüfen (`git status`, Branch, `MAINTENANCE.md` lesen)
- Kleine, prüfbare Schritte; pro Änderung ein Commit (Messages auf Englisch: was + warum)
- Backports aus dem Upstream (`xixogo5105/uiptv`, Branches `legacy`/`main`) nur **einzeln** und nur,
  wenn sie zur 0.1.11-Struktur passen; niemals ganze Zweige mergen
- Nach jedem Build: `sudo pacman -U …` Installation durch Nutzer; nur bei bestätigtem „funktioniert"
  gilt ein Schritt als abgeschlossen
- Diese Datei am Ende jeder Sitzung auf den neuesten Stand bringen
