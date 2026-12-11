# Standr – App-informatie voor App Store Connect

## Algemene informatie
- **Naam:** Standr
- **Bundle ID:** app.lrvdlinden.standr (Watch: app.lrvdlinden.standr.watchkitapp, widget: app.lrvdlinden.standr.widget)
- **SKU:** app.lrvdlinden.standr
- **Apple ID:** TODO (na aanmaken in App Store Connect)
- **Versie / build:** 1.0.0 (1)
- **Primaire taal:** Dutch (nl-NL)
- **Talen in de app:** alleen Nederlands
- **Platforms:** iPhone, iPad (iOS/iPadOS 17+), Apple Watch (watchOS 10+)
- **Categorie:** primair Utilities (hulpmiddel om meterstanden en kosten bij te houden), secundair Finance (inzicht in vaste lasten en de jaarafrekening)
- **Content Rights:** de app toont openbare gegevens: adressen uit PDOK Locatieserver (Kadaster, open data), energieprijzen van EnergyZero (openbare API) en, alleen met de eigen token van de gebruiker, gegevens uit de Tibber-API. Tarieven komen uit openbare bronnen (Belastingdienst/Rijksoverheid, waterbedrijven, ACM). Antwoord: "Yes, the app contains third-party content, and I have the necessary rights" (openbare API's en open data).
- **License Agreement:** Apple Standard EULA
- **Leeftijdsclassificatie:** 4+ (alle vragen "None"/"No"; geen webbrowser, geen gebruikerscontent, geen aankopen)
- **Copyright:** 2026 Léon van der Linden
- **Support URL:** https://standr.lrvdlinden.app/support/
- **Marketing URL:** https://standr.lrvdlinden.app/
- **Privacy Policy URL:** https://standr.lrvdlinden.app/privacy/

## App Privacy (nutrition label)
**Data Not Collected.** De ontwikkelaar verzamelt geen gegevens.
- Gegevens staan op het apparaat en in de privé-iCloud van de gebruiker (CloudKit, privédatabase): telt niet als verzameling door de ontwikkelaar.
- Postcode + huisnummer gaan alleen naar PDOK om het adres op te zoeken; niet opgeslagen bij de ontwikkelaar.
- Tibber-token blijft in de Keychain en wordt alleen naar api.tibber.com gestuurd.
- Geen SDK's van derden, geen analytics, geen crashrapportage, geen tracking (ATT niet nodig).
- PrivacyInfo.xcprivacy: NSPrivacyTracking false, geen collected data types, UserDefaults (CA92.1; widget 1C8F.1).

## App Accessibility (alleen wat in de code is nagegaan)
| Functie | iPhone/iPad | Apple Watch |
|---|---|---|
| Dark Interface | ja (Weergave automatisch/licht/donker, kleuren licht/donker) | ja (altijd donker) |
| VoiceOver | niet geclaimd (labels aanwezig bij grafiek, kaarten en icoonknoppen, niet volledig getest) | niet geclaimd |
| Larger Text | niet geclaimd (systeemlettertypes, niet getest op grootste maat) | niet geclaimd |
| Voice Control, Differentiate Without Color Alone, Sufficient Contrast, Reduced Motion, Captions, Audio Descriptions | niet geclaimd | niet geclaimd |

Test VoiceOver en de grootste tekstmaat in de simulator voordat je ze aanvinkt.

## Let op bij indienen
- De knop **Doneer** in Instellingen opent lrvdlinden.app/donate buiten de app. Apple staat externe donatielinks alleen toe voor erkende goede doelen (richtlijn 3.1.1/3.2.1). Wordt dit afgekeurd, verberg de link in de iOS-versie of gebruik een tip via in-app aankoop.
- Contactgegevens voor App Review (telefoon, e-mail) en het Apple ID zijn nog TODO.
