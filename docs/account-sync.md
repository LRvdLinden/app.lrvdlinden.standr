# Standr-account en synchronisatie (contract)

Dit is het contract tussen de Standr-server (Supabase, project alleen voor Standr), de iOS-app (iPhone, iPad, Watch via
de app), de Android-app en de website (standr.lrvdlinden.app/account/). Alle drie volgen exact deze tabellen, velden en
stappen. Het account is **optioneel**: zonder account werkt Standr zoals altijd (iOS: SwiftData + privé-iCloud,
Android: lokaal).

Bron van de server: `supabase/schema.sql`, `supabase/templates/`, workflow `.github/workflows/backend.yml`.

## 1. Publieke configuratie

| Naam | Waarde |
|---|---|
| Project-URL | `https://<ref>.supabase.co` (zie `supabase/public-config.json`, de workflow schrijft hem) |
| Anon key (publiek) | in `supabase/public-config.json` (`anon_key`) |

De anon key is openbaar en mag in de app-code en op de website staan. De service-role key komt **nooit** in een app,
site of repo. Elk verzoek stuurt de header `apikey: <anon key>`; na inloggen ook `Authorization: Bearer <access_token>`.

## 2. Inloggen (e-mail en wachtwoord, met bevestiging)

Alles via de Auth-API van Supabase (`<url>/auth/v1/...`). Geen eigen SDK nodig (gewone HTTPS-JSON); de officiële
SDK's mogen ook.

| Stap | Verzoek | Opmerking |
|---|---|---|
| Account maken | `POST /auth/v1/signup?redirect_to=https://standr.lrvdlinden.app/account/bevestigen/` body `{"email","password","data":{"first_name":"…","app":"ios"\|"android"\|"web","hp":""}}` | `hp` = honeypot: in de app een verborgen/niet-focusbaar veld "website" (leeg voor mensen). Is het gevuld: niets versturen en wel "Check je mail" tonen. De server weigert ook zelf (Auth-hook `standr_before_user_created`): honeypot, te veel aanmeldingen per netwerk (3 per uur, 10 per dag), wegwerpadressen. Antwoord bij succes zonder sessie (e-mail moet eerst bevestigd). |
| Bevestigen | link in de mail → `https://standr.lrvdlinden.app/account/bevestigen/?token_hash=…&type=signup` | De website bevestigt pas na een tik (`POST /auth/v1/verify {type, token_hash}`), zodat linkscanners de link niet opmaken. Daarna log je in de app in. |
| Inloggen | `POST /auth/v1/token?grant_type=password` body `{"email","password"}` | Antwoord: `access_token` (1 uur), `refresh_token`, `expires_in`, `user.id`, `user.email`. Fout `email_not_confirmed` → "Bevestig eerst je e-mailadres" + knop "Mail opnieuw sturen". |
| Mail opnieuw | `POST /auth/v1/resend` body `{"type":"signup","email"}` | Hoogstens één keer per minuut tonen. |
| Vernieuwen | `POST /auth/v1/token?grant_type=refresh_token` body `{"refresh_token"}` | Elke keer vóór sync als `access_token` binnen 60 s verloopt. Refresh-tokens draaien mee: bewaar steeds de nieuwe. |
| Wachtwoord vergeten | `POST /auth/v1/recover?redirect_to=https://standr.lrvdlinden.app/account/bevestigen/` body `{"email"}` | Altijd tonen "Als er een account is, staat er nu een mail in je inbox." De nieuwe keuze gebeurt op de website. |
| Uitloggen | `POST /auth/v1/logout` met Bearer | Tokens lokaal wissen; lokale gegevens blijven. |
| Account verwijderen | `POST /rest/v1/rpc/standr_delete_account` met Bearer, body `{}` → `{"ok":true}` | Verplicht in de app (Apple 5.1.1(v)): Instellingen › Account › Account verwijderen, met bevestiging. Wist alle rijen + het account op de server; lokale gegevens blijven. |

Opslag van tokens: iOS **Keychain** (account `standr.session`, met `access_token`, `refresh_token`, `expires_at`,
`user_id`, `email`), Android **EncryptedSharedPreferences**, website `localStorage` (`standr.session`; alleen op de
eigen pagina's, strikte CSP).

Wachtwoord: minstens 8 tekens. Onbevestigde accounts zonder gegevens verdwijnen na 48 uur.

## 3. Tabellen

Alle tabellen staan in schema `public`, hebben RLS (alleen de eigenaar: `user_id = auth.uid()`) en een kolom
`updated_at timestamptz` die **de server zet** (trigger, `now()` bij elke insert/update; wat de client stuurt wordt
genegeerd). Rijen met een `id` worden niet echt verwijderd: zet `deleted = true` (tombstone). Na 180 dagen ruimt de
server tombstones op. `user_id` vult de server zelf in (`default auth.uid()`); stuur hem niet mee.

Datums en tijden zijn ISO 8601 met tijdzone (`2026-12-12T13:09:00Z`). Bedragen en hoeveelheden zijn `double`.
Voorzieningen (`utility`): `stroom`, `gas`, `water`, `warmte`. Soort meting (`kind`): `stand`, `verbruik`,
`automatisch`. Invoer (`input_mode`): `stand`, `verbruik`, `automatisch`. Afrekening (`billing_mode`): `voorschot`,
`werkelijk`. Android gebruikt hoofdletters in enums: stuur en lees altijd de kleine letters hierboven.

### `standr_homes` (één rij per account, sleutel `user_id`)

| Kolom | Type | iOS (`Home`) | Android (`Home`) |
|---|---|---|---|
| user_id | uuid PK | – | – |
| postcode | text | postcode | postcode |
| house_number | text | houseNumber | houseNumber |
| street | text | street | street |
| city | text | city | city |
| province | text | province | province |
| grid_operator | text | gridOperator | gridOperator |
| water_company | text | waterCompany | waterCompany |
| heat_supplier | text | heatSupplier | heatSupplier |
| updated_at | timestamptz | – | – |

Upsert: `on_conflict=user_id`.

### `standr_utility_setups` (één rij per voorziening, sleutel `user_id` + `utility`)

| Kolom | Type | iOS (`UtilitySetup`) | Android (`UtilitySetup` + `BillingSettings`) |
|---|---|---|---|
| user_id | uuid | – | – |
| utility | text | utilityRaw | utility |
| is_active | bool | isActive | isActive |
| supplier_id | uuid null | supplierID | supplierId |
| input_mode | text | modeRaw | mode |
| billing_mode | text | billingModeRaw | billing.mode |
| billing_mode_chosen | bool | billingModeChosen | billing.modeChosen |
| advance_amount | double | advanceAmount | billing.advanceAmount |
| advances_per_year | int | advancesPerYear | billing.advancesPerYear |
| settlement_month | int (0–12, 0 = onbekend) | settlementMonth | billing.settlementMonth |
| combined_with_gas | bool | combinedWithGas | billing.combinedWithGas |
| updated_at | timestamptz | – | – |

Upsert: `on_conflict=user_id,utility`. Geen tombstones (een voorziening uitzetten = `is_active=false`).

### `standr_suppliers` (leveranciers en tarieven per jaar, ook de ingebouwde die de app als record aanmaakt)

| Kolom | Type | iOS / Android (`Supplier`) |
|---|---|---|
| id | uuid PK | id (zelfde UUID als lokaal) |
| user_id | uuid | – |
| name | text | name |
| utility | text | utilityRaw / utility |
| year | int | year |
| is_custom | bool | isCustom |
| is_dynamic | bool | isDynamic |
| unit_price | double | unitPrice |
| dynamic_markup | double | dynamicMarkup |
| energy_tax_per_unit | double | energyTaxPerUnit |
| extra_tax_per_unit | double | extraTaxPerUnit |
| fixed_per_year | double | fixedPerYear |
| grid_per_year | double | gridPerYear |
| meter_per_year | double | meterPerYear |
| rent_per_year | double | rentPerYear |
| reduction_per_year | double | reductionPerYear |
| note | text | note |
| deleted | bool | – |
| updated_at | timestamptz | – |

### `standr_readings` (meterstanden en verbruik, ook automatisch van Tibber en HomeWizard)

| Kolom | Type | iOS (`Reading`) | Android (`Reading`) |
|---|---|---|---|
| id | uuid PK | id | id |
| user_id | uuid | – | – |
| utility | text | utilityRaw | utility |
| kind | text | kindRaw | kind |
| date | timestamptz | date | date (ms → ISO) |
| period_start | timestamptz null | periodStart | periodStart |
| value | double | value | value |
| is_new_meter | bool | isNewMeter | isNewMeter |
| note | text | note (bv. "Tibber", "HomeWizard") | note |
| cost | double null | cost | cost |
| created_at | timestamptz | createdAt | (date als niets beters) |
| deleted | bool | – | – |
| updated_at | timestamptz | – | – |

### `standr_one_off_costs` (eenmalige kosten)

| Kolom | Type | iOS / Android (`OneOffCost`) |
|---|---|---|
| id | uuid PK | id |
| user_id | uuid | – |
| name | text | name |
| utility | text | utilityRaw / utility |
| amount | double | amount |
| date | timestamptz | date |
| deleted | bool | – |
| updated_at | timestamptz | – |

### Niet gesynchroniseerd

Apparaatinstellingen (weergave, herinneringstijd, meldingen), koppelingen (Tibber-token, HomeWizard-meters en
-tokens), de review- en welkomstvlaggen. Die blijven per toestel. Tibber- en HomeWizard-**metingen** gaan wel mee
(als `standr_readings`). Tibber haalt per toestel dezelfde dagen op en schrijft ze met dezelfde `period_start`;
apparaten met Tibber zoeken bij een binnenkomende automatische meting eerst een bestaande op `period_start` (zoals nu)
en nemen dan het `id` van de server over, zodat er geen dubbele dagen ontstaan.

## 4. Synchroniseren

PostgREST op `<url>/rest/v1/<tabel>`. Volgorde per ronde: **eerst pushen, dan pullen**. Tabellen in deze volgorde:
`standr_homes`, `standr_suppliers`, `standr_utility_setups`, `standr_readings`, `standr_one_off_costs`.

**Push** (alleen lokaal gewijzigde rijen sinds de vorige geslaagde push):

```
POST /rest/v1/standr_readings?on_conflict=id
Prefer: resolution=merge-duplicates,return=minimal
[ {"id":"…","utility":"water","kind":"stand","date":"…","value":612.48,"is_new_meter":false,"note":"HomeWizard","cost":null,"created_at":"…","deleted":false}, … ]
```

Hoogstens 500 rijen per verzoek. Lokaal verwijderen = rij pushen met `"deleted": true` (en lokaal weghalen nadat de
push gelukt is, of als tombstone bewaren tot dan). `standr_homes`: `on_conflict=user_id`; `standr_utility_setups`:
`on_conflict=user_id,utility`.

**Pull** per tabel, gepagineerd, vanaf de cursor `last_pull[tabel]` (begint leeg):

```
GET /rest/v1/standr_readings?select=*&updated_at=gte.<cursor>&order=updated_at.asc,id.asc&limit=1000&offset=<n>
```

- Zonder cursor: alles (zonder `updated_at`-filter).
- Neem de cursor 2 seconden terug (`cursor - 2s`) om rijen die op hetzelfde moment zijn opgeslagen niet te missen;
  dubbele rijen zijn onschuldig (zelfde `id`, gewoon overschrijven).
- Na de laatste pagina: `last_pull[tabel] = max(updated_at)` van wat binnenkwam (servertijd, nooit de klok van het
  toestel).
- `deleted = true` → lokaal verwijderen. Anders: lokaal invoegen of overschrijven op `id` (homes: één rij;
  setups: op `utility`).

**Conflicten**: laatste schrijver wint (de rij met de nieuwste server-`updated_at`). Omdat er eerst gepusht wordt,
overschrijft een pull nooit een lokale wijziging die nog niet verstuurd is: rijen die lokaal nog "vuil" zijn sla je bij
het pullen over tot ze gepusht zijn.

**Wanneer**: bij openen van de app, na elke lokale wijziging (2 s debounce), en op iOS/Android elke 15 minuten op de
voorgrond. De website pullt bij openen en na elke opslag, en schrijft direct (geen offline wachtrij).

**Lokaal bijhouden** (iOS en Android): per record een "vuil"-vlag of een lijst met gewijzigde id's per tabel
(`sync.dirty`), en per tabel `sync.lastPull.<tabel>`. Bij uitloggen: alles wissen behalve de lokale gegevens zelf.

## 5. Eerste keer inloggen op een toestel

1. Na inloggen: `GET` per tabel met `limit=1` (of `Prefer: count=exact`, `HEAD`) om te zien of het account al gegevens
   heeft.
2. Account leeg → alle lokale gegevens als "vuil" markeren en pushen.
3. Account heeft gegevens en het toestel ook → vraag:
   - **Samenvoegen** (standaard): alles pushen, daarna alles pullen. Dubbelingen (zelfde voorziening en datum en
     waarde) worden bij het pullen samengevoegd door het lokale record het server-`id` te geven.
   - **Account gebruiken**: lokale meterstanden, eenmalige kosten en eigen leveranciers op dit toestel weghalen en
     alles van het account pullen.
   - **Dit toestel gebruiken**: alles van het account als `deleted` markeren en daarna alles van dit toestel pushen.
4. Toestel leeg → alles pullen.

iOS: met iCloud aan synchroniseert SwiftData ook nog via iCloud; het account is dan een tweede weg. Records hebben
op beide wegen hetzelfde `id`, dus dat geeft geen dubbelingen.

## 6. Website (standr.lrvdlinden.app/account/)

Leest en schrijft dezelfde tabellen direct via PostgREST met het access-token. Kosten op de website zijn een
eenvoudige indicatie (verbruik × tarief + vaste kosten per maand) en staan als "indicatief" gemarkeerd; de apps
rekenen het precies uit.
