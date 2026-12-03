import { availableActions, type PurchaseRequest } from './purchase-requests';

jest.mock('@/api/client', () => ({ api: {} }));

function request(overrides: Partial<PurchaseRequest>): PurchaseRequest {
  return { id: 'r1', kind: 'TARGETED', status: 'PENDING', viewerRole: 'BUYER', ...overrides };
}

describe('availableActions', () => {
  it('lets the seller answer a pending request', () => {
    expect(availableActions(request({ viewerRole: 'SELLER' }))).toEqual(['accept', 'decline']);
    expect(availableActions(request({ viewerRole: 'SELLER', status: 'ACCEPTED' }))).toEqual([]);
  });

  it('lets the buyer withdraw a pending request or close an open need', () => {
    expect(availableActions(request({}))).toEqual(['cancel']);
    expect(availableActions(request({ kind: 'OPEN', status: 'OPEN' }))).toEqual(['cancel']);
    expect(availableActions(request({ status: 'EXPIRED' }))).toEqual([]);
  });

  it('gives producers reading an open need no action', () => {
    expect(
      availableActions(request({ kind: 'OPEN', status: 'OPEN', viewerRole: 'PRODUCER' })),
    ).toEqual([]);
  });
});
