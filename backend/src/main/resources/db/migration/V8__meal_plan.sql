-- Essensplan: aktiver Plan, Entwürfe und ihre Verstöße (Issue #38, Phase 2).
--
-- Der Plan ist eine Ableitung des Haushalts: alle Tabellen tragen
-- household_id und hängen mit ON DELETE CASCADE am Haushalt. Die Zuordnung zu
-- Plan, Entwurf und Rezept läuft über reine Spalten — ohne @ManyToOne.

-- Der aktive Plan eines Haushalts.
CREATE TABLE meal_plan (
    id           BIGSERIAL   PRIMARY KEY,
    household_id BIGINT      NOT NULL REFERENCES household(id) ON DELETE CASCADE,
    status       VARCHAR(20) NOT NULL,
    period_start DATE        NOT NULL,
    period_end   DATE        NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

COMMENT ON TABLE meal_plan IS 'Der Wochenplan eines Haushalts.';
COMMENT ON COLUMN meal_plan.status IS 'ACTIVE (genau ein aktiver Plan je Haushalt) oder ENDED (der Plan ist abgeschlossen).';
COMMENT ON COLUMN meal_plan.period_start IS 'Der erste Abend des Plans.';
COMMENT ON COLUMN meal_plan.period_end IS 'Der letzte Abend des Plans — der Plan endet an diesem Abend.';
COMMENT ON COLUMN meal_plan.created_at IS 'Wann der Plan freigegeben wurde.';

-- Die Abende eines Plans: je Abend genau ein Gericht.
CREATE TABLE meal_plan_entry (
    id           BIGSERIAL   PRIMARY KEY,
    household_id BIGINT      NOT NULL REFERENCES household(id) ON DELETE CASCADE,
    meal_plan_id BIGINT      NOT NULL REFERENCES meal_plan(id) ON DELETE CASCADE,
    plan_date    DATE        NOT NULL,
    recipe_id    BIGINT      REFERENCES recipe(id) ON DELETE SET NULL,
    servings     INTEGER     NOT NULL DEFAULT 2,
    position     INTEGER     NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

COMMENT ON TABLE meal_plan_entry IS 'Ein Abend im aktiven Plan: ein Gericht mit der Portionszahl des Haushalts.';
COMMENT ON COLUMN meal_plan_entry.meal_plan_id IS 'Der Plan, zu dem der Abend gehört.';
COMMENT ON COLUMN meal_plan_entry.plan_date IS 'Der Kalendertag des Abends.';
COMMENT ON COLUMN meal_plan_entry.recipe_id IS 'Das Rezept des Abends — leer, wenn das Rezept nicht (mehr) existiert.';
COMMENT ON COLUMN meal_plan_entry.servings IS 'Die Portionszahl des Haushalts an diesem Abend.';
COMMENT ON COLUMN meal_plan_entry.position IS 'Reihenfolge der Abende im Plan, lückenlos 0..n.';

-- Genau ein aktiver Plan je Haushalt: der partielle Index lässt nur einen
-- Plan mit dem Status ACTIVE zu.
CREATE UNIQUE INDEX meal_plan_active_idx ON meal_plan (household_id) WHERE status = 'ACTIVE';

-- Die Abende eines Plans in ihrer Reihenfolge.
CREATE INDEX meal_plan_entry_plan_idx ON meal_plan_entry (meal_plan_id, position);
-- Der Abruf der Rezepte eines Haushalts (Löschen nur, wenn kein Plan sie nutzt).
CREATE INDEX meal_plan_entry_recipe_idx ON meal_plan_entry (recipe_id);

-- Ein Entwurf: der noch nicht freigegebene Planvorschlag.
CREATE TABLE meal_plan_draft (
    id           BIGSERIAL    PRIMARY KEY,
    household_id BIGINT       NOT NULL REFERENCES household(id) ON DELETE CASCADE,
    status       VARCHAR(20)  NOT NULL,
    period_start DATE         NOT NULL,
    period_end   DATE         NOT NULL,
    plan_value   NUMERIC(12,2) NOT NULL DEFAULT 0,
    net_value    NUMERIC(12,2) NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE meal_plan_draft IS 'Ein Planentwurf eines Haushalts.';
COMMENT ON COLUMN meal_plan_draft.status IS 'OPEN, RELEASED oder DISCARDED.';
COMMENT ON COLUMN meal_plan_draft.period_start IS 'Der erste Abend des Entwurfs.';
COMMENT ON COLUMN meal_plan_draft.period_end IS 'Der letzte Abend des Entwurfs.';
COMMENT ON COLUMN meal_plan_draft.plan_value IS 'Planwert: die Summe der skalierten Rezeptpreise (Euro).';
COMMENT ON COLUMN meal_plan_draft.net_value IS 'Nettowert: die Einkaufsliste nach Vorratsabzug (Euro).';
COMMENT ON COLUMN meal_plan_draft.created_at IS 'Wann der Entwurf erzeugt wurde.';

-- Die offenen Entwürfe eines Haushalts.
CREATE INDEX meal_plan_draft_household_idx ON meal_plan_draft (household_id, status);

-- Die Abende eines Entwurfs: je Abend genau ein Gericht (noch ohne Rezept).
CREATE TABLE meal_plan_draft_entry (
    id                 BIGSERIAL    PRIMARY KEY,
    household_id       BIGINT       NOT NULL REFERENCES household(id) ON DELETE CASCADE,
    draft_id           BIGINT       NOT NULL REFERENCES meal_plan_draft(id) ON DELETE CASCADE,
    plan_date          DATE         NOT NULL,
    recipe_id          BIGINT       REFERENCES recipe(id) ON DELETE SET NULL,
    proposed_title     VARCHAR(300),
    proposed_source_url VARCHAR(1000),
    servings           INTEGER      NOT NULL DEFAULT 2,
    position           INTEGER      NOT NULL,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE meal_plan_draft_entry IS 'Ein Abend in einem Planentwurf — das Gericht kann noch fehlen.';
COMMENT ON COLUMN meal_plan_draft_entry.draft_id IS 'Der Entwurf, zu dem der Abend gehört.';
COMMENT ON COLUMN meal_plan_draft_entry.plan_date IS 'Der Kalendertag des Abends.';
COMMENT ON COLUMN meal_plan_draft_entry.recipe_id IS 'Das Rezept des Abends — leer, wenn das Rezept fehlt (AC20).';
COMMENT ON COLUMN meal_plan_draft_entry.proposed_title IS 'Der vom Modell vorgeschlagene Titel, solange kein Rezept vorliegt.';
COMMENT ON COLUMN meal_plan_draft_entry.proposed_source_url IS 'Die vorgeschlagene Quelle, solange kein Rezept vorliegt.';
COMMENT ON COLUMN meal_plan_draft_entry.servings IS 'Die Portionszahl des Haushalts an diesem Abend.';
COMMENT ON COLUMN meal_plan_draft_entry.position IS 'Reihenfolge der Abende im Entwurf, lückenlos 0..n.';

-- Die Abende eines Entwurfs in ihrer Reihenfolge.
CREATE INDEX meal_plan_draft_entry_draft_idx ON meal_plan_draft_entry (draft_id, position);
-- Der Abruf der Rezepte eines Haushalts (Löschen nur, wenn kein Entwurf sie nutzt).
CREATE INDEX meal_plan_draft_entry_recipe_idx ON meal_plan_draft_entry (recipe_id);

-- Die Regelverstöße eines Entwurfs: sie bleiben am Entwurf, wenn sich die
-- Hausregeln ändern (AC13).
CREATE TABLE meal_plan_draft_violation (
    id           BIGSERIAL    PRIMARY KEY,
    household_id BIGINT       NOT NULL REFERENCES household(id) ON DELETE CASCADE,
    draft_id     BIGINT       NOT NULL REFERENCES meal_plan_draft(id) ON DELETE CASCADE,
    rule_type    VARCHAR(30)  NOT NULL,
    message      VARCHAR(1000) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE meal_plan_draft_violation IS 'Ein Regelverstoß eines Planentwurfs.';
COMMENT ON COLUMN meal_plan_draft_violation.draft_id IS 'Der Entwurf, dessen Prüfung den Verstoß gefunden hat.';
COMMENT ON COLUMN meal_plan_draft_violation.rule_type IS 'Die Regelart, gegen die verstoßen wurde.';
COMMENT ON COLUMN meal_plan_draft_violation.message IS 'Der Verstöß in einem Satz — für die Oberfläche.';

-- Die Verstöße eines Entwurfs.
CREATE INDEX meal_plan_draft_violation_draft_idx ON meal_plan_draft_violation (draft_id);
