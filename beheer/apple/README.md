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
- **Instellingen:** vergrendelen met Face ID / Touch ID (op de Mac na 5 minuten niet voorop), Weergave
  (Automatisch/Licht/Donker), sessie en uitloggen, links, "Meer apps van de ontwikkelaar", versie en build.

`StandrBeheer/Standr/StandrStore.swift` en `StandrViews.swift` zijn overgenomen uit LRbeheer
(`LRvdLinden/app.lrvdlinden` → `beheer/LRbeheer/Environments/Standr/`). Verschillen: eigen `@main`, geen LRbeheer-shell,
`UserDefaults.standard`, eigen Keychain-service, `StatTile` in plaats van `BekendrTile`, `DayFormat` in plaats van
`BekendrStats.dayFormatter`, en Instellingen in het Meer-menu. **Houd beide gelijk:** een wijziging aan het
Standr-beheer gaat in LRbeheer, in deze app en in het web-beheer.

## Server

De centrale functie `lrbeheer` (Supabase-project van Tunr): `standr_login` (gedeelde inlog → token van 12 uur in de
sleutelhanger), `standr_stats`, `standr_push_overview`, `standr_push_settings`, `standr_push_test`, `standr_send`,
`standr_message_cancel`. De app stuurt geen `Origin`, net als LRbeheer. Een 401 op een meldingen-actie logt niet uit
als de sessie verder werkt (dan staat die actie nog niet op de server).

Pushmeldingen naar deze app zijn er (nog) niet: `lrbeheer` stuurt naar het topic van LRbeheer. Kan later met een eigen
registratie en het topic `app.lrvdlinden.standr.beheer`.

## Bouwen

```sh
python3 make_project.py     # na het wijzigen van BUILD of instellingen
python3 tools/make_strings.py   # na nieuwe vertalingen in tools/strings_en.json
```

Open `StandrBeheer.xcodeproj`, kies iPhone, iPad of "My Mac" en druk op Run.
