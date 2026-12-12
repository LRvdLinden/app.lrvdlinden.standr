# Standr – App Store-pakket 1.0.0 (1) – 2026-12-11

**Afbeeldingen alleen in nl-NL**: de app is alleen Nederlands. Teksten staan in nl-NL en en-US (de Engelse beschrijving vermeldt dat de app Nederlands is); App Store Connect toont de nl-NL-screenshots ook op de Engelse pagina.

De iPhone- en iPad-screenshots zijn **nagebouwd uit de SwiftUI-code** (HTML + Playwright, neutrale voorbeelddata) met de echte iOS 26-opmaak van de app: zwevende glazen tabbalk (Overzicht, Insights, Invullen, Tarieven, Instellingen), ronde terugknop, grote titels en inset-grouped lijsten, vergeleken met een echte iPhone-screenshot (12-12-2026). Geen simulator-opnames; vervang ze desgewenst door echte opnames (9:41, volle batterij).

## Inhoud
- `screenshots/nl-NL/iphone-6.3/` 1206×2622 (6 stuks)
- `screenshots/nl-NL/iphone-6.1/` 1179×2556 (6 stuks)
- `screenshots/nl-NL/ipad-13/` 2064×2752 (6 stuks)
- `screenshots/nl-NL/watch/` 422×514 en 416×496 (2 + 2, zonder kader)
- `metadata/` (fastlane deliver): naam, ondertitel, promotietekst, beschrijving, trefwoorden, nieuw in deze versie, URL's, categorieën, copyright
- `metadata/privacy/` privacyverklaring NL en EN
- `metadata/review_information/` notes.txt (Engels, voor App Review), notes-nl.txt (referentie), contact (TODO's)
- `app-info.md` algemene informatie, App Privacy, toegankelijkheid, aandachtspunten
- `source/` HTML-bronnen en `build2.py` (iPhone/iPad) en `build.py` (Watch) om de screenshots opnieuw te renderen

Geen header- of zoekresultaat-promobeelden en geen app-previews (niet gevraagd).

## Volgorde screenshots
1. Wat kost je huis deze maand? (Overzicht)
2. Je verbruik in grafieken (Insights)
3. Meterstand invullen in seconden (Invullen)
4. Bijbetalen of geld terug? (Stadsverwarming: voorschot en jaarafrekening)
5. Elke maand vergeleken (Jaarafrekening per maand, met disclaimer)
6. Tarieven 2026 en 2027 (Tarieven, eigen leverancier, eenmalige kosten)

## Uploadchecklist
- [ ] App aanmaken in App Store Connect (bundle ID app.lrvdlinden.standr, SKU app.lrvdlinden.standr), Apple ID invullen
- [ ] Teksten nl-NL en en-US plakken, categorieën Utilities + Finance
- [ ] Screenshots iPhone 6,9"/6,3" (1206×2622 schaalt mee), 6,1", iPad 13" en Apple Watch uploaden
- [ ] App Privacy: Data Not Collected
- [ ] App Review: notes.txt plakken, telefoon en e-mail invullen, geen login nodig
- [ ] Leeftijd 4+, Standard EULA
