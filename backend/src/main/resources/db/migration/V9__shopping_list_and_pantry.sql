-- Einkaufsliste und Vorratsbestand (Issue #38, Phase 2).
--
-- Die Einkaufsliste ist eine Ableitung (aktiver Plan + eigene Artikel −
-- Vorratsbestand): die eigenen Artikel sind Zeilen in shopping_list_item, die
-- abgeleiteten Artikel leben im Zustand (shopping_list_state) und haben keine
-- eigene Zeile. Der Vorratsbestand gehört zum Haushalt.

-- Die eigenen Einkaufsartikel eines Haushalts.
CREATE TABLE shopping_list_item (
    id           BIGSERIAL    PRIMARY KEY,
    household_id BIGINT       NOT NULL REFERENCES household(id) ON DELETE CASCADE,
    name         VARCHAR(200) NOT NULL,
    amount       NUMERIC(12,2),
    unit         VARCHAR(50),
    price        NUMERIC(12,2),
    category     VARCHAR(20),
    checked      BOOLEAN      NOT NULL DEFAULT FALSE,
    checked_at   TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE shopping_list_item IS 'Ein eigener Einkaufsartikel eines Haushalts.';
COMMENT ON COLUMN shopping_list_item.name IS 'Die Bezeichnung des Artikels.';
COMMENT ON COLUMN shopping_list_item.amount IS 'Die Menge — leer, wenn keine Menge feststeht.';
COMMENT ON COLUMN shopping_list_item.unit IS 'Die Einheit der Menge.';
COMMENT ON COLUMN shopping_list_item.price IS 'Der Preis des Artikels in Euro.';
COMMENT ON COLUMN shopping_list_item.category IS 'Die Abteilung, unter der der Artikel steht.';
COMMENT ON COLUMN shopping_list_item.checked IS 'Ob der Artikel abgehakt wurde.';
COMMENT ON COLUMN shopping_list_item.checked_at IS 'Wann der Artikel abgehakt wurde.';

-- Die eigenen Artikel eines Haushalts.
CREATE INDEX shopping_list_item_household_idx ON shopping_list_item (household_id);

-- Der Abhakzustand der abgeleiteten Artikel: die Artikel haben keine Zeile in
-- shopping_list_item, ihr Zustand steht hier.
CREATE TABLE shopping_list_state (
    id            BIGSERIAL    PRIMARY KEY,
    household_id  BIGINT       NOT NULL REFERENCES household(id) ON DELETE CASCADE,
    period_start  DATE         NOT NULL,
    plan_entry_id BIGINT       NOT NULL REFERENCES meal_plan_entry(id) ON DELETE CASCADE,
    ingredient_id BIGINT       NOT NULL REFERENCES recipe_ingredient(id) ON DELETE CASCADE,
    bought_amount NUMERIC(12,2),
    bought_at     TIMESTAMPTZ  NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Je Zutat eines Planabends gibt es höchstens einen Zustand.
    UNIQUE (plan_entry_id, ingredient_id)
);

COMMENT ON TABLE shopping_list_state IS 'Der Abhakzustand eines abgeleiteten Einkaufsartikels.';
COMMENT ON COLUMN shopping_list_state.period_start IS 'Der Beginn der Planperiode, zu der der Zustand gehört.';
COMMENT ON COLUMN shopping_list_state.plan_entry_id IS 'Der Planabend, aus dem der Artikel stammt.';
COMMENT ON COLUMN shopping_list_state.ingredient_id IS 'Die Zutat des Planabends.';
COMMENT ON COLUMN shopping_list_state.bought_amount IS 'Die abgeholte Menge.';
COMMENT ON COLUMN shopping_list_state.bought_at IS 'Wann der Artikel abgehakt wurde.';

-- Die Zustände einer Planperiode.
CREATE INDEX shopping_list_state_period_idx ON shopping_list_state (household_id, period_start);

-- Der Vorratsbestand eines Haushalts.
CREATE TABLE pantry_stock (
    id           BIGSERIAL    PRIMARY KEY,
    household_id BIGINT       NOT NULL REFERENCES household(id) ON DELETE CASCADE,
    name         VARCHAR(200) NOT NULL,
    amount       NUMERIC(12,2) NOT NULL DEFAULT 0,
    unit         VARCHAR(50)  NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- Je Haushalt gibt es einen Bestand je (Name, Einheit).
    UNIQUE (household_id, name, unit)
);

COMMENT ON TABLE pantry_stock IS 'Der Vorratsbestand eines Haushalts.';
COMMENT ON COLUMN pantry_stock.name IS 'Die Bezeichnung des Artikels.';
COMMENT ON COLUMN pantry_stock.amount IS 'Die vorhandene Menge.';
COMMENT ON COLUMN pantry_stock.unit IS 'Die Einheit der Menge.';
COMMENT ON COLUMN pantry_stock.updated_at IS 'Wann sich der Bestand zuletzt geändert hat.';

-- Der Vorratsbestand eines Haushalts.
CREATE INDEX pantry_stock_household_idx ON pantry_stock (household_id, name);

-- Eine Bestandsbuchung: Zugang, Abgang oder Korrektur.
CREATE TABLE pantry_movement (
    id           BIGSERIAL    PRIMARY KEY,
    household_id BIGINT       NOT NULL REFERENCES household(id) ON DELETE CASCADE,
    stock_id     BIGINT       NOT NULL REFERENCES pantry_stock(id) ON DELETE CASCADE,
    amount       NUMERIC(12,2) NOT NULL,
    reason       VARCHAR(20)  NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE pantry_movement IS 'Eine Bestandsbuchung: Zugang, Abgang oder Korrektur.';
COMMENT ON COLUMN pantry_movement.stock_id IS 'Der Bestandsartikel, der gebucht wurde.';
COMMENT ON COLUMN pantry_movement.amount IS 'Die gebuchte Menge — beim Abgang negativ.';
COMMENT ON COLUMN pantry_movement.reason IS 'BOUGHT, CONSUMED oder CORRECTED.';

-- Die Buchungen eines Bestandsartikels.
CREATE INDEX pantry_movement_stock_idx ON pantry_movement (stock_id, created_at);
