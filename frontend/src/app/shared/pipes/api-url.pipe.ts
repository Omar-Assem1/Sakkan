import { Pipe, PipeTransform } from '@angular/core';
import { resolveApiUrl } from '../../core/config/api-base-url';

/** Resolves backend-relative image/media URLs against API_BASE_URL when deployed cross-origin. */
@Pipe({
  name: 'apiUrl',
  standalone: true,
})
export class ApiUrlPipe implements PipeTransform {
  transform(value: string | null | undefined): string {
    return resolveApiUrl(value);
  }
}
