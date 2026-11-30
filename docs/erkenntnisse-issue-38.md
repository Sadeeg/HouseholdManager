# Erkenntnisse — Issue #38 „Essensplanung mit Rezeptbestand, Planerzeugung und Einkaufsliste"

Aufgeschrieben am 30.11.2026, nach der Umsetzung des **Rezeptbestands und der
Hausregeln** (Phase 1) von Issue #38. Zweck: die Befunde festhalten und die
Lehren als Regeln überführen.

---

## 1. Behobene Probleme

### 1.1 Das Ersetzen der Hausregeln verletzte die Eindeutigkeit

- **Symptom:** `duplicate key value violates unique constraint
  "household_rule_household_id_rule_type_key"` — das zweite Speichern der
  Regeln schlug fehl, obwohl die alte Regelzeile gelöscht worden war.
- **Ursache:** `deleteAllByHouseholdId` war ein **abgeleitetes** Löschen. Es
  lädt die Entitäten und markiert sie zum Löschen; Hibernate schiebt diese
  Löschungen ans **Ende** des Flush. Das neue Speichern derselben Regelart
  lief also **vor** dem Löschen — der Unique-Index schlug zu.
- **Nachbesserung:** Das Löschen ist jetzt eine **abgesetzte** Löschung
  (`@Modifying @Query("delete from HouseholdRuleJpaEntity …")` mit
  `flushAutomatically`/`clearAutomatically`). Sie trifft die Datenbank sofort;
  die Ausschlüsse entfernt die Datenbank per `ON DELETE CASCADE`.
- **Lehre:** Ein abgeleitetes `deleteAllBy…` ist **kein** Ersatz für ein
  abgesetztes Löschen. Wer in derselben Transaktion denselben eindeutigen
  Schlüssel neu schreibt, braucht das alte Zeilen **zuerst** in der Datenbank
  weg — ein Hibernate-Flush reicht dafür nicht.

### 1.2 Die Löschsperre brauchte eine Abfrage über zwei Tabellen

- **Symptom:** Die Löschsperre (AC51) hätte „steht im aktiven Plan" nur über
  den Plan geprüft, nicht über den offenen Entwurf.
- **Ursache:** Das Rezept steht entweder in einem **aktiven Plan** oder in
  einem **offenen Entwurf** — zwei verschiedene Tabellen mit zwei
  verschiedenen Statuswerten.
- **Nachbesserung:** Die Prüfung ist eine native Abfrage über beide Tabellen
  (`meal_plan_entry` + `meal_plan` mit `status = 'ACTIVE'`, `meal_plan_draft_entry`
  + `meal_plan_draft` mit `status = 'OPEN'`). Sie liegt im **Adapter**; die
  Anwendung kennt nur die Frage „steht das Rezept in einem aktiven Plan oder
  in einem offenen Entwurf?".
- **Lehre:** Die Anwendung stellt die **Frage**, der Adapter entscheidet, **wo**
  sie nachzusehen ist. Ein Use Case, der Tabelle und Statuswert nennt, ist in
  den Adapter durchgerutscht.

---

## 2. Lehren ohne Fehler (Vorkehrungen)

### 2.1 Jackson 3 hat andere Namen — `asText` heißt `asString`

- **Befund:** Der erste Entwurf des Modell-Adapters griff auf
  `JsonNode.asText()` zu. Jackson 3 kennt die Methode nicht mehr; sie heißt
  `asString()`. Ebenso ist `ObjectMapper` in Jackson 3 die Basisklasse, und
  `JsonMapper` erweitert sie.
- **Lehre:** Vor dem ersten Einsatz einer Bibliotheksversion **die API
  prüfen** — nicht nach dem Compiler-Fehler suchen, sondern die Klasse im
  Repository nachschlagen (Klassen-Datei, `javap`). Jackson 3 ist zudem
  strikt: **unbekannte Felder scheitern** — das eigene JSON braucht
  `@JsonIgnoreProperties(ignoreUnknown = true)`.

### 2.2 `MockRestServiceServer.verify(RequestMatcher)` gibt es in Spring 7 nicht mehr

- **Befund:** Der Test des Modell-Adapters nutzte
  `server.verify(content().string(…))`. In Spring 7 kennt
  `MockRestServiceServer` nur `verify()` und `verify(Duration)`.
- **Nachbesserung:** Die Erwartung wandert in die Kette:
  `server.expect(requestTo(…)).andExpect(content().string(…)).andRespond(…)`.
- **Lehre:** Der Test prüft die **Anfrage**, die der Adapter wirklich stellt —
  nicht nachträglich eine Erwartung an den Server. Das ist ohnehin die
  bessere Form: die Erwartung steht dort, wo das Verhalten beschrieben wird.

### 2.3 Ein dritter `RestClient` braucht einen Qualifizier an **beiden** Enden

- **Befund:** Mit dem Planungs-Client gibt es drei `RestClient`-Beans. Ohne
  Qualifizier findet Spring keinen eindeutigen Kandidaten — die Anwendung
  startet nicht.
- **Nachbesserung:** `ModelConfig.PLANNING_CLIENT` steht an der `@Bean`-Methode
  **und** an der Injektionsstelle.
- **Lehre:** Siehe Issue #35 — der Qualifizier gehört an beide Enden. Der
  Test `ApplicationContextTest` zählt die Clients und schlägt an, sobald ein
  weiterer dazukommt.

### 2.4 Ohne Modellzugang ist die Funktion gesperrt, nicht „leer"

- **Befund:** Ohne `MODEL_API_KEY` (oder ohne `MODEL_BASE_URL`) gibt es keinen
  Modellzugang.
- **Nachbesserung:** Der Adapter meldet `ModelUnavailableException` → **503**.
  Er erfindet keinen Vorschlag und liefert keine leere Liste.
- **Lehre:** Regel 9 des Projekts: **ein technischer Ausfall ist nie ein
  leeres Ergebnis.** Die Oberfläche muss den Ausfall vom Fall „keine Treffer"
  unterscheiden können — dafür braucht es einen eigenen Statuscode.

### 2.5 Kaskaden liegen im Schema, nicht in der ORM-Konfiguration

- **Befund:** Die Notizen und Zutaten hängen per Fremdschlüssel mit
  `ON DELETE CASCADE` an ihrem Rezept. Der Adapter löscht nur das Rezept; die
  Datenbank nimmt die abhängigen Zeilen mit.
- **Lehre:** Eine ORM-Kaskade greift nur bei **geladenen** Kindentitäten — das
  Verhalten hinge damit vom Ladezustand ab. Die Kaskade gehört in das
  Schema: dort wirkt sie immer. Der Test
  (`RecipeRepositoryAdapterTest.delete_removesTheRecipeWithItsNotes`) prüft die
  Notizen **in der Datenbank**, nicht nur das verschwundene Rezept.

### 2.6 Die Quelle und das Modell kommen vor der schreibenden Transaktion

- **Befund:** Ein Modellaufruf kann Sekunden dauern. Läge er in der
  schreibenden Transaktion, hielte er sie offen.
- **Nachbesserung:** `proposeImport` liest (`readOnly = true`), schreibt aber
  **nichts**; `saveRecipe` schreibt. Der Modellaufruf liegt vor dem
  Speichern.
- **Lehre:** Der Import ist **zweistufig** (Vorschlag → Bestätigung), und
  genau das macht die Transaktionsgrenze sauber: der Vorschlag braucht keine
  schreibende Transaktion, die Bestätigung schon.

---

## 3. Offen (Phase 2)

- Die Löschsperre prüft über eine native Abfrage beide Tabellen. Sobald die
  Planentwürfe ihre eigene Prüfung bekommen, gehört die Abfrage in den
  Plan-Adapter — dann kann der Rezept-Adapter die Frage an den Plan-Adapter
  stellen, statt selbst zu fragen.
