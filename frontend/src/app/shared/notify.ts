import { Injectable, inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { TranslateService } from '@ngx-translate/core';
import { problemMessage } from '../core/api/api-client';

/** User feedback: success messages (translation keys) and translated API errors. */
@Injectable({ providedIn: 'root' })
export class Notify {
  private readonly snack = inject(MatSnackBar);
  private readonly translate = inject(TranslateService);

  ok(key: string): void {
    this.snack.open(this.translate.instant(key), undefined, { duration: 3000, panelClass: 'snack-ok' });
  }

  error(err: unknown): void {
    this.snack.open(problemMessage(err), this.translate.instant('common.close'), {
      duration: 8000,
      panelClass: 'snack-error',
    });
  }
}
