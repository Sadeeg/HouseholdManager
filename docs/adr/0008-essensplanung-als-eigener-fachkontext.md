# ADR 0008 — Essensplanung als eigener Fach-Kontext

- **Status:** angenommen (Issue #38) — die Punkte **O1–O6** sind in Runde 3 zu entscheiden
- **Datum:** 2026-11-30
- **Entscheidung:** Die Essensplanung (Rezeptbestand, Hausregeln, Planentwürfe, aktiver Plan, Einkaufsliste, Vorratsbestand) wird als **eigener Fach-Kontext „Essensplanung"** in derselben Anwendung geführt — parallel zu Haushalt, Aufgabe, Müllkalender und Benachrichtigung. Ein **Sprachmodell** und **Rezeptquellen aus dem Internet** werden ausschließlich über **ausgehende Ports** angesprochen; das Modell **schlägt vor**, ein Mensch **entscheidet**.

## Kontext

Issue #38 („Essensplanung mit Rezeptbestand, Planerzeugung und Einkaufsliste")
bringt einen fünften Fach-Kontext in die Anwendung. Im Haus existiert bislang
weder eine Essensplanung noch eine KI-Anbindung, kein Rezeptbestand, keine
Abteil-Kategorien und keine Ausgabenfunktion — alles ist neu.

Drei bestehende Festlegungen begrenzen die Optionen:

- **ADR 0001:** Kontextgrenzen laufen über Ports; ein Kontext fasst die
  Tabellen eines anderen nicht an.
- **ADR 0003:** Fach-Kontexte sind Module *derselben* Anwendung — kein eigener
  Service, kein Worker, keine Queue.
- **ADR 0005 / ADR 0007:** ein zeitgesteuerter Vorgang ist ein **eingehender
  Adapter** (Cron) in derselben Anwendung, dessen fachliche Zeitregeln im Use
  Case liegen.

Das Feature bringt zwei **neue externe Systeme** und ein **neues Laufzeitmuster**
hervor:

- ein **Sprachmodell** (konfigurierbarer, OpenAI-kompatibler Endpunkt) für
  Importvorschläge, Entwurfserzeugung und Nachbesserung;
- **Rezeptquellen im Internet** — vom HouseholdManager abgerufen, vom Modell
  gedeutet, vom Menschen bestätigt;
- die **Erzeugung des Planentwurfs** drei Tage vor dem letzten Abend der
  aktiven Planperiode.

Drei Eigenschaften prägen den Kontext und sind fachlich, nicht technisch:
das Modell ist **nichtdeterministisch**, es ist **nicht immer verfügbar**, und
es **kostet** — jede Erzeugung ist ein externer Aufruf.

## Entscheidung

- **Eigener Fach-Kontext „Essensplanung"** in der Anwendung
  (`de.householdmanager`), mit eigenem Fachmodell, eigenen Tabellen und
  eigenen Ports:
  - **Rezept** (Quelle, Basisportionenzahl, Abteilung, Zeiten, Hinweise) mit
    **Zutaten** (Menge, Preis, Abteilung),
  - **Hausregel** mit typisierter Regelart und Wert (eine Regelart ohne Wert
    wirkt nicht),
  - **Planperiode** (die sieben Abende), **Planentwurf**, **Planzeile/Gericht**,
  - **Einkaufslisten-Eintrag**, **Vorratsbestand**, **Verbrauchsbuchung**,
    **Notiz**.
- **Die Prüfung ist deterministisch, das Modell liefert nur Vorschläge.** Die
  Bewertung eines Entwurfs gegen die Hausregeln (Fleisch-, Fisch- und
  vegetarische Abende, aktive Zeit, Budget, Wiederholungsabstand) ist eine
  **Fachregel** und liegt im Fachkern bzw. in der Anwendung — ohne Netz, ohne
  Modellaufruf, ohne Wartezeit. Das Modell erzeugt den **Vorschlag** und
  bessert **bis zu dreimal** nach; über die Freigabe entscheidet ein Mensch.
  Damit ist keine fachliche Entscheidung nondeterministisch.
- **Zwei ausgehende Ports, ohne Fremdkenntnis in der Signatur:**
  - `RecipeSourceFeed` — liefert den Rohtext einer Rezeptquelle;
  - `PlanningModel` — liefert einen Vorschlag (Rezeptangaben oder
    Planentwurf).
  Beide Ports bleiben **anbieter- und formatfrei**; die HTTP-/Anbieterkenntnis
  endet am Adapter (Muster aus ADR 0006 und ADR 0007).
- **Externe Aufrufe liegen nie in der schreibenden Transaktion.** Der Vorschlag
  entsteht zuerst, gespeichert wird danach in **einer** Transaktion: ein
  Rezeptimport ist ein **Ganzes** (vollständig oder gar nicht), ein Entwurf
  wird vollständig oder gar nicht angelegt. Ein abgebrochener Import speichert
  **nichts**.
- **Der Planerzeugungs-Lauf ist ein eingehender Adapter** in derselben
  Anwendung (`adapters/inbound/scheduler/`, Muster ADR 0005/0007). Der Auslösetag
  („drei Tage vor dem letzten Abend des aktiven Plans") ist eine **Zeitregel im
  Use Case** mit der `Clock`-Bean; der Adapter kennt kein Datum.
- **Fehlergrenzen:** ein Fehler von Modell oder Quelle endet **nie** als
  halber Import, halber Entwurf oder leerer Entwurf; der aktive Plan bleibt
  unverändert. Der konkrete Fehler wird **protokolliert**; die Oberfläche
  benennt ihn **allgemein** (kein Quelltext, keine Modellantwort im
  `ProblemDetail`). Fehlerisolierung je Haushalt: ein fehlgeschlagener
  Haushalt stoppt den Lauf nicht.
- **Kein Zugriff auf fremde Tabellen.** Die Mitgliedschaft wird über den
  **In-Port des Haushalt-Kontexts** geprüft (ADR 0003). Der Kontext nutzt
  weder den Benachrichtigungs-Kontext (Telegram-Meldungen zu Plan und
  Einkaufsliste sind ausdrücklich *Out of Scope*) noch einen künftigen
  Ausgaben- oder Termin-Kontext.
- **Ein zusätzlicher Zeitgeber** kommt hinzu (Cron-Takt, vier Zeitgeber
  insgesamt). Die Verdrahtung von Endpunkt und Zugangsdaten gehört in eine
  **eigene** `config/`-Klasse, nicht in `ApplicationConfig` (Zyklusrisiko aus
  arc42/08).

## Offene Entscheidungen (für Runde 3)

Diese Punkte hat das Issue **nicht** entschieden; der ARC-Agent entscheidet
sie nicht selbst.

| Nr | Frage | Warum sie architektonisch ist |
|----|-------|-------------------------------|
| O1 | **Welcher Anbieter und welcher Client** für das Modell — vorhandener `RestClient` gegen ein OpenAI-kompatibles Protokoll oder ein SDK des Anbieters? Welches **Kostenlimit**? | Bestimmt eine neue Abhängigkeit, das Egress-Ziel, die Timeout-Strategie und die Betriebskosten. Ohne Limit ist ein fehlgeschlagener oder ungeschützter Aufruf ungedeckelt. |
| O2 | **Wie wird die Zugangsberechtigung behandelt** — Secret aus der Umgebung, eigener Typ analog `TelegramConfig.TelegramToken`? Was gilt **ohne** hinterlegte Zugangsberechtigung? | Ein Secret braucht denselben Schutzweg wie der Bot-Token (eigener Typ, nie loggen, nie in der Oberfläche). Ohne Zugangsberechtigung ist der Kontext **teilweise inaktiv** — das muss feststehen, sonst hängt die Oberfläche an einem stillen Ausfall. |
| O3 | **Welche Daten verlassen den Haushalt** — Hausregeln, Rezeptbestand, Rezeptquelle? Selbstbetriebenes Modell oder Fremdanbieter? | Rezeptangaben und Regeln sind Haushaltsdaten; ihre Weitergabe an Dritte ist eine Datenschutzentscheidung, keine technische Kleinigkeit. |
| O4 | **Währung und Rundung** der Mengen, Preise, Plan- und Nettowerte. | Die Budgetregel rechnet auf Schätzwerten; ohne festgelegte Rundung und Währung ist der Planwert nicht reproduzierbar und die Budgetprüfung ungenau. |
| O5 | **Löschregeln** — was gilt, wenn ein Rezept gelöscht wird, auf das Notizen oder Planzeilen zeigen? Wird der Vorratsbestand beim Wechsel des aktiven Plans übernommen? | Ein Rezept ist referenziert (Planzeile, Notiz); die Löschregel entscheidet über Fremdschlüssel und Aufbewahrung. |
| O6 | **Zerlegung von Plan und Planentwurf in Tabellen** — ein Satz mit Status oder zwei Sätze? Und: **Nachholregel** für einen verpassten Planerzeugungs-Lauf (Kette reißt)? | Beides ist Schema- und Betriebsentscheidung: die Kette der Planperioden ist lückenlos gefordert, ein Ausfall des Laufs darf sie nicht aufreißen lassen. |

## Konsequenzen

**Positiv**

- Die Hausregel-Prüfung bleibt **deterministisch und offline testbar** — der
  Kern der Fachlogik hängt nicht am Modell.
- Das Modell ist **austauschbar**: nur der Adapter ändert sich (Muster aus
  ADR 0006).
- Der Kontext ist vollständig **hausintern** — keine Fremdtabelle, kein
  Fremdkontext.
- Kein zweiter Betriebsbaustein: der Planerzeugungs-Lauf läuft im Backend
  (ADR 0003, ADR 0005).

**Negativ / Kosten**

- Ein zusätzlicher Satz Fachmodell, Tabellen und Ports (Klassen über ADR 0001).
- Ein zusätzlicher **Zeitgeber** in `config/ApplicationConfig` — die Klasse
  liefert ausdrücklich keine Beans; der Job darf sie deshalb nicht
  zurückreferenzieren (Zyklusrisiko, arc42/08).
- Zwei externe Systeme bedeuten **Egress ins freie Internet** und ein
  **Secret** in der Umgebung.
- Modellaufrufe sind **nichtdeterministisch, nicht verfügbar und
  kostenpflichtig** — der Entwurf muss jederzeit von Hand entstehen können.

**Neutral**

- Der Kontext ist fachlich auf Essensplanung geschnitten; Preise, Mengen und
  Budget bleiben Schätzwerte des Haushalts (kein Ausgaben-Kontext).
- Ohne Sprachmodell bleibt der Kontext eingeschränkt nutzbar: Rezeptbestand,
  Hausregeln, Vorrat, Einkaufsliste und ein von Hand gesetzter Plan bleiben
  bedienbar.
