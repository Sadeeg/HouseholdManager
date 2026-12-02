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

### 1.3 Der ausgefallene Abend brach die geschlossene Folge

- **Symptom:** Nach dem Überspringen eines Abends hatte der Plan **6** Abende
  statt 7, und das Gericht des letzten Abends war verschwunden. Der Adapter
  meldete „Die Kennungen der Abende müssen eindeutig sein", weil dieselbe
  Abendkennung zweimal vergeben wurde.
- **Ursache:** Die Semantik war nicht festgelegt: entweder bleibt der
  ausgefallene Abend leer und alle übrigen behalten ihren Abend (dann trägt
  der **letzte** Abend kein Gericht — ein Gericht geht verloren), oder die
  Gerichte **rücken** nach (dann wandert die Zeile des ausgefallenen Abends
  auf den letzten).
- **Nachbesserung:** Der Plan ist eine **geschlossene Folge**: das Gericht des
  ausgefallenen Abends **entfällt**, die Gerichte der folgenden Abende rücken
  **eine Position nach vorn**, der **letzte Abend bleibt leer**. Jede Zeile
  behält ihre Kennung — die Zeile des ausgefallenen Abends wandert auf den
  letzten Abend und trägt dort kein Rezept. Der Adapter weist doppelte
  Kennungen zusätzlich zurück.
- **Lehre:** Eine **Änderung an einer geordneten Liste** braucht eine
  ausformulierte Semantik: was verfällt, was rückt nach, was bleibt leer und
  was bleibt an seinem Platz. Ohne diese Festlegung entstehen Korrekturen, die
  zwar „symmetrisch" aussehen, aber ein Element verschwinden lassen. Der Test
  muss die **Anzahl** der Elemente **und** die **Verschiebung** prüfen — nicht
  nur, dass ein Element leer ist.

### 1.4 Der Vorschlag war nicht korrigierbar

- **Symptom:** Der Importvorschlag des Modells wurde angezeigt, die Zutaten
  waren aber unveränderlich. Wer einen Vorschlag bestätigte, übernahm
  ungeprüft die Werte des Modells — auch falsche Mengen oder Preise.
- **Ursache:** Das Component war als reine Anzeige gebaut: der Vorschlag ging
  als Eingabe hinein, der bestätigte Auftrag ging ohne Korrektur heraus.
- **Nachbesserung:** Je Zutat sind **Menge, Einheit, Abteilung und Preis**
  korrigierbar. Eine **leere Angabe bedeutet „unverändert"** und übernimmt den
  Wert des Vorschlags; eine unzulässige Zahl sperrt das Freigeben. Der
  Backend-Test `saveRecipe_savesTheConfirmedValuesInsteadOfTheProposal`
  belegt, dass die **bestätigten** Werte gespeichert werden — nicht die des
  Vorschlags.
- **Lehre:** Ein **Vorschlag** und eine **Bestätigung** sind zwei
  verschiedene Dinge. Wer einen Vorschlag anbietet, muss ihn auch **korrigierbar**
  machen — sonst ist die Bestätigung eine formality. Und: der Backend-Test
  gehört auf die **abweichenden** Werte, sonst prüft er nur den
  Durchreichungsfall.

### 1.5 Die Vorratskorrektur hatte keinen UI-Einstieg

- **Symptom:** Das Backend kannte die Korrektur (`PUT /pantry/stocks/{id}`), die
  Oberfläche bot sie aber nirgends an. Die Funktion war vorhanden und
  unerreichbar.
- **Ursache:** Die Korrektur war nur im Datenweg umgesetzt — im UI fehlte der
  Eingang.
- **Nachbesserung:** Je Bestandsartikel gibt es ein Feld „Sollmenge" und die
  Aktion „Bestand korrigieren". Die Sollmenge **ersetzt** den Bestand; eine
  negative Menge wird abgelehnt.
- **Lehre:** Eine Fähigkeit gilt erst als vorhanden, wenn sie **von der
  Oberfläche aus erreichbar** ist. Beim Review jedes Mal die Frage stellen:
  „Wo klickt der Nutzer das an?" — ein vorhandener Endpunkt ist kein
  UI-Einstieg.

### 1.10 Die Token-Erneuerung scheiterte am CORS-Verbot des Browsers

- **Symptom:** Nach 15 Minuten (Lebensdauer des Access-Tokens) antwortete
  die Oberfläche mit Fehlern — jeder API-Aufruf endete mit 401, obwohl der
  Nutzer angemeldet war. Im Browser-Konsole stand:
  `Access to fetch at 'https://cloud.deeg-mail.de/apps/oidc/token' … has
  been blocked by CORS policy`.
- **Ursache:** Der Identity Provider antwortet auf den Token-Aufruf **ohne
  CORS-Kopfzeilen**. Ein Browser darf dorthin keinen POST senden — die
  Erneuerung des Access-Tokens schlägt deshalb **immer** fehl, sobald sie
  nötig wird. Die Entdeckung des Dokuments (`/.well-known/openid-configuration`)
  ist davon nicht betroffen: ein GET mit `Accept: application/json` wird
  vom Provider sogar ausdrücklich erlaubt.
- **Nachbesserung:** Der Token-Endpunkt läuft über den **eigenen Origin**
  (`/oidc/token`); nginx reicht den Aufruf an den Provider weiter. Weil das
  Discovery-Dokument den Endpunkt wieder auf die Provider-Adresse setzt,
  wird er nach **jedem** Laden des Dokuments erneut überschrieben
  (`app.config.ts`, Ereignis `discovery_document_loaded`).
- **Nachweis:** Im Browser: `POST /oidc/token` → HTTP 400 `invalid_grant`
  (die Antwort kommt vom Provider), **keine** CORS-Fehler; mit abgelaufenem
  Token trägt der anschließende API-Aufruf den **neuen** Token
  (`Bearer NEUER-TOKEN`).
- **Lehre:** Ein Token-Aufruf ist ein **Schreibzugriff**. Läuft er über
  einen fremden Origin, braucht der Provider CORS-Kopfzeilen — sonst
  scheitert er im Browser, während `curl` weiterhin Erfolg meldet. Im
  Betrieb heißt das: **alle** Token-Aufrufe über den eigenen Origin
  bündeln (Reverse-Proxy) und den Endpunkt nach jedem Discovery-Laden
  erneut setzen.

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

### 2.7 `type="number"` verwirft eine unzulässige Eingabe still

- **Befund:** Das Feld „Sollmenge" im Vorrat war `type="number"`. Der Browser
  (und jsdom) verwerfen eine Eingabe wie „viel" **ohne** Fehlermeldung — das
  Feld bleibt leer. Die Validierung „Die Sollmenge ist keine Zahl." war damit
  **unerreichbar**: der Test schlug fehl, weil der Zustand nie eintrat.
- **Nachbesserung:** Das Feld ist ein **Textfeld** mit `inputmode="decimal"`.
  Die Zahl wird in der Komponente gelesen (Komma als Dezimaltrenner), und
  eine unzulässige Eingabe erzeugt einen sichtbaren Fehler.
- **Lehre:** `type="number"` ist **kein** Validierungswerkzeug, sondern eine
  Eingabebeschränkung des Browsers. Wer eine **eigene** Fehlermeldung will,
  braucht ein Textfeld — sonst prüft der Test einen Zustand, den der Browser
  nie herstellt. Das gilt für jede Zahleneingabe mit eigener Meldung.

### 2.8 Die Verschiebung gehört in die Anwendung, nicht in den Adapter

- **Befund:** Die Verschiebung der Gerichte nach einem ausgefallenen Abend
  musste an zwei Stellen stimmen: in der Anwendung (der Plan wird neu
  geschrieben) und im Adapter (die Zeilen werden gespeichert). Ein
  abweichender Adapter hätte die Folge wieder zerlegt.
- **Nachbesserung:** Der Adapter speichert, was die Anwendung vorgibt — und
  weist **doppelte Kennungen** zurück, statt die Folge selbst zu verschieben.
  Die Anwendung setzt die **Invariante** (sieben Abende, ein leerer, kein
  Gerichtverlust).
- **Lehre:** Der Adapter **liefert die Daten der Quelle**; die **Anwendung
  setzt die Invariante**. Ein Guard im Adapter ist die richtige Antwort auf
  „diese Daten darf es nicht geben" — die **Verschiebung** aber gehört in
  den Use Case. Der Guard ist damit kein Ersatz für die Semantik, sondern
  ihre Absicherung.

### 1.6 Die Wiederholungsregel verglich ihren Grenzwert nie

- **Symptom:** Die Hausregel „Wiederholungsabstand" meldete **jede** Wiederholung
  eines Gerichts als Verstoß. Eine Regel „6 Tage Abstand" machte jeden Plan
  unbrauchbar, in dem ein Gericht zweimal vorkommt — auch dann, wenn der
  Abstand genau 6 Tage betrug.
- **Ursache:** Die Prüfung suchte nur nach *einer* Wiederholung
  (`repeatedDish`) und verglich den **Grenzwert der Regel nie** mit dem
  Abstand. Der Wert der Regel wurde gelesen und im Meldungstext wiederholt —
  mehr tat er nicht.
- **Nachbesserung:** Der Abstand zweier Abende wird gemessen (ein Plan trägt
  einen Abend je Tag); ein Verstoß entsteht **nur**, wenn der Abstand kleiner
  ist als der erlaubte Mindestabstand. Die Grenze ist **inklusiv**, der
  kleinste Abstand zählt, und der Titel-Vergleich greift auch ohne
  Rezeptkennung.
- **Lehre:** Eine Regel, die einen **Grenzwert** hat, muss ihn auch
  **vergleichen**. „Ein Verstoß liegt vor" und „der Grenzwert ist eingehalten"
  sind zwei verschiedene Aussagen — wer nur die erste prüft, hat die Regel
  nicht implementiert, sondern ihre Wirkung **strenger** gemacht als
  beabsichtigt. Und: die Regel ist **inklusiv** zu lesen — „mindestens 6 Tage
  Abstand" erlaubt genau 6 Tage.

### 1.7 „Zum Vorrat hinzufügen" ließ negative Mengen durch

- **Symptom:** Die **Korrektur** des Bestands war gegen negative Mengen
  geschützt, das **Hinzufügen** nicht. Über die Oberfläche konnte ein
  Bestandsartikel mit einer negativen Menge angelegt werden.
- **Ursache:** Die Prüfung saß nur in `correctStock`, nicht in `addStock`.
- **Nachbesserung:** Beide Wege prüfen die Menge; ein negativer Zugang wird
  abgelehnt und es entsteht kein Bestandsartikel.
- **Lehre:** Zwei Wege, die **denselben Zustand** verändern (hier: den
  Bestand), brauchen **dieselbe** Prüfung. Sonst schützt die eine Tür und die
  andere bleibt offen.

### 1.8 Die Seiten zeigten den Fehler trotz geladener Daten

- **Symptom:** Alle neun Seiten der Essensplanung meldeten dauerhaft „Die
  Rezepte konnten nicht geladen werden." (und Entsprechendes) — **obwohl** das
  Backend die Daten mit 200 lieferte. Der nginx-Log zeigte die Antworten
  korrekt; die Oberfläche zeigte den Fehler.
- **Ursache:** `httpResource.error()` liefert **`undefined`**, wenn kein
  Fehler vorliegt. Der Fehlertest der Seiten lautete `error() !== null` — und
  `undefined !== null` ist **wahr**. Die Seite hielt ihre geladenen Daten für
  einen Fehler. Die älteren Bereiche (Aufgaben, Mülltermine) prüfen mit dem
  locken Vergleich `!= null` und arbeiten korrekt — der Unterschied war
  stillschweigend entstanden.
- **Nachbesserung:** Alle neun Seiten und die vier Datenzugriffe des Features
  prüfen jetzt mit `!= null`. Der Regressionstest
  `recipes-page-data.spec.ts` rendert die Seite mit der **echten**
  Datenquelle: 200 mit Daten muss die Liste zeigen, 500 den Fehlerzustand.
- **Lehre:** Ein Signal-Fehler wird **locker** auf `null` geprüft
  (`error() != null`) — nie streng. Und: ein Test mit einem **Attrappen**-Data-
  Service findet diesen Fehler nicht, weil dort `error()` per Attrappe `null`
  ist und der Vergleich unauffällig bleibt. Der Beweis braucht die **echte**
  Datenquelle (oder die echte Oberfläche im Browser).

### 1.9 Der Quellenabruf schickte keinen User-Agent

- **Symptom:** Der Rezeptimport meldete „Die Rezeptquelle konnte nicht gelesen
  werden." — obwohl die Seite erreichbar war.
- **Ursache:** Die JVM sendet „Java/25" als User-Agent. Große Quellen (etwa
  Wikimedia) lehnen solche Requests mit **403** ab.
- **Nachbesserung:** Der Adapter identifiziert sich als HouseholdManager (er
  tarnt sich nicht als Browser). Zweiter Fall im selben Lauf: Der
  Docker-Bridge hat oft **keine IPv6-Route** — die JVM löst zuerst IPv6 auf
  und verbindet ins Leere. Der Stack startet das Backend jetzt mit
  `-Djava.net.preferIPv4Stack=true`.
- **Lehre:** Ein **Hintergrundabruf** braucht eine **Erkennung** (User-Agent)
  und eine **Netzvariante** (IPv4 zuerst in Containern ohne IPv6-Route).
  Beides gehört in die **Konfiguration**, nicht in den Anwendungscode.

### 1.10 Die Rezeptdetailseite blieb leer (vorbestehender Fehler)

- **Symptom:** Nach dem Klick auf „Ansehen" wechselte die URL auf
  `/essenplanung/rezepte/{id}` — und die Seite zeigte **nur** „Zurück zu den
  Rezepten". Kein Rezept, kein Ladezustand, kein Fehlerzustand. Es ging
  **keine** Anfrage raus (weder im Browser noch im nginx- oder Backend-Log).
- **Ursache:** `RecipeDetailData` ist ein route-scoped Provider der Route
  `rezepte/:recipeId`. Sein Injector liegt **unterhalb** des
  Outlet-Injektoren; der dort injizierte `ActivatedRoute` war deshalb die
  **Root-Route** statt der Route mit dem Parameter. `recipeId` blieb `null`,
  die URL-Funktion des `httpResource` lieferte `undefined`, die Ressource
  feuerte nie: kein Laden, kein Fehler, kein Rezept.
- **Nachbesserung:** Der Service liest den Parameter aus dem Router-Zustand
  (`router.routerState.snapshot`) und nach jedem `NavigationEnd` neu.
- **Nachweis:** `pages/recipe-detail-page-data.spec.ts` rendert die Seite über
  einen **echten** Router mit den **echten** Feature-Routen und dem echten
  `RecipeDetailData`; er prüft `httpMock.expectOne('/api/households/4/recipes/8')`
  und die Anzeige. Mit dem alten Code fallen alle fünf Tests durch
  („Expected one matching request … found none").
- **Lehre:** Ein route-scoped Provider sieht **nicht** die Route, für die er
  providiert ist — er sieht den `ActivatedRoute` des **Outlet-Injektoren**.
  Wer einen Routenparameter braucht, liest ihn aus dem **Router-Zustand**
  oder holt sich den `ActivatedRoute` der Kindroute aus dem Komponenten-
  Injector. Und: Ein **Attrappen**-Data-Service findet diesen Fehler nicht —
  der Beweis braucht den echten Router und die echte Datenquelle.

---

## 3. Offen (Phase 2)

- Die Löschsperre prüft über eine native Abfrage beide Tabellen. Sobald die
  Planentwürfe ihre eigene Prüfung bekommen, gehört die Abfrage in den
  Plan-Adapter — dann kann der Rezept-Adapter die Frage an den Plan-Adapter
  stellen, statt selbst zu fragen.
