# StandrBeheer

Eigen beheer-app van Standr voor iPhone, iPad en Mac (native, geen Catalyst), naast de Standr-omgeving in LRbeheer en
het web-beheer op standr.lrvdlinden.app/beheer. Zelfde gegevens en dezelfde gedeelde beheer-inlog.

| | |
|---|---|
| Bundle-id | `app.lrvdlinden.standr.beheer` |
| Team | EU3UY476T6, automatisch ondertekenen |
| Minimaal | iOS/iPadOS 17, macOS 14 |
| Versie | 1.0.0, build in `make_project.py` (`BUILD`, eigen reeks, los van Standr) |

## Wat erin zit

- **Overzicht:** bezoekers (vandaag, 7, 30, 365 dagen), paginaweergaven, APK-downloads, App Store; grafiek per dag in
  Homey Insights-stijl (W · M · K · J); populairste pagina's, verwijzers, apparaten, Android (APK op de site), App Store Connect.
- **Meldingen:** bereik (iPhone, iPad, actieve Android-installaties), versies in gebruik, automatische update-meldingen
  aan/uit per platform, testmelding, handmatig bericht, geschiedenis met intrekken.
- **Tarieven (build 2):** de tarievencatalogus van het Standr-project (`standr_catalog`) per voorziening en jaar
  bekijken en aanpassen, leverancier toevoegen, jaar kopiëren (bv. 2026 → 2027), aan/uit (nooit verwijderen).
  Wijzigingen gelden voor nieuwe keuzes en voor gebruikers die het tarief nooit zelf aanpasten.
- **Accounts (build 3):** totalen (alle, bevestigd, nieuw 7 dagen, geblokkeerd), zoeken op e-mail of voornaam, filters
  (onbevestigd, geblokkeerd, actief 30 dagen) en per account e-mail, voornaam, aangemaakt, bevestigd, laatst ingelogd en
  meterstanden. Acties: wachtwoord-reset sturen (mail met link; nooit zelf een wachtwoord instellen), blokkeren/deblokkeren
  en verwijderen (e-mailadres overtypen; alle gegevens gaan mee).
- **Pushmelding (build 3):** *Nieuw Standr-account* (zonder e-mailadres), schakelaar in Instellingen → Meldingen; tik opent Accounts.
- **Instellingen:** vergrendelen met Face ID / Touch ID (op de Mac na 5 minuten niet voorop), Weergave
  (Automatisch/Licht/Donker), sessie en uitloggen, links, "Meer apps van de ontwikkelaar", versie en build.

`StandrBeheer/Standr/StandrStore.swift`, `StandrViews.swift`, `StandrCatalogView.swift` en `StandrAccountsView.swift` zijn overgenomen uit LRbeheer
(`LRvdLinden/app.lrvdlinden` → `beheer/LRbeheer/Environments/Standr/`). Verschillen: eigen `@main`, geen LRbeheer-shell,
`UserDefaults.standard`, eigen Keychain-service, `StatTile` in plaats van `BekendrTile`, `DayFormat` in plaats van
`BekendrStats.dayFormatter`, en Instellingen in het Meer-menu. **Houd beide gelijk:** een wijziging aan het
Standr-beheer gaat in LRbeheer, in deze app en in het web-beheer.

## Server

De centrale functie `lrbeheer` (Supabase-project van Tunr): `standr_login` (gedeelde inlog → token van 12 uur in de
sleutelhanger), `standr_stats`, `standr_push_overview`, `standr_push_settings`, `standr_push_test`, `standr_send`,
`standr_message_cancel`, en voor Tarieven `standr_catalog_list`, `standr_catalog_save`, `standr_catalog_copy_year`,
`standr_catalog_toggle`, voor Accounts `standr_accounts_list`, `standr_account_block`, `standr_account_reset`,
`standr_account_delete` (503 `not_configured` zolang het Standr-project niet aan lrbeheer gekoppeld is). De app stuurt geen `Origin`, net als LRbeheer. Een 401 op een meldingen-actie logt niet uit
als de sessie verder werkt (dan staat die actie nog niet op de server).

Pushmeldingen: na inloggen meldt de app zich aan met `standr_beheer_register` (device_id, APNs-token, sandbox,
platform, `kinds.account`; tabel `lrbeheer_standrbeheer_devices`). De cron van `lrbeheer` kijkt elke 5 minuten naar
nieuwe accounts in het Standr-project en stuurt *Nieuw Standr-account* naar het topic `app.lrvdlinden.standr.beheer`
(aan te passen met de function-secret `STANDRBEHEER_APNS_TOPIC`). Entitlements: `aps-environment` (iOS,
`Config/StandrBeheer-iOS.entitlements`) en `com.apple.developer.aps-environment` (Mac). In Xcode bij het App ID
Push Notifications aanzetten.

## Bouwen

```sh
python3 make_project.py     # na het wijzigen van BUILD of instellingen
python3 tools/make_strings.py   # na nieuwe vertalingen in tools/strings_en.json
```

Open `StandrBeheer.xcodeproj`, kies iPhone, iPad of "My Mac" en druk op Run.
