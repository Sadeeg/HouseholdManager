-- Rezeptbestand und Hausregeln (Issue #38, Phase 1).
--
-- Der Bestand gehört je Haushalt: alle Tabellen tragen household_id und
-- hängen mit ON DELETE CASCADE am Haushalt. Die Zuordnung zu Rezept und
-- Regel läuft über reine Spalten (recipe_id, rule_id) — ohne @ManyToOne, so
-- wie im ganzen Projekt.

-- Das Rezept eines Haushalts.
CREATE TABLE recipe (
    id             BIGSERIAL    PRIMARY KEY,
    household_id   BIGINT       NOT NULL REFERENCES household(id) ON DELETE CASCADE,
    source_url     VARCHAR(1000) NOT NULL,
    title          VARCHAR(300) NOT NULL,
    base_servings  INTEGER      NOT NULL DEFAULT 2,
    active_minutes INTEGER      NOT NULL DEFAULT 0,
    total_minutes  INTEGER      NOT NULL DEFAULT 0,
    source_hint    VARCHAR(2000),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Ein Rezept je Quelle und Haushalt: dieselbe Quelle wird nicht doppelt
    -- übernommen (AC8).
    UNIQUE (household_id, source_url)
);

COMMENT ON TABLE recipe IS 'Ein Rezept im Bestand eines Haushalts.';
COMMENT ON COLUMN recipe.source_url IS 'Die Quelle, aus der das Rezept übernommen wurde.';
COMMENT ON COLUMN recipe.title IS 'Der Titel des Gerichts.';
COMMENT ON COLUMN recipe.base_servings IS 'Basisportionenzahl: die Mengen gelten für diese Zahl.';
COMMENT ON COLUMN recipe.active_minutes IS 'Aktive Zeit in Minuten (0, wenn die Quelle keine nennt).';
COMMENT ON COLUMN recipe.total_minutes IS 'Gesamtzeit in Minuten (0, wenn die Quelle keine nennt).';
COMMENT ON COLUMN recipe.source_hint IS 'Hinweise der Quelle zum Gericht.';
COMMENT ON COLUMN recipe.created_at IS 'Wann das Rezept in den Bestand aufgenommen wurde.';

-- Die Liste des Haushalts: Rezepte nach Titel.
CREATE INDEX recipe_household_title_idx ON recipe (household_id, title);

-- Eine Zutat eines Rezepts.
CREATE TABLE recipe_ingredient (
    id           BIGSERIAL   PRIMARY KEY,
    household_id BIGINT      NOT NULL REFERENCES household(id) ON DELETE CASCADE,
    recipe_id    BIGINT      NOT NULL REFERENCES recipe(id) ON DELETE CASCADE,
    name         VARCHAR(200) NOT NULL,
    amount       NUMERIC(12,2),
    unit         VARCHAR(50),
    note         VARCHAR(500),
    price        NUMERIC(12,2),
    category     VARCHAR(20)  NOT NULL,
    position     INTEGER      NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE recipe_ingredient IS 'Eine Zutat eines Rezepts.';
COMMENT ON COLUMN recipe_ingredient.recipe_id IS 'Das Rezept, zu dem die Zutat gehört.';
COMMENT ON COLUMN recipe_ingredient.amount IS 'Die Menge — leer, wenn die Quelle keine Zahl nennt.';
COMMENT ON COLUMN recipe_ingredient.unit IS 'Die Einheit der Menge (g, ml, Stück …).';
COMMENT ON COLUMN recipe_ingredient.note IS 'Zusatzhinweis der Quelle zur Zutat.';
COMMENT ON COLUMN recipe_ingredient.price IS 'Preis der Zutat in Euro (je Rezept).';
COMMENT ON COLUMN recipe_ingredient.category IS 'Abteilung des Einkaufs: PRODUCE, MEAT, SEAFOOD, DAIRY_EGGS, GROCERIES, DRINKS, SPICES_PANTRY.';
COMMENT ON COLUMN recipe_ingredient.position IS 'Reihenfolge der Zutaten im Rezept, lückenlos 0..n.';

-- Die Zutaten eines Rezepts in ihrer Reihenfolge.
CREATE INDEX recipe_ingredient_recipe_idx ON recipe_ingredient (recipe_id, position);

-- Eine eigene Notiz zu einem Gericht.
CREATE TABLE recipe_note (
    id           BIGSERIAL    PRIMARY KEY,
    household_id BIGINT       NOT NULL REFERENCES household(id) ON DELETE CASCADE,
    recipe_id    BIGINT       NOT NULL REFERENCES recipe(id) ON DELETE CASCADE,
    text         VARCHAR(2000) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE recipe_note IS 'Eine eigene Notiz zu einem Gericht.';
COMMENT ON COLUMN recipe_note.recipe_id IS 'Das Rezept, zu dem die Notiz gehört.';
COMMENT ON COLUMN recipe_note.text IS 'Der Text der Notiz.';

-- Die Notizen eines Rezepts.
CREATE INDEX recipe_note_recipe_idx ON recipe_note (recipe_id);

-- Eine Hausregel: je Haushalt höchstens eine je Regelart.
CREATE TABLE household_rule (
    id            BIGSERIAL    PRIMARY KEY,
    household_id  BIGINT       NOT NULL REFERENCES household(id) ON DELETE CASCADE,
    rule_type     VARCHAR(30)  NOT NULL,
    numeric_value NUMERIC(12,2),
    text_value    VARCHAR(200),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (household_id, rule_type)
);

COMMENT ON TABLE household_rule IS 'Eine Hausregel eines Haushalts.';
COMMENT ON COLUMN household_rule.rule_type IS 'Die Regelart: EXCLUDE_INGREDIENT, MAX_MEAT_DAYS, MAX_ACTIVE_MINUTES, MAX_BUDGET, REPEAT_DISTANCE, MIN_FISH_DAYS, MIN_VEGETARIAN_DAYS.';
COMMENT ON COLUMN household_rule.numeric_value IS 'Der Zahlenwert der Regel — leer, wenn die Regelart keinen trägt.';
COMMENT ON COLUMN household_rule.text_value IS 'Der Textwert der Regel — leer, wenn die Regelart keinen trägt.';

-- Die Regeln eines Haushalts.
CREATE INDEX household_rule_household_idx ON household_rule (household_id);

-- Eine ausgeschlossene Zutat einer Ausschlussregel.
CREATE TABLE household_rule_exclusion (
    id             BIGSERIAL    PRIMARY KEY,
    household_id   BIGINT       NOT NULL REFERENCES household(id) ON DELETE CASCADE,
    rule_id        BIGINT       NOT NULL REFERENCES household_rule(id) ON DELETE CASCADE,
    ingredient_name VARCHAR(200) NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE household_rule_exclusion IS 'Eine Zutat, die die Ausschlussregel eines Haushalts sperrt.';
COMMENT ON COLUMN household_rule_exclusion.rule_id IS 'Die Regel (EXCLUDE_INGREDIENT), zu der die Sperre gehört.';
COMMENT ON COLUMN household_rule_exclusion.ingredient_name IS 'Der Name der gesperrten Zutat.';

-- Die Ausschlüsse einer Regel.
CREATE INDEX household_rule_exclusion_rule_idx ON household_rule_exclusion (rule_id);
