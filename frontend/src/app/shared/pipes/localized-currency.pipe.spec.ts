import { CurrencyPipe, registerLocaleData } from '@angular/common';
import localeAr from '@angular/common/locales/ar';
import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { AppLang, LanguageService } from '../../core/services/language.service';
import { LocalizedCurrencyPipe } from './localized-currency.pipe';

describe('LocalizedCurrencyPipe', () => {
  let pipe: LocalizedCurrencyPipe;
  const language = signal<AppLang>('en');

  beforeEach(() => {
    language.set('en');
    registerLocaleData(localeAr, 'ar');
    TestBed.configureTestingModule({
      providers: [
        CurrencyPipe,
        { provide: LanguageService, useValue: { currentLang: language } },
      ],
    });
    pipe = TestBed.runInInjectionContext(() => new LocalizedCurrencyPipe());
  });

  it('formats EGP and USD as currency codes in the active language', () => {
    const englishEgp = pipe.transform(1_234_567.5, 'EGP');
    const englishUsd = pipe.transform(1_234.5, 'USD');

    expect(englishEgp).toContain('EGP');
    expect(englishEgp).toContain('1,234,567.5');
    expect(englishUsd).toContain('USD');

    language.set('ar');
    const arabicEgp = pipe.transform(1_234_567.5, 'EGP');

    expect(arabicEgp).toContain('EGP');
    expect(arabicEgp).not.toBe(englishEgp);
  });

  it('returns null when there is no monetary value or currency code', () => {
    expect(pipe.transform(null, 'EGP')).toBeNull();
    expect(pipe.transform(100, null)).toBeNull();
  });
});
