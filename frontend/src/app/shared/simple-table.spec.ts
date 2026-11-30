import { amount } from './simple-table';

describe('amount', () => {
  it('formats BigDecimal values (numbers or strings) with two decimals', () => {
    expect(amount(119000).replace(/\s/g, ' ')).toBe('119 000,00');
    expect(amount('-1500.5').replace(/\s/g, ' ')).toBe('-1 500,50');
  });

  it('keeps empty and non-numeric values readable', () => {
    expect(amount(null)).toBe('');
    expect(amount('')).toBe('');
    expect(amount('n/a')).toBe('n/a');
  });
});
