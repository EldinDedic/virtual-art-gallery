import {HttpClient} from '@angular/common/http';
import {Component, computed, DestroyRef, inject, input, OnInit, output} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {catchError, forkJoin, map, of, switchMap} from 'rxjs';
import {originalRoomEtag, roomPhoto, roomPlacement} from './artwork-room';
import {CustomerWallComponent} from './customer-wall.component';

interface DetailImage {
  imageUrl: string;
}

@Component({
  selector: 'vag-artwork-image-viewer',
  imports: [CustomerWallComponent],
  host: {
    '(window:resize)': 'resetZoom()',
    '(window:keydown.arrowleft)': 'keyboardChangeImage($event, -1)',
    '(window:keydown.arrowright)': 'keyboardChangeImage($event, 1)'
  },
  template: `
    @if (wallView) {
      <vag-customer-wall [artworkId]="artworkId()" [gallerySource]="gallerySource()" [title]="title()" [size]="size()" />
    } @else {
    <div #viewport class="image-viewport" role="group" tabindex="0"
         aria-label="Werkbild. Mit Mausrad oder Plus- und Minustaste zoomen."
         [class.zoomed]="scale > 1" [class.panning]="drag !== null"
         (wheel)="wheelZoom($event, viewport, roomView ? stage : image)"
         (keydown)="keyboardZoom($event, viewport, roomView ? stage : image)"
         (pointerdown)="startPan($event, viewport)" (pointermove)="pan($event, viewport, roomView ? stage : image)"
         (pointerup)="endPan()" (pointercancel)="endPan()" (lostpointercapture)="endPan()">
      <div #stage class="image-stage" [class.room]="roomView" [style.transform]="roomView ? transform : null">
        <img #image [src]="roomView ? roomPhoto : source" [alt]="roomView ? 'Wohnraum mit Sofa' : title()"
             [style.transform]="roomView ? null : transform" draggable="false"
             (error)="roomView ? disableRoom() : imageError.emit($event)">
        @if (roomView) {
          <div class="room-placement" [style.width.%]="placement().width" [style.height.%]="placement().height">
            <img class="artwork-room-frame" [src]="gallerySource()" [alt]="title() + ' im Rahmen über dem Sofa'"
                 draggable="false" (error)="imageError.emit($event)">
          </div>
        }
      </div>
    </div>
    }
    <div class="image-pagination">
      @if (imageCount > 1) {
        <button type="button" class="image-arrow" aria-label="Vorheriges Bild" aria-keyshortcuts="ArrowLeft"
                (click)="changeImage(-1)">
          <span class="chevron previous" aria-hidden="true"></span>
        </button>
      }
      <span class="image-position" aria-live="polite">Bild {{index + 1}} von {{imageCount}}</span>
      @if (imageCount > 1) {
        <button type="button" class="image-arrow" aria-label="Nächstes Bild" aria-keyshortcuts="ArrowRight"
                (click)="changeImage(1)">
          <span class="chevron" aria-hidden="true"></span>
        </button>
      }
      @if (roomView && placement().note) { <span class="room-note">{{placement().note}}</span> }
    </div>
  `,
  styles: `
    :host {
      display: grid;
      min-inline-size: 0;
      grid-template-columns: minmax(0, 1fr);
      grid-template-rows: 42dvh auto;
      row-gap: .35rem;
    }
    .image-viewport {
      display: grid;
      container-type: size;
      grid-template-columns: minmax(0, 1fr);
      grid-template-rows: minmax(0, 1fr);
      align-items: start;
      justify-items: center;
      overflow: hidden;
    }
    .image-viewport.zoomed { cursor: grab; touch-action: none; }
    .image-viewport.panning { cursor: grabbing; }
    .image-viewport img {
      display: block;
      inline-size: auto;
      block-size: auto;
      max-inline-size: 100%;
      max-block-size: 100%;
      margin: 0;
      cursor: zoom-in;
      transform-origin: 0 0;
      user-select: none;
    }
    .image-viewport.zoomed img { cursor: inherit; }
    .image-stage { display: contents; }
    .image-stage.room {
      display: block;
      position: relative;
      inline-size: min(100%, calc(100cqh * 784 / 557));
      aspect-ratio: 784 / 557;
      transform-origin: 0 0;
    }
    .room > img { inline-size: 100%; block-size: 100%; }
    .room-placement {
      position: absolute;
      left: calc(388 / 784 * 100%);
      top: calc(190 / 557 * 100%);
      transform: translate(-50%, -50%);
      container-type: size;
    }
    .room-placement img {
      --frame-unit: min(.25cqw, .25cqh);
      inline-size: 100%;
      block-size: 100%;
      object-fit: contain;
    }
    .room-note { color: #59473c; font-size: .8rem; }
    .image-pagination {
      display: grid;
      grid-template-columns: 2.75rem minmax(10ch, max-content) 2.75rem minmax(0, 1fr);
      align-items: center;
      justify-content: start;
      gap: .35rem;
      min-block-size: 2.75rem;
    }
    .image-arrow {
      display: grid;
      place-items: center;
      min-inline-size: 2.75rem;
      min-block-size: 2.75rem;
      padding: 0;
      background: transparent;
      color: #76546b;
    }
    .image-arrow:hover, .image-arrow:focus-visible { background: #f3edf1; }
    .chevron { width: .65rem; height: .65rem; border: solid currentColor; border-width: 2px 2px 0 0; transform: rotate(45deg); }
    .chevron.previous { transform: rotate(-135deg); }
    .image-position { grid-column: 2; color: #595959; font-variant-numeric: tabular-nums; }
  `
})
export class ArtworkImageViewerComponent implements OnInit {
  readonly artworkId = input.required<number>();
  readonly primarySource = input.required<string>();
  readonly gallerySource = input.required<string>();
  readonly title = input.required<string>();
  readonly size = input<string | null>();
  readonly customer = input(false);
  readonly imageError = output<Event>();
  readonly roomPhoto = roomPhoto;
  readonly placement = computed(() => roomPlacement(this.size()));
  private roomAvailable = true;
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
      .pipe(
        switchMap(images => images.length ? forkJoin(images.map(image =>
          this.http.head(image.imageUrl, {observe: 'response'}).pipe(
            map(response => response.headers.get('ETag') === originalRoomEtag ? null : image),
            catchError(() => of(image))
          )
        )) : of([])),
        takeUntilDestroyed(this.destroyRef)
      ).subscribe({
        next: images => {
          const wasPreview = this.index > this.images.length;
          const previousCount = this.images.length;
          this.images = images.filter((image): image is DetailImage => image !== null);
          if (wasPreview) this.index += this.images.length - previousCount;
        },
        error: () => this.images = []
      });
  }

  get imageCount(): number {
    return 1 + this.images.length + Number(this.roomAvailable) + Number(this.customer());
  }

  get roomView(): boolean {
    return this.roomAvailable && this.index === this.images.length + 1;
  }

  get wallView(): boolean {
    return this.customer() && this.index === this.imageCount - 1;
  }

  get source(): string {
    return this.images[this.index - 1]?.imageUrl ?? this.primarySource();
  }

  disableRoom(): void {
    this.index = 0;
    this.roomAvailable = false;
    this.resetZoom();
  }

  get transform(): string {
    return `translate(${this.x}px, ${this.y}px) scale(${this.scale})`;
  }

  changeImage(direction: -1 | 1): void {
    const count = this.imageCount;
    this.index = (this.index + direction + count) % count;
    this.resetZoom();
  }

  keyboardChangeImage(event: Event, direction: -1 | 1): void {
    if (this.imageCount < 2 || event.defaultPrevented) return;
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

  wheelZoom(event: WheelEvent, viewport: HTMLElement, image: HTMLElement): void {
    if (event.ctrlKey || !event.deltaY || !image.clientWidth || !image.contains(event.target as Node)) return;

    const bounds = viewport.getBoundingClientRect();
    const unit = event.deltaMode === 1 ? 16 : event.deltaMode === 2 ? bounds.height : 1;
    const nextScale = this.limitScale(this.scale * Math.exp(-event.deltaY * unit * .0025));
    if (this.scale === 1 && nextScale === 1) return;

    event.preventDefault();
    this.zoomAt(nextScale, event.clientX - bounds.left, event.clientY - bounds.top, bounds, image);
  }

  keyboardZoom(event: KeyboardEvent, viewport: HTMLElement, image: HTMLElement): void {
    if (event.ctrlKey || event.metaKey || event.altKey || !image.clientWidth) return;
    if (event.key === '0') {
      event.preventDefault();
      this.resetZoom();
      return;
    }
    if (!['+', '=', '-'].includes(event.key)) return;

    event.preventDefault();
    const bounds = viewport.getBoundingClientRect();
    const nextScale = this.limitScale(event.key === '-' ? this.scale / 1.25 : this.scale * 1.25);
    this.zoomAt(nextScale, bounds.width / 2, image.clientHeight / 2, bounds, image);
  }

  startPan(event: PointerEvent, viewport: HTMLElement): void {
    if (this.scale <= 1 || event.button !== 0 || this.drag) return;
    event.preventDefault();
    viewport.setPointerCapture(event.pointerId);
    this.drag = {pointerId: event.pointerId, x: event.clientX, y: event.clientY};
  }

  pan(event: PointerEvent, viewport: HTMLElement, image: HTMLElement): void {
    if (this.drag?.pointerId !== event.pointerId || !image.clientWidth) return;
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

  private zoomAt(scale: number, x: number, y: number, bounds: DOMRect, image: HTMLElement): void {
    if (scale === 1) {
      this.resetZoom();
      return;
    }
    const ratio = scale / this.scale;
    const imageX = x - (bounds.width - image.clientWidth) / 2;
    this.scale = scale;
    this.moveTo(imageX - (imageX - this.x) * ratio, y - (y - this.y) * ratio, bounds, image);
  }

  private moveTo(x: number, y: number, bounds: DOMRect, image: HTMLElement): void {
    this.x = this.limitOffset(x, bounds.width, image.clientWidth, .5);
    this.y = this.limitOffset(y, bounds.height, image.clientHeight);
  }

  private limitOffset(offset: number, viewportSize: number, imageSize: number, alignment = 0): number {
    const origin = (viewportSize - imageSize) * alignment;
    const travel = viewportSize - imageSize * this.scale;
    return (travel >= 0 ? travel * alignment : Math.min(0, Math.max(travel, offset + origin))) - origin;
  }
}
