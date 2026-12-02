import { RecipeSummary, filterRecipes } from './recipe.model';

/**
 * Issue #45: Ein Rezept ohne Webquelle trägt keine Adresse. Die Suche darf
 * daran nicht werfen — und eine Suche nach einer Adresse trifft ein solches
 * Rezept nicht.
 */
describe('filterRecipes', () => {
  const recipe = (id: number, title: string, sourceUrl: string | null): RecipeSummary => ({
    id,
    title,
    sourceUrl,
    baseServings: 4,
    activeMinutes: 20,
    totalMinutes: 45,
    categories: ['PRODUCE'],
    totalPrice: 12.5,
  });

  const recipes = [
    recipe(1, 'Linsencurry', null),
    recipe(2, 'Kartoffelsuppe', 'https://b.example/2'),
  ];

  it('does not throw when a recipe has no web source', () => {
    expect(() => filterRecipes(recipes, 'linsen', null)).not.toThrow();
  });

  it('does not match a recipe without a web source when searching for an address', () => {
    const found = filterRecipes(recipes, 'b.example', null);

    expect(found.map((entry) => entry.id)).toEqual([2]);
  });

  it('matches a recipe without a web source by its title', () => {
    const found = filterRecipes(recipes, 'linsen', null);

    expect(found.map((entry) => entry.id)).toEqual([1]);
  });

  it('shows every recipe when the search is empty', () => {
    const found = filterRecipes(recipes, '  ', null);

    expect(found.map((entry) => entry.id)).toEqual([1, 2]);
  });
});
