import { listingQuantitySchema } from '@agriconnect/shared';
import { validateOnly } from './validate-only';

const resolve = validateOnly(listingQuantitySchema);
const run = (values: Parameters<typeof resolve>[0]) => resolve(values, undefined, {} as never);

describe('validateOnly', () => {
  it('garde les valeurs saisies quand elles sont valides', async () => {
    const values = { quantity: '12,5', unitCode: 'KG', priceXof: '25 000', negotiable: true };
    expect(await run(values)).toEqual({ values, errors: {} });
  });

  it('renvoie la première erreur de chaque champ', async () => {
    const result = await run({ quantity: '0', unitCode: '', priceXof: 'x', negotiable: true });
    expect(result.values).toEqual({});
    expect(result.errors).toMatchObject({
      quantity: { message: 'quantityInvalid' },
      unitCode: { message: 'required' },
      priceXof: { message: 'priceInvalid' },
    });
  });
});
