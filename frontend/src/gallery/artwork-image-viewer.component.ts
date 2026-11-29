import {HttpClient} from '@angular/common/http';
import {Component, DestroyRef, inject, input, OnInit, output} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';

interface DetailImage {
  imageUrl: string;
}

@Component({
  selector: 'vag-artwork-image-viewer',
  host: {
    '(window:resize)': 'resetZoom()',
    '(window:keydown.arrowleft)': 'keyboardChangeImage($event, -1)',
    '(window:keydown.arrowright)': 'keyboardChangeImage($event, 1)'
  },
  template: `
    <div class="image-viewer" [class.has-more-images]="images.length > 0">
      @if (images.length) {
        <button type="button" class="image-arrow" aria-label="Vorheriges Bild" aria-keyshortcuts="ArrowLeft"
                (click)="changeImage(-1)">
          <span class="chevron previous" aria-hidden="true"></span>
        </button>
      }
      <div #viewport class="image-viewport" role="group" tabindex="0"
           aria-label="Werkbild. Mit Mausrad oder Plus- und Minustaste zoomen."
           [class.zoomed]="scale > 1" [class.panning]="drag !== null"
           (wheel)="wheelZoom($event, viewport, image)"
           (keydown)="keyboardZoom($event, viewport, image)"
           (pointerdown)="startPan($event, viewport)" (pointermove)="pan($event, viewport, image)"
           (pointerup)="endPan()" (pointercancel)="endPan()" (lostpointercapture)="endPan()">
        <img #image [src]="source" [alt]="title()" [style.transform]="transform"
             draggable="false" (error)="imageError.emit($event)">
      </div>
      @if (images.length) {
        <button type="button" class="image-arrow" aria-label="Nächstes Bild" aria-keyshortcuts="ArrowRight"
                (click)="changeImage(1)">
          <span class="chevron" aria-hidden="true"></span>
        </button>
        <span class="image-position" aria-live="polite">Bild {{index + 1}} von {{images.length + 1}}</span>
      }
    </div>
  `,
  styles: `
    :host { display: block; min-inline-size: 0; }
    .image-viewer { display: grid; grid-template-columns: minmax(0, 1fr); align-items: center; gap: .4rem; }
    .has-more-images { grid-template-columns: 2rem minmax(0, 1fr) 2rem; }
    .image-viewport { overflow: hidden; min-inline-size: 0; cursor: zoom-in; }
    .image-viewport.zoomed { cursor: grab; touch-action: none; }
    .image-viewport.panning { cursor: grabbing; }
    .image-viewport img {
      display: block;
      width: 100%;
      height: auto;
      max-height: var(--artwork-image-max-height, 70dvh);
      margin: 0;
      object-fit: contain;
      transform-origin: 0 0;
      user-select: none;
    }
    .image-arrow {
      display: grid;
      place-items: center;
      min-block-size: 2.75rem;
      padding: 0;
      background: transparent;
      color: #76546b;
    }
    .image-arrow:hover, .image-arrow:focus-visible { background: #f3edf1; }
    .chevron { width: .65rem; height: .65rem; border: solid currentColor; border-width: 2px 2px 0 0; transform: rotate(45deg); }
    .chevron.previous { transform: rotate(-135deg); }
    .image-position { grid-column: 2; justify-self: center; color: #595959; }
  `
})
export class ArtworkImageViewerComponent implements OnInit {
  readonly artworkId = input.required<number>();
  readonly primarySource = input.required<string>();
  readonly title = input.required<string>();
  readonly imageError = output<Event>();
  images: DetailImage[] = [];
  index = 0;
  scale = 1;
  drag: {pointerId: number; x: number; y: number} | null = null;

  private x = 0;
  private y = 0;
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);

  ngOnInit(): void {
    this.http.get<DetailImage[]>(`/api/public/artworks/${this.artworkId()}/additional-images`)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: images => this.images = images,
        error: () => this.images = []
      });
  }

  get source(): string {
    return this.images[this.index - 1]?.imageUrl ?? this.primarySource();
  }

  get transform(): string {
    return `translate(${this.x}px, ${this.y}px) scale(${this.scale})`;
  }

  changeImage(direction: -1 | 1): void {
    const count = this.images.length + 1;
    this.index = (this.index + direction + count) % count;
    this.resetZoom();
  }

  keyboardChangeImage(event: Event, direction: -1 | 1): void {
    if (!this.images.length || event.defaultPrevented) return;
    const target = event.target;
    if (target instanceof HTMLElement && (target.isContentEditable || target.matches('input, select, textarea'))) return;

    event.preventDefault();
    this.changeImage(direction);
  }

  resetZoom(): void {
    this.scale = 1;
    this.x = 0;
    this.y = 0;
    this.endPan();
  }

  wheelZoom(event: WheelEvent, viewport: HTMLElement, image: HTMLImageElement): void {
    if (event.ctrlKey || !event.deltaY || !image.naturalWidth) return;

    const bounds = viewport.getBoundingClientRect();
    const unit = event.deltaMode === 1 ? 16 : event.deltaMode === 2 ? bounds.height : 1;
    const nextScale = this.limitScale(this.scale * Math.exp(-event.deltaY * unit * .0025));
    if (this.scale === 1 && nextScale === 1) return;

    event.preventDefault();
    this.zoomAt(nextScale, event.clientX - bounds.left, event.clientY - bounds.top, bounds, image);
  }

  keyboardZoom(event: KeyboardEvent, viewport: HTMLElement, image: HTMLImageElement): void {
    if (event.ctrlKey || event.metaKey || event.altKey || !image.naturalWidth) return;
    if (event.key === '0') {
      event.preventDefault();
      this.resetZoom();
      return;
    }
    if (!['+', '=', '-'].includes(event.key)) return;

    event.preventDefault();
    const bounds = viewport.getBoundingClientRect();
    const nextScale = this.limitScale(event.key === '-' ? this.scale / 1.25 : this.scale * 1.25);
    this.zoomAt(nextScale, bounds.width / 2, bounds.height / 2, bounds, image);
  }

  startPan(event: PointerEvent, viewport: HTMLElement): void {
    if (this.scale <= 1 || event.button !== 0 || this.drag) return;
    event.preventDefault();
    viewport.setPointerCapture(event.pointerId);
    this.drag = {pointerId: event.pointerId, x: event.clientX, y: event.clientY};
  }

  pan(event: PointerEvent, viewport: HTMLElement, image: HTMLImageElement): void {
    if (this.drag?.pointerId !== event.pointerId || !image.naturalWidth) return;
    this.moveTo(this.x + event.clientX - this.drag.x, this.y + event.clientY - this.drag.y,
      viewport.getBoundingClientRect(), image);
    this.drag = {pointerId: event.pointerId, x: event.clientX, y: event.clientY};
  }

  endPan(): void {
    this.drag = null;
  }

  private limitScale(scale: number): number {
    return Math.max(1, Math.min(scale, 8));
  }

  private zoomAt(scale: number, x: number, y: number, bounds: DOMRect, image: HTMLImageElement): void {
    if (scale === 1) {
      this.resetZoom();
      return;
    }
    const ratio = scale / this.scale;
    this.scale = scale;
    this.moveTo(x - (x - this.x) * ratio, y - (y - this.y) * ratio, bounds, image);
  }

  private moveTo(x: number, y: number, bounds: DOMRect, image: HTMLImageElement): void {
    const fit = Math.min(bounds.width / image.naturalWidth, bounds.height / image.naturalHeight);
    this.x = this.limitOffset(x, bounds.width, image.naturalWidth * fit);
    this.y = this.limitOffset(y, bounds.height, image.naturalHeight * fit);
  }

  private limitOffset(offset: number, viewportSize: number, imageSize: number): number {
    // object-fit centers the image in the element before the transform.
    const padding = (viewportSize - imageSize) / 2 * this.scale;
    const travel = viewportSize - imageSize * this.scale;
    return (travel > 0 ? travel / 2 : Math.min(0, Math.max(travel, offset + padding))) - padding;
  }
}
