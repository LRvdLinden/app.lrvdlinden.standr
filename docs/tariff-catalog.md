# Tarievencatalogus van Standr (contract voor iOS, Android en website)

De ingebouwde leveranciers en tarieven staan op de Standr-server, zodat een nieuw tarief (of een nieuw jaar) zonder
app-update bij iedereen komt. **Bestaande gebruikers mag niets kapotgaan:** de server levert alleen sjablonen; wat een
gebruiker gekozen, aangepast of zelf gemaakt heeft, blijft altijd van de gebruiker.

## Server

Project: `https://njkdbcfiptrkgodvfgun.supabase.co` (anon key: `supabase/public-config.json`). Openbaar te lezen,
alleen de service role (beheer) schrijft.

### Tabel `public.standr_catalog`

| kolom | type | |
|---|---|---|
| `id` | text pk | `<utility>:<slug>:<year>`, bv. `stroom:tibber:2026`, `water:vitens:2027` (slug: kleine letters, niet-alfanumeriek → `-`) |
| `utility` | text | `stroom` \| `gas` \| `water` \| `warmte` |
| `name` | text | weergavenaam, gelijk aan de naam in de apps (bv. `Frank Energie`) |
| `year` | int | jaar waarvoor de tarieven gelden |
| `is_dynamic` | bool | dynamisch contract |
| `supports_tibber` | bool | Tibber-koppeling mogelijk |
| `unit_price` | numeric | prijs per eenheid incl. btw (bij dynamisch: terugvalprijs) |
| `dynamic_markup` | numeric | opslag per eenheid (dynamisch) |
| `energy_tax_per_unit` | numeric | energiebelasting per eenheid (dynamisch) |
| `extra_tax_per_unit` | numeric | extra belasting per eenheid (water: belasting op leidingwater) |
| `fixed_per_year` | numeric | vaste leveringskosten / vastrecht per jaar |
| `grid_per_year` | numeric | netbeheerkosten per jaar |
| `meter_per_year` | numeric | meetkosten per jaar |
| `rent_per_year` | numeric | huur (warmte: afleverset) per jaar |
| `reduction_per_year` | numeric | vermindering energiebelasting per jaar |
| `note` | text | opmerking bij het tarief |
| `sort` | int | volgorde binnen een voorziening |
| `active` | bool | alleen actieve rijen zijn zichtbaar |
| `updated_at` | timestamptz | door de server gezet |

Alle bedragen ≥ 0, incl. btw. Uniek: (`utility`, `name`, `year`).

### Tabel `public.standr_catalog_meta`

Eén rij met `key = 'catalog'`, `value = {"version": <int>, "years": {"stroom": [2026], "gas": [2026], "water": [2026, 2027], "warmte": [2026, 2027]}}`.
`version` gaat na elke wijziging omhoog (trigger); `years` = de jaren met actieve rijen per voorziening.

### Seed

`supabase/catalog-seed.sql` wordt gemaakt door `tools/make_catalog_seed.py` uit de ingebouwde tarieven
(51 rijen, tarieven opgezocht op 13-12-2026: 2026 voor alle leveranciers; 2027 voor dynamisch stroom en gas, Essent en negen waterbedrijven; warmte 2027 pas als de leveranciers publiceren). De seed doet
`on conflict (id) do nothing`: hij vult alleen aan en overschrijft nooit wat er al staat (ook niet wat het beheer
aanpast). `supabase/catalog.json` is dezelfde lijst als JSON (handig als ingebouwde terugval).

## Ophalen (apps en website)

```
GET {URL}/rest/v1/standr_catalog?select=*&active=eq.true&order=utility,sort,name,year
GET {URL}/rest/v1/standr_catalog_meta?select=*
Headers: apikey: <anon key>, Authorization: Bearer <anon key>
```

- Hoogstens één keer per 24 uur (en bij "Vernieuwen" in de app), daarna lokaal bewaren (cache). Offline of bij een
  fout: de cache, en anders de ingebouwde lijst.
- **Valideren** vóór gebruik, anders het hele antwoord negeren: niet leeg; elke rij heeft een bekende `utility`,
  een niet-lege `name`, een `year` tussen 2020 en 2100, en alle bedragen zijn eindig en ≥ 0.
- **Samenvoegen** met de ingebouwde lijst: een serverrij met dezelfde (`utility`, `name` hoofdletterongevoelig,
  `year`) vervangt het ingebouwde sjabloon; rijen die alleen op de server staan komen erbij; ingebouwde rijen die niet
  op de server staan blijven. Bekende jaren per voorziening = vereniging van ingebouwd en server.

## Wat met de gegevens van de gebruiker gebeurt

1. Een leverancier die de gebruiker al gekozen heeft is een **eigen record** (kopie van het sjabloon). De server
   wijzigt dat record **alleen** als het nog precies gelijk is aan het sjabloon waaruit het gemaakt is
   (ongewijzigd door de gebruiker):
   - bij het maken van een record uit een sjabloon bewaart de app een vingerafdruk (`templateFingerprint`) van de
     tariefvelden (`unit_price` t/m `reduction_per_year`, `is_dynamic`; bedragen afgerond op 6 decimalen);
   - komt er een nieuw sjabloon voor dezelfde naam, voorziening en jaar, en is de vingerafdruk van de huidige waarden
     gelijk aan de bewaarde vingerafdruk, dan neemt de app de nieuwe waarden over (en de nieuwe vingerafdruk);
   - is er nog geen vingerafdruk (records van vóór deze versie): alleen als de huidige waarden exact gelijk zijn aan
     het ingebouwde sjabloon van die naam/jaar telt het als ongewijzigd; anders wordt het record nooit aangeraakt.
2. Eigen leveranciers (`is_custom`), aangepaste tarieven, meterstanden en alle andere gegevens: nooit wijzigen of
   verwijderen.
3. Een rij die op de server inactief wordt of verdwijnt, verwijdert niets bij de gebruiker; het sjabloon verdwijnt
   alleen uit de keuzelijst.
4. Een nieuw jaar (bv. 2027) maakt de app voor de gekozen ingebouwde leverancier vanzelf aan zoals nu
   (TariffYears), nu ook met jaren van de server.
