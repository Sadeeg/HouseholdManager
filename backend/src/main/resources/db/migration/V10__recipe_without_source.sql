-- Das Rezept ohne Webquelle (Issue #45).
--
-- Ein Rezept kann aus dem Gerichtstitel erzeugt werden: das Modell erfindet
-- die Zutaten, und es gibt keine Quelle, aus der das Rezept übernommen
-- wurde. Die Quell-URL wird deshalb nullable.
--
-- Die Eindeutigkeit je Haushalt (UNIQUE (household_id, source_url)) bleibt
-- bestehen: Postgres nimmt NULL vom eindeutigen Vergleich aus — mehrere
-- Rezepte ohne Quelle sind also möglich, zwei Rezepte mit derselben Quelle
-- im selben Haushalt weiterhin nicht.

ALTER TABLE recipe ALTER COLUMN source_url DROP NOT NULL;

COMMENT ON COLUMN recipe.source_url IS
    'Die Quelle, aus der das Rezept übernommen wurde — leer, wenn das Rezept aus dem Gerichtstitel erzeugt wurde.';
