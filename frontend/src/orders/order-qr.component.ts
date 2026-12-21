import {Component, effect, ElementRef, input, signal, viewChild} from '@angular/core';
import {QrPurpose} from './order.model';

@Component({
  selector: 'vag-order-qr',
  template: `
    <figure>
      <figcaption>
        <strong>{{label()}}</strong>
        <span>{{title()}}</span>
        @if (failed()) {
          <span role="alert">QR-Code konnte nicht geladen werden. Bitte aktualisiere die Seite.</span>
        } @else {
          <span>Bitte zusammen mit einem Lichtbildausweis vorzeigen.</span>
        }
      </figcaption>
      <canvas #code role="img" [attr.aria-label]="label() + ' für ' + title()" [hidden]="failed()"></canvas>
    </figure>
  `,
  styles: `
    figure { display: grid; grid-template-columns: minmax(0, 1fr); margin: 0; }
    figcaption { display: grid; gap: .35rem; padding: .35rem .45rem; color: #29262b;
      background: #f8f6fb; overflow-wrap: anywhere; line-height: 1.4; font-size: .9375rem; }
    /* qrcode setzt die Pixeldimensionen zusätzlich als Inline-Stil. */
    canvas { width: 100% !important; height: auto !important; aspect-ratio: 1; background: white; }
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
