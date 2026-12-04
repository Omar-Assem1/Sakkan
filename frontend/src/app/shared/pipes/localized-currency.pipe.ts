import { CurrencyPipe } from '@angular/common';
import { Pipe, PipeTransform, inject } from '@angular/core';
import { LanguageService } from '../../core/services/language.service';

/** Formats money with a visible currency code and the currently selected language's separators. */
@Pipe({
  name: 'localizedCurrency',
  standalone: true,
  pure: false,
})
export class LocalizedCurrencyPipe implements PipeTransform {
  private readonly language = inject(LanguageService);

  transform(
    value: number | string | null | undefined,
    currencyCode: string | null | undefined,
    digitsInfo = '1.0-2',
  ): string | null {
    if (value == null || !currencyCode) {
      return null;
    }

    const locale = this.language.currentLang() === 'ar' ? 'ar' : 'en-US';
    return new CurrencyPipe(locale).transform(value, currencyCode, 'code', digitsInfo, locale);
  }
}
