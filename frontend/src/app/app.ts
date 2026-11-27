import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { Toast } from './core/toast';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet],
  template: `
    <router-outlet />
    @if (toast.message(); as m) {
      <div class="toast" role="status" (click)="toast.fermer()">
        <strong>{{ m.texte }}</strong>
        @for (a of m.avertissements; track a) {
          <span class="toast-avertissement">{{ a }}</span>
        }
      </div>
    }
  `,
})
export class App {
  protected readonly toast = inject(Toast);
}
