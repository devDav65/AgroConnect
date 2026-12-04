import { describe, expect, it } from 'vitest';
import { scaledSize } from './identity-photo';

describe('scaledSize', () => {
  it('keeps a small photo', () => {
    expect(scaledSize(800, 600)).toEqual({ width: 800, height: 600 });
  });

  it('limits the longest side to 1280 px, keeping the ratio', () => {
    expect(scaledSize(4000, 3000)).toEqual({ width: 1280, height: 960 });
    expect(scaledSize(3000, 4000)).toEqual({ width: 960, height: 1280 });
  });
});
