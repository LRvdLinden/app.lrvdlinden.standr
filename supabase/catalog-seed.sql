-- Gegenereerd door tools/make_catalog_seed.py uit de ingebouwde tarieven van de apps. Niet met de hand wijzigen.
-- Bestaande rijen worden nooit overschreven (on conflict do nothing).
insert into public.standr_catalog (id, utility, name, year, is_dynamic, supports_tibber, unit_price, dynamic_markup, energy_tax_per_unit, extra_tax_per_unit, fixed_per_year, grid_per_year, meter_per_year, rent_per_year, reduction_per_year, note, sort) values
('stroom:tibber:2026', 'stroom', 'Tibber', 2026, true, true, 0.27, 0.0242, 0.1108, 0.0, 71.88, 462.0, 0.0, 0.0, 628.96, 'Dynamisch: marktprijs + opslag + energiebelasting.', 0),
('stroom:frank-energie:2026', 'stroom', 'Frank Energie', 2026, true, false, 0.27, 0.0242, 0.1108, 0.0, 59.88, 462.0, 0.0, 0.0, 628.96, 'Dynamisch: marktprijs + opslag + energiebelasting.', 1),
('stroom:anwb-energie:2026', 'stroom', 'ANWB Energie', 2026, true, false, 0.27, 0.0242, 0.1108, 0.0, 71.88, 462.0, 0.0, 0.0, 628.96, 'Dynamisch: marktprijs + opslag + energiebelasting.', 2),
('stroom:zonneplan:2026', 'stroom', 'Zonneplan', 2026, true, false, 0.27, 0.0242, 0.1108, 0.0, 75.0, 462.0, 0.0, 0.0, 628.96, 'Dynamisch: marktprijs + opslag + energiebelasting.', 3),
('stroom:vattenfall:2026', 'stroom', 'Vattenfall', 2026, false, false, 0.27, 0.0, 0.0, 0.0, 84.0, 462.0, 0.0, 0.0, 628.96, 'Vast of variabel tarief: controleer je contract.', 4),
('stroom:eneco:2026', 'stroom', 'Eneco', 2026, false, false, 0.27, 0.0, 0.0, 0.0, 90.0, 462.0, 0.0, 0.0, 628.96, 'Vast of variabel tarief: controleer je contract.', 5),
('stroom:essent:2026', 'stroom', 'Essent', 2026, false, false, 0.27, 0.0, 0.0, 0.0, 87.0, 462.0, 0.0, 0.0, 628.96, 'Vast of variabel tarief: controleer je contract.', 6),
('stroom:greenchoice:2026', 'stroom', 'Greenchoice', 2026, false, false, 0.27, 0.0, 0.0, 0.0, 84.0, 462.0, 0.0, 0.0, 628.96, 'Vast of variabel tarief: controleer je contract.', 7),
('stroom:budget-energie:2026', 'stroom', 'Budget Energie', 2026, false, false, 0.27, 0.0, 0.0, 0.0, 78.0, 462.0, 0.0, 0.0, 628.96, 'Vast of variabel tarief: controleer je contract.', 8),
('stroom:vandebron:2026', 'stroom', 'Vandebron', 2026, false, false, 0.27, 0.0, 0.0, 0.0, 96.0, 462.0, 0.0, 0.0, 628.96, 'Vast of variabel tarief: controleer je contract.', 9),
('gas:tibber:2026', 'gas', 'Tibber', 2026, true, false, 1.38, 0.09, 0.7267, 0.0, 71.88, 262.0, 0.0, 0.0, 0.0, 'Dynamisch: dagprijs + opslag + energiebelasting.', 0),
('gas:frank-energie:2026', 'gas', 'Frank Energie', 2026, true, false, 1.38, 0.09, 0.7267, 0.0, 59.88, 262.0, 0.0, 0.0, 0.0, 'Dynamisch: dagprijs + opslag + energiebelasting.', 1),
('gas:anwb-energie:2026', 'gas', 'ANWB Energie', 2026, true, false, 1.38, 0.09, 0.7267, 0.0, 71.88, 262.0, 0.0, 0.0, 0.0, 'Dynamisch: dagprijs + opslag + energiebelasting.', 2),
('gas:vattenfall:2026', 'gas', 'Vattenfall', 2026, false, false, 1.38, 0.0, 0.0, 0.0, 84.0, 262.0, 0.0, 0.0, 0.0, 'Controleer je contract.', 3),
('gas:eneco:2026', 'gas', 'Eneco', 2026, false, false, 1.38, 0.0, 0.0, 0.0, 90.0, 262.0, 0.0, 0.0, 0.0, 'Controleer je contract.', 4),
('gas:essent:2026', 'gas', 'Essent', 2026, false, false, 1.38, 0.0, 0.0, 0.0, 87.0, 262.0, 0.0, 0.0, 0.0, 'Controleer je contract.', 5),
('gas:greenchoice:2026', 'gas', 'Greenchoice', 2026, false, false, 1.38, 0.0, 0.0, 0.0, 84.0, 262.0, 0.0, 0.0, 0.0, 'Controleer je contract.', 6),
('gas:budget-energie:2026', 'gas', 'Budget Energie', 2026, false, false, 1.38, 0.0, 0.0, 0.0, 78.0, 262.0, 0.0, 0.0, 0.0, 'Controleer je contract.', 7),
('water:vitens:2026', 'water', 'Vitens', 2026, false, false, 1.34, 0.0, 0.0, 0.477, 56.68, 0.0, 0.0, 0.0, 0.0, 'Tarieven 2026', 0),
('water:dunea:2026', 'water', 'Dunea', 2026, false, false, 1.58, 0.0, 0.0, 0.477, 98.55, 0.0, 0.0, 0.0, 0.0, 'Tarieven 2026', 1),
('water:wml:2026', 'water', 'WML', 2026, false, false, 1.28, 0.0, 0.0, 0.477, 90.0, 0.0, 0.0, 0.0, 0.0, 'Controleer het vastrecht op je rekening.', 2),
('water:brabant-water:2026', 'water', 'Brabant Water', 2026, false, false, 1.2, 0.0, 0.0, 0.477, 75.0, 0.0, 0.0, 0.0, 0.0, 'Controleer de tarieven op je rekening.', 3),
('water:evides:2026', 'water', 'Evides', 2026, false, false, 1.45, 0.0, 0.0, 0.477, 80.0, 0.0, 0.0, 0.0, 0.0, 'Controleer de tarieven op je rekening.', 4),
('water:oasen:2026', 'water', 'Oasen', 2026, false, false, 1.4, 0.0, 0.0, 0.477, 80.0, 0.0, 0.0, 0.0, 0.0, 'Controleer de tarieven op je rekening.', 5),
('water:pwn:2026', 'water', 'PWN', 2026, false, false, 1.75, 0.0, 0.0, 0.477, 75.0, 0.0, 0.0, 0.0, 0.0, 'Controleer de tarieven op je rekening.', 6),
('water:waternet:2026', 'water', 'Waternet', 2026, false, false, 1.4, 0.0, 0.0, 0.477, 70.0, 0.0, 0.0, 0.0, 0.0, 'Controleer de tarieven op je rekening.', 7),
('water:waterbedrijf-groningen:2026', 'water', 'Waterbedrijf Groningen', 2026, false, false, 1.05, 0.0, 0.0, 0.477, 80.0, 0.0, 0.0, 0.0, 0.0, 'Controleer de tarieven op je rekening.', 8),
('water:wmd-drinkwater:2026', 'water', 'WMD Drinkwater', 2026, false, false, 1.1, 0.0, 0.0, 0.477, 105.0, 0.0, 0.0, 0.0, 0.0, 'Controleer de tarieven op je rekening.', 9),
('water:vitens:2027', 'water', 'Vitens', 2027, false, false, 1.38, 0.0, 0.0, 0.601, 58.53, 0.0, 0.0, 0.0, 0.0, 'Tarieven 2027 van Vitens. De belasting op leidingwater 2027 is nog een verwachting (€ 0,551 excl. btw).', 0),
('warmte:ennatuurlijk:2026', 'warmte', 'Ennatuurlijk', 2026, false, false, 40.97, 0.0, 0.0, 0.0, 615.66, 0.0, 33.73, 178.51, 0.0, 'ACM-maximum 2026. De afleverset verschilt per situatie: Ennatuurlijk noemt € 217,84 voor een set met koude; is de set van jou, zet hem op € 0.', 0),
('warmte:vattenfall:2026', 'warmte', 'Vattenfall', 2026, false, false, 40.97, 0.0, 0.0, 0.0, 615.66, 0.0, 33.73, 178.51, 0.0, 'ACM-maximum 2026. De afleverset verschilt per situatie: Ennatuurlijk noemt € 217,84 voor een set met koude; is de set van jou, zet hem op € 0.', 1),
('warmte:eneco:2026', 'warmte', 'Eneco', 2026, false, false, 40.97, 0.0, 0.0, 0.0, 615.66, 0.0, 33.73, 178.51, 0.0, 'ACM-maximum 2026. De afleverset verschilt per situatie: Ennatuurlijk noemt € 217,84 voor een set met koude; is de set van jou, zet hem op € 0.', 2),
('warmte:hvc:2026', 'warmte', 'HVC', 2026, false, false, 40.97, 0.0, 0.0, 0.0, 615.66, 0.0, 33.73, 178.51, 0.0, 'ACM-maximum 2026. De afleverset verschilt per situatie: Ennatuurlijk noemt € 217,84 voor een set met koude; is de set van jou, zet hem op € 0.', 3),
('warmte:firan:2026', 'warmte', 'Firan', 2026, false, false, 40.97, 0.0, 0.0, 0.0, 615.66, 0.0, 33.73, 178.51, 0.0, 'ACM-maximum 2026. De afleverset verschilt per situatie: Ennatuurlijk noemt € 217,84 voor een set met koude; is de set van jou, zet hem op € 0.', 4),
('warmte:ennatuurlijk:2027', 'warmte', 'Ennatuurlijk', 2027, false, false, 59.31, 0.0, 0.0, 0.0, 671.89, 0.0, 36.81, 194.83, 0.0, 'ACM-maximum 2027, controleer Mijn Warmte bij je leverancier. De afleverset verschilt per situatie: Ennatuurlijk noemt € 217,84 voor een set met koude; is de set van jou, zet hem op € 0.', 0),
('warmte:vattenfall:2027', 'warmte', 'Vattenfall', 2027, false, false, 59.31, 0.0, 0.0, 0.0, 671.89, 0.0, 36.81, 194.83, 0.0, 'ACM-maximum 2027, controleer Mijn Warmte bij je leverancier. De afleverset verschilt per situatie: Ennatuurlijk noemt € 217,84 voor een set met koude; is de set van jou, zet hem op € 0.', 1),
('warmte:eneco:2027', 'warmte', 'Eneco', 2027, false, false, 59.31, 0.0, 0.0, 0.0, 671.89, 0.0, 36.81, 194.83, 0.0, 'ACM-maximum 2027, controleer Mijn Warmte bij je leverancier. De afleverset verschilt per situatie: Ennatuurlijk noemt € 217,84 voor een set met koude; is de set van jou, zet hem op € 0.', 2),
('warmte:hvc:2027', 'warmte', 'HVC', 2027, false, false, 59.31, 0.0, 0.0, 0.0, 671.89, 0.0, 36.81, 194.83, 0.0, 'ACM-maximum 2027, controleer Mijn Warmte bij je leverancier. De afleverset verschilt per situatie: Ennatuurlijk noemt € 217,84 voor een set met koude; is de set van jou, zet hem op € 0.', 3),
('warmte:firan:2027', 'warmte', 'Firan', 2027, false, false, 59.31, 0.0, 0.0, 0.0, 671.89, 0.0, 36.81, 194.83, 0.0, 'ACM-maximum 2027, controleer Mijn Warmte bij je leverancier. De afleverset verschilt per situatie: Ennatuurlijk noemt € 217,84 voor een set met koude; is de set van jou, zet hem op € 0.', 4),
('stroom:tibber:2027', 'stroom', 'Tibber', 2027, true, true, 0.27, 0.0242, 0.1065, 0.0, 71.88, 462.0, 0.0, 0.0, 628.69, 'Dynamisch: marktprijs + opslag + energiebelasting 2027. Vanaf 2027 geen salderen meer: teruglevering levert de beursprijs per kwartier op, zonder energiebelasting (bij een negatieve prijs kost terugleveren geld). Netbeheerkosten 2027: controleer je netbeheerder.', 0),
('gas:tibber:2027', 'gas', 'Tibber', 2027, true, false, 1.38, 0.09, 0.7457, 0.0, 71.88, 262.0, 0.0, 0.0, 0.0, 'Dynamisch: dagprijs + opslag + energiebelasting 2027. Netbeheerkosten 2027: controleer je netbeheerder.', 0)
on conflict (id) do nothing;

-- Correctie energiebelasting gas 2026 (0,7268 -> 0,7267 per m3, bron Tibber). Alleen rijen die nog de oude
-- waarde hebben; een tarief dat in het beheer is aangepast blijft staan.
update public.standr_catalog set energy_tax_per_unit = 0.7267
 where utility = 'gas' and year = 2026 and energy_tax_per_unit = 0.7268;
