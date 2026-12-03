import { toOfferFields, toOfferInput } from './trade';

jest.mock('@/api/client', () => ({ api: {} }));

describe('offer conversion', () => {
  it('builds the API body and omits empty optional fields', () => {
    expect(
      toOfferFields(
        { quantity: '12,5', unitPriceXof: '23 500', deliveryDate: null, note: '  ' },
        '2026-12-03',
      ),
    ).toEqual({ quantity: '12.5', unitPriceXof: 23500 });
    expect(
      toOfferFields(
        { quantity: '1', unitPriceXof: '1', deliveryDate: '2026-12-10', note: 'Lomé' },
        '2026-12-03',
      ),
    ).toEqual({ quantity: '1', unitPriceXof: 1, deliveryDate: '2026-12-10', note: 'Lomé' });
  });

  it('prefills a counter-offer from the last offer, without its note', () => {
    expect(
      toOfferInput({
        quantity: '20.000',
        unitPriceXof: 24000,
        deliveryDate: '2026-12-10',
        note: 'x',
      }),
    ).toEqual({ quantity: '20', unitPriceXof: '24000', deliveryDate: '2026-12-10', note: '' });
    expect(toOfferInput(undefined)).toEqual({
      quantity: '',
      unitPriceXof: '',
      deliveryDate: null,
      note: '',
    });
  });
});
