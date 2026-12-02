# Erkenntnisse aus Issue #45 — Rezeptübernahme endet nicht mehr mit 503

## 1. Behobene Probleme

### 1.1 Die Übernahme eines Entwurfsabends endete mit 503

- **Symptom:** Im Entwurf zeigte jeder Abend ohne Rezept die Aktion „Rezept
  übernehmen". Der Klick endete mit „Übernahme fehlgeschlagen" (503). Der
  Entwurf blieb gesperrt (AC22) — der Nutzer kam nicht weiter.
- **Nachweis:**
  ```text
  POST /api/households/4/meal-plans/drafts/3/entries/21/recipe → 503   (8 Aufrufe, je ~1 s)
  ```
  Die Datenbank zeigte für alle sieben Abende `proposed_source_url` mit
  auffällig fortlaufenden IDs (`…2767151310145146` bis `…2767151310145152`);
  ein Abruf dieser Adressen mit dem User-Agent der Anwendung antwortet
  durchgängig mit **HTTP 404**.
- **Ursache:** Das Modell **erfindet** Quell-URLs (Issue #42). Die Übernahme
  lädt die Quelle zuerst (`RecipeUseCaseImpl.proposeImport` →
  `recipeSourceFeed.fetch(url)`); die 404 wurde als fehlgeschlagene
  Übernahme gemeldet. Der Entwurf konnte nicht freigegeben werden, weil
  kein Rezept zustande kam.
- **Nachbesserung:** Eine nicht erreichbare Quelle gilt jetzt als **„keine
  Quelle"**. Das Rezept entsteht dann **aus dem Gerichtstitel**
  (`PlanningModel.composeRecipe`, eigener System-Prompt) und trägt **keine**
  Quell-URL. Je Übernahme entsteht genau **ein** Modellaufruf:
  | Lage | Ergebnis | Modellaufrufe |
  |------|----------|---------------|
  | Quelle gehört zu einem Rezept des Haushalts | dieses Rezept wird verknüpft | 0 |
  | Quelle erreichbar | Rezept wird aus der Quelle abgeleitet | 1 |
  | Quelle nicht erreichbar / keine Quelle | Rezept entsteht aus dem Gerichtstitel | 1 |
  | weder Quelle noch Titel | fachlicher Fehler (400) mit Klartext | 0 |
  | Modell nicht erreichbar | 503 (ein Ausfall wird nicht verschluckt) | 1 |
- **Nachweis nach der Korrektur:**
  ```text
  POST /api/households/4/meal-plans/drafts/3/entries/21/recipe → 200  (22,6 s)
  ```
  Das Rezept 8 in der Datenbank: `source_url` **leer**, 9 Zutaten,
  15,10 €, 4 Portionen, 20 min aktiv / 45 min gesamt.

### 1.2 Erfundene Quell-URLs gelangen nicht mehr in den Entwurf

- **Nachbesserung:** `MealPlanUseCaseImpl.knownSourceUrl` übernimmt eine
  vorgeschlagene Quelle nur, wenn sie zu einem Rezept **des Haushalts**
  gehört. Sonst bleibt sie leer — der Entwurf nennt keine erfundene Adresse.
- **Hinweis:** Die Ursache (das Modell erfindet URLs) bleibt offen — Issue #42.

### 1.3 Rezepte ohne Webquelle in der Oberfläche

- **Nachbesserung:** `recipe.source_url` ist nullable (Migration
  `V10__recipe_without_source.sql`, `DROP NOT NULL`). Die Eindeutigkeit je
  Haushalt bleibt für Quellen **mit** URL bestehen — Postgres nimmt `NULL`
  vom eindeutigen Vergleich aus, mehrere Rezepte ohne Quelle sind möglich.
  Liste und Detail zeigen „Ohne Webquelle" statt einer Adresse; die Suche
  behandelt das fehlende Feld.

### 1.4 Gleichzeitige Modellaufrufe haben den Modellserver überlastet

- **Symptom:** Aus dem Browser kam `POST …/drafts/4/entries/23/recipe → 503`.
  Das Backend protokollierte `Das Modell ist nicht erreichbar:
  RestClientException` — der Aufruf hatte **exakt 600 s** gedauert (die
  Zeitgrenze des Modellaufrufs).
- **Ursache:** Das Modell verarbeitet **nur einen Request gleichzeitig**
  (lokaler Modellserver). Ein zweiter Aufruf — etwa eine Entwurfserzeugung
  neben einer Rezeptübernahme — überlastet den Server: er bricht die
  Verbindung ab oder hält den zweiten Aufruf in seiner Warteschlange, bis
  die Zeitgrenze überschritten ist. Beides sah für die Anwendung aus wie
  ein Ausfall.
- **Nachbesserung:** Der Adapter führt die Modellaufrufe **nacheinander** aus
  (ein Durchlass, `Semaphore`). Ein zweiter Aufruf wartet, statt den Server
  zu überlasten; die Wartezeit zählt **nicht** gegen die Zeitgrenze des
  Aufrufs — die beginnt erst, wenn der Server an der Reihe ist. Dauert das
  Warten länger als die Zeitgrenze, meldet der Adapter ein **ausgelastetes**
  Modell.
- **Meldungen:** Die Fälle werden unterschieden — „nicht rechtzeitig
  geantwortet" (Zeitüberschreitung), „nicht erreichbar" (Ausfall),
  „ausgelastet" (Wartezeit überschritten). Die Oberfläche kann den Status
  nicht unterscheiden und nennt beide Fälle in einem Satz.
- **Nachweis:** Zwei gleichzeitige Übernahmen gegen den laufenden Stack:
  `HTTP 200 in 0,3 s` und `HTTP 200 in 22,8 s` — kein 503, keine Warnung im
  Backend-Log. Ohne die Serialisierung waren dieselben Aufrufe mit 503
  abgebrochen worden.

## 2. Lehren ohne Fehler (Vorkehrungen)

### 2.1 Eine erfundene Quelle ist kein Fehler, sondern eine leere Angabe

- **Befund:** Der Import hat die Quelle als **Vorbedingung** behandelt: ohne
  erreichbare Quelle gab es gar kein Ergebnis — und der Fehler sah nach
  einem Ausfall der Übernahme aus (503).
- **Lehre:** Eine Angabe, die das Modell erfindet, ist eine **leere
  Angabe**, kein Fehler. Der Ablauf braucht einen **Weg ohne** diese
  Angabe — sonst blockiert ein Fehler des Modells den ganzen Haushalt.
  Der Fehlerstatus (503) bleibt dem **echten** Ausfall vorbehalten
  (Modell nicht erreichbar).

### 2.2 Der Fehlerstatus muss zum Fehler passen

- **Befund:** `RecipeImportFailedException` („Übernahme fehlgeschlagen")
  wurde mit **503** beantwortet — auch dann, wenn die Ursache eine 404 der
  Quelle war. Der Nutzer sah einen Serverausfall, obwohl die Anwendung
  genau das getan hatte, was sie tun sollte.
- **Lehre:** 503 steht für **Ausfall** (Dienst nicht erreichbar). Ein
  fachlich unbrauchbarer Wert (keine Quelle, kein Titel) ist **400** mit
  Klartext.

### 2.3 Ein Rezept braucht nicht immer eine Quelle

- **Befund:** Das Schema verlangte `source_url` (`NOT NULL`) — das Fachmodell
  durfte keinen Rezeptstand ohne Webquelle kennen.
- **Lehre:** Eine Invariante, die aus einem **Werkzeug** stammt (Webseite als
  Quelle), darf nicht zur **fachlichen** Pflicht werden. Das Handwerk des
  Modells ändert sich; das Fachmodell trägt beide Fälle (mit und ohne
  Quelle).

### 2.4 Ein Server, der nur einen Aufruf verarbeitet, verträgt keine Warteschlange

- **Befund:** Zwei parallele Aufrufe an ein lokales Modell haben den Server
  überlastet: Verbindungsabbruch oder ein Aufruf, der in der Warteschlange
  des Servers bis zum Zeitüberschreitung hängen blieb.
- **Lehre:** Die **Anwendung** muss die Einparallelität des Anbieters
  kennen und selbst begrenzen. Das gilt besonders für einen **lokalen**
  Dienst: er ist weder schnell noch parallel. Ein Durchlass im Adapter (der
  einzigen Stelle, die den Anbieter spricht) ist die richtige Stelle — nicht
  im Use Case und nicht in der Oberfläche.
- **Lehre:** Die **Wartezeit** vor einem Aufruf und die **Zeitgrenze** des
  Aufrufs sind zwei verschiedene Zeiten. Ein Aufruf, der 9 Minuten auf den
  Durchlass wartet, hat nicht 9 Minuten „gebraucht" — er hat gar nicht
  stattgefunden.

## 3. Offen

- **Issue #42** — das Modell erfindet Quell-URLs. Dieses Issue behebt die
  Folge (blockierte Entwürfe), nicht die Ursache. Ein Auftrag an das Modell,
  der nur bestehende Gerichte oder Titel ohne URL vorschlagen lässt, bleibt
  offen.
