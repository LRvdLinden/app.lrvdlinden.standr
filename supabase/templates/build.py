#!/usr/bin/env python3
"""Bouwt de accountmails van Standr (Supabase Auth) in de huisstijl van Standr en schrijft templates.json voor de
Supabase Management API (workflow Backend). Draaien: python3 supabase/templates/build.py

Links gaan nooit naar …supabase.co maar naar standr.lrvdlinden.app/account/bevestigen/ met de token_hash; die pagina
bevestigt pas na een tik (linkscanners in mailprogramma's openen links vooraf en zouden de eenmalige link opmaken).
Met een voornaam groet de mail persoonlijk ("Hoi Léon,"). Standr is alleen Nederlands.
"""
import html
import json
from pathlib import Path

HERE = Path(__file__).resolve().parent
SITE = "https://standr.lrvdlinden.app"
BG, CARD, INK, BLUE, TEXT, MUTED, LINE = "#F3F5FA", "#FFFFFF", "#121726", "#3651E8", "#2A3142", "#6B7385", "#E6E9F0"
FONT = "Inter,-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif"
CONFIRM = f"{SITE}/account/bevestigen/"

TEMPLATES = {
    "confirmation": dict(
        type="signup",
        subject="Welkom bij Standr · Bevestig je e-mailadres",
        eyebrow="Account",
        title="Bevestig je e-mailadres",
        intro="Fijn dat je een Standr-account maakt. Bevestig je e-mailadres, dan staan je meterstanden, verbruik en "
              "tarieven veilig in je account en heb je ze op je iPhone, iPad, Android en op de website.",
        button="E-mailadres bevestigen",
        note="Heb jij geen Standr-account gemaakt? Dan kun je deze mail negeren; zonder bevestiging wordt het account "
             "binnen 48 uur verwijderd.",
    ),
    "recovery": dict(
        type="recovery",
        subject="Standr · Nieuw wachtwoord instellen",
        eyebrow="Wachtwoord",
        title="Nieuw wachtwoord instellen",
        intro="We kregen een verzoek om het wachtwoord van je Standr-account te wijzigen. Tik op de knop om een "
              "nieuw wachtwoord te kiezen.",
        button="Nieuw wachtwoord kiezen",
        note="Heb jij dit niet gevraagd? Dan hoef je niets te doen: je wachtwoord blijft zoals het is.",
    ),
    "email_change": dict(
        type="email_change",
        subject="Standr · Bevestig je nieuwe e-mailadres",
        eyebrow="Account",
        title="Bevestig je nieuwe e-mailadres",
        intro=f"Je wilt het e-mailadres van je Standr-account wijzigen naar <b style=\"color:{INK}\">{{{{ .NewEmail }}}}</b>. "
              "Bevestig dat met de knop hieronder.",
        button="Nieuw e-mailadres bevestigen",
        note="Heb jij dit niet gevraagd? Negeer deze mail; je e-mailadres blijft dan zoals het is.",
    ),
    "magic_link": dict(
        type="magiclink",
        subject="Standr · Je inloglink",
        eyebrow="Inloggen",
        title="Inloggen bij Standr",
        intro="Tik op de knop om in te loggen bij je Standr-account. De link werkt één keer en is een uur geldig.",
        button="Inloggen",
        note="Heb jij niet gevraagd om in te loggen? Dan kun je deze mail negeren.",
    ),
}


def mail(t):
    link = f"{CONFIRM}?token_hash={{{{ .TokenHash }}}}&amp;type={t['type']}"
    logo = (f'<table role="presentation" cellpadding="0" cellspacing="0" border="0"><tr>'
            f'<td style="width:40px;vertical-align:middle"><img src="{SITE}/assets/mail-icon.png" width="40" height="40" alt="Standr" '
            f'style="display:block;width:40px;height:40px;border:0;border-radius:10px;color:{INK};font-size:12px"></td>'
            f'<td style="padding-left:10px;font-size:26px;font-weight:800;letter-spacing:-0.6px;color:{INK};font-family:{FONT}">standr</td>'
            f'</tr></table>')
    return f"""<!doctype html>
<html lang="nl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="color-scheme" content="light"><meta name="supported-color-schemes" content="light"><title>{html.escape(t['subject'])}</title></head>
<body style="margin:0;padding:0;background:{BG}">
<div style="display:none;max-height:0;overflow:hidden;opacity:0;color:{BG}">{html.escape(t['title'])}</div>
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" bgcolor="{BG}" style="background:{BG}"><tr><td align="center" style="padding:32px 16px">
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="max-width:560px;font-family:{FONT}">
<tr><td style="padding:0 4px 22px"><table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0"><tr>
<td style="vertical-align:middle">{logo}</td>
<td align="right" style="vertical-align:middle;font-size:13px;font-weight:700;color:{MUTED};letter-spacing:.3px">{t['eyebrow']}</td>
</tr></table></td></tr>
<tr><td bgcolor="{CARD}" style="background:{CARD};border-radius:20px;padding:32px 30px 30px;border:1px solid {LINE}">
<div style="height:6px;width:64px;border-radius:3px;background:{BLUE};font-size:0;line-height:0;margin:0 0 22px">&nbsp;</div>
<h1 style="margin:0 0 12px;font-size:24px;line-height:30px;font-weight:800;color:{INK}">{t['title']}</h1>
{{{{ if .Data.first_name }}}}<p style="margin:0 0 12px;font-size:15px;line-height:23px;font-weight:600;color:{INK}">Hoi {{{{ .Data.first_name }}}},</p>{{{{ end }}}}
<p style="margin:0;font-size:15px;line-height:23px;color:{TEXT}">{t['intro']}</p>
<table role="presentation" cellpadding="0" cellspacing="0" border="0" style="margin:26px 0 0"><tr><td align="center" bgcolor="{BLUE}" style="border-radius:12px;background:{BLUE}">
<a href="{link}" style="display:inline-block;padding:14px 28px;font-family:{FONT};font-size:16px;font-weight:700;line-height:20px;color:#ffffff;text-decoration:none;border-radius:12px">{t['button']}</a></td></tr></table>
<p style="margin:22px 0 0;font-size:13px;line-height:20px;color:{MUTED}">Werkt de knop niet? Kopieer dan deze link in je browser:<br>
<a href="{link}" style="color:{BLUE};word-break:break-all">{link}</a></p>
<div style="height:1px;background:{LINE};margin:24px 0 18px;font-size:0;line-height:0">&nbsp;</div>
<p style="margin:0;font-size:13px;line-height:20px;color:{MUTED}">{t['note']}</p>
</td></tr>
<tr><td style="padding:22px 6px 0;font-size:12px;line-height:18px;color:{MUTED}">
Je krijgt deze mail omdat dit e-mailadres is gebruikt voor een Standr-account. Standr houdt je verbruik en kosten van stroom, gas, water en stadsverwarming bij.<br>
<a href="{SITE}" style="color:{MUTED}">standr.lrvdlinden.app</a> · <a href="{SITE}/privacy/" style="color:{MUTED}">Privacy</a> · <a href="{SITE}/support/" style="color:{MUTED}">Hulp</a><br>
© 2026 Standr · PixelForges
</td></tr>
</table></td></tr></table>
</body></html>"""


def main():
    cfg = {}
    for key, t in TEMPLATES.items():
        body = mail(t)
        (HERE / f"{key}.html").write_text(body, encoding="utf-8")
        cfg[f"mailer_subjects_{key}"] = t["subject"]
        cfg[f"mailer_templates_{key}_content"] = body
    (HERE / "templates.json").write_text(json.dumps(cfg, ensure_ascii=False, indent=1), encoding="utf-8")
    print("templates.json:", ", ".join(TEMPLATES))


if __name__ == "__main__":
    main()
