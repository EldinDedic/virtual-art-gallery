import {Component, effect, ElementRef, input, signal, viewChild} from '@angular/core';
import {QrPurpose} from './order.model';

@Component({
  selector: 'vag-order-qr',
  template: `
    <figure>
      <canvas #code role="img" [attr.aria-label]="label() + ' für ' + title()"></canvas>
      <figcaption>
        <strong>{{label()}}</strong>
        <span>{{title()}}</span>
        @if (failed()) {
          <span role="alert">QR-Code konnte nicht geladen werden. Bitte aktualisiere die Seite.</span>
        } @else {
          <span>Bitte zusammen mit einem Lichtbildausweis vorzeigen.</span>
        }
      </figcaption>
    </figure>
  `,
  styles: `
    figure { display: flex; flex-wrap: wrap; align-items: center; gap: .75rem; width: fit-content; max-width: 100%;
      background: #f8f6fb; border: 1px solid #e3deea; border-radius: .75rem; padding: .8rem; margin: 1rem 0; }
    canvas { width: 205px; max-width: 100%; height: auto; aspect-ratio: 1; background: white; }
    figcaption { flex: 1 1 11rem; display: grid; gap: .4rem; max-width: 16rem; overflow-wrap: anywhere; line-height: 1.4; }
    strong { color: #473853; font-size: 1rem; }
  `
})
export class OrderQrComponent {
  readonly token = input.required<string>();
  readonly purpose = input.required<QrPurpose>();
  readonly title = input.required<string>();
  private readonly code = viewChild.required<ElementRef<HTMLCanvasElement>>('code');
  protected readonly failed = signal(false);

  protected label(): string {
    return this.purpose() === 'RENTAL_RETURN' ? 'QR-Code für die Rückgabe' : 'QR-Code für die Abholung';
  }

  constructor() {
    effect(onCleanup => {
      const token = this.token();
      const canvas = this.code().nativeElement;
      canvas.width = 0;
      this.failed.set(false);
      let active = true;
      onCleanup(() => active = false);
      import('qrcode').then(module => {
        if (active) return module.default.toCanvas(canvas, token, {margin: 4, scale: 10, errorCorrectionLevel: 'M'});
        return;
      }).catch(() => { if (active) this.failed.set(true); });
    });
  }
}
