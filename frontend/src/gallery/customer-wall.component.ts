import {HttpClient} from '@angular/common/http';
import {Component, computed, DestroyRef, inject, input, OnDestroy, OnInit, signal} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';
import {FormsModule} from '@angular/forms';
import {ArtworkSizeInputComponent} from './artwork-size-input.component';
import {formatArtworkSize, parseArtworkSize} from './artwork-size';

const endpoint = '/api/customer/wall';
const maxBytes = 5 * 1024 * 1024;

@Component({
  selector: 'vag-customer-wall',
  imports: [FormsModule, ArtworkSizeInputComponent],
  host: {'(document:visibilitychange)': 'visibilityChanged()'},
  template: `
    <div class="wall-preview">
      <video #camera [hidden]="!cameraActive" autoplay muted playsinline aria-label="Kameravorschau"></video>
      @if (photoUrl && !cameraActive) {
        <div class="wall-photo" [style.--photo-ratio]="photoRatio()">
          <img [src]="photoUrl" alt="Ihre Wand" (load)="photoLoaded($event)">
          @if (placement(); as frame) {
            <div class="placement" [style.width.%]="frame.width" [style.height.%]="frame.height">
              <img class="artwork-room-frame" [src]="gallerySource()" [alt]="title() + ' an Ihrer Wand'"
                   (load)="matchGalleryFrame($event)">
            </div>
          }
        </div>
      }
    </div>
    <p class="instructions">Wandfoto hochladen oder frontal aufnehmen. Maße des sichtbaren Wandbereichs eingeben.</p>
    <div class="wall-actions">
      <input #file hidden type="file" accept="image/jpeg,image/png" (change)="chooseFile(file)">
      @if (cameraActive) {
        <button type="button" [disabled]="!cameraReady" (click)="snapshot(camera)">Snapshot erstellen</button>
        <button type="button" (click)="stopCamera()">Kamera schließen</button>
      } @else {
        <button type="button" [disabled]="busy" (click)="file.click()">Bild hochladen</button>
        <button type="button" [disabled]="busy" (click)="startCamera(camera)">Foto aufnehmen</button>
      }
    </div>
    <form #wallForm="ngForm" (ngSubmit)="save()">
      <vag-artwork-size-input caption="Wandmaße" name="wallSize" [ngModel]="wallSize()" (ngModelChange)="wallSize.set($event)"
                              required [disabled]="busy || cameraActive" />
      <div class="wall-actions">
        <button type="submit" [disabled]="busy || cameraActive || !photoUrl || wallForm.invalid || !changed">
          Referenz speichern
        </button>
        @if (savedSize) {
          <button type="button" [disabled]="busy || cameraActive" (click)="deleteWall()">Referenz löschen</button>
        }
      </div>
    </form>
    @if (error) { <p role="alert">{{error}}</p> }
    @else if (message) { <p role="status">{{message}}</p> }
    @else if (photoUrl && placement()?.note) { <p role="status">{{placement()?.note}}</p> }
  `,
  styles: `
    :host {
      display: grid;
      grid-template-columns: minmax(0, 1fr);
      grid-template-rows: 1fr auto auto auto;
      gap: .45rem;
      min-block-size: 0;
      min-inline-size: 0;
      overflow-y: auto;
      overscroll-behavior: contain;
      scrollbar-width: thin;
    }
    .wall-preview {
      container-type: size;
      display: grid;
      place-items: center;
      grid-template: minmax(0, 1fr) / minmax(0, 1fr);
      overflow: hidden;
    }
    .wall-preview:has(.wall-photo, video:not([hidden])) { min-block-size: 4rem; }
    video { width: 100%; height: 100%; object-fit: contain; }
    .wall-photo {
      inline-size: min(100%, calc(100cqh * var(--photo-ratio)));
      aspect-ratio: var(--photo-ratio);
      position: relative;
    }
    .wall-photo img { display: block; width: 100%; height: 100%; margin: 0; object-fit: contain; }
    .placement {
      position: absolute;
      left: 50%;
      top: 50%;
      transform: translate(-50%, -50%);
      container-type: size;
    }
    .placement img {
      position: absolute;
      left: 50%;
      top: 50%;
      width: var(--card-width, 100%);
      height: var(--card-height, 100%);
      max-width: none;
      max-height: none;
      transform: translate(-50%, -50%) scale(min(
        tan(atan2(100cqw, var(--card-width, 100cqw))),
        tan(atan2(100cqh, var(--card-height, 100cqh)))));
    }
    .instructions { background: #ffc49f; color: #482b20; padding: .5rem .65rem; }
    p { margin: 0; font-size: .875rem; line-height: 1.35; }
    p[role="alert"] { color: #98211b; }
    .wall-actions { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: .4rem; }
    button:only-child { grid-column: 1 / -1; }
    input[hidden] { display: none; }
    button { font-size: .8rem; padding: .4rem .2rem; min-block-size: 2.2rem; }
    form { margin: 0; padding: .35rem; background: #fff9; font-size: .825rem; }
    vag-artwork-size-input { display: block; --size-field-gap: .35rem; --size-padding: .45rem; }
    @media (max-width: 62rem), (max-height: 46rem) {
      :host { gap: .25rem; }
      .instructions, form { padding: .25rem .35rem; }
      p { font-size: .8rem; line-height: 1.2; }
      button { min-block-size: 2rem; }
      vag-artwork-size-input { --size-padding: .3rem; }
    }
  `
})
export class CustomerWallComponent implements OnInit, OnDestroy {
  readonly artworkId = input.required<number>();
  readonly gallerySource = input.required<string>();
  readonly title = input.required<string>();
  readonly size = input<string | null>();
  readonly wallSize = signal<string | null>(null);
  readonly photoRatio = signal(1);
  readonly placement = computed(() => {
    const wall = parseArtworkSize(this.wallSize());
    const work = parseArtworkSize(this.size());
    if (!wall) return null;
    if (!work) return {width: 30, height: 35, note: 'Vorschau ohne Maßstab'};
    const number = (value: string) => Number(value.replace(',', '.'));
    const width = number(work.width) / number(wall.width);
    const height = number(work.height) / number(wall.height);
    const factor = Math.min(1, 1 / width, 1 / height);
    return {
      width: 100 * width * factor, height: 100 * height * factor,
      note: factor < 1 ? 'Das Kunstwerk ist größer als die Wand. Die Vorschau ist verkleinert.' : ''
    };
  });

  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private stream?: MediaStream;
  private preview?: HTMLVideoElement;
  private cameraRequest = 0;
  private pendingPhoto?: File;
  savedSize: string | null = null;
  photoUrl = '';
  busy = true;
  cameraActive = false;
  cameraReady = false;
  error = '';
  message = '';

  ngOnInit(): void {
    this.http.get(endpoint, {observe: 'response', responseType: 'blob'})
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: response => {
          this.busy = false;
          if (response.status === 204 || !response.body) return;
          const height = response.headers.get('X-Wall-Height-Cm');
          const width = response.headers.get('X-Wall-Width-Cm');
          this.savedSize = formatArtworkSize({height: height ?? '', width: width ?? ''});
          this.wallSize.set(this.savedSize);
          this.showPhoto(response.body);
        },
        error: () => this.fail('Ihre Wand konnte nicht geladen werden. Öffnen Sie die Ansicht erneut.')
      });
  }

  get changed(): boolean {
    return !!this.pendingPhoto || this.wallSize() !== this.savedSize;
  }

  chooseFile(input: HTMLInputElement): void {
    const file = input.files?.[0];
    input.value = '';
    if (file) this.selectPhoto(file);
  }

  private selectPhoto(file: File): void {
    this.error = '';
    this.message = '';
    if (!['image/jpeg', 'image/png'].includes(file.type) || !file.size || file.size > maxBytes) {
      this.error = 'Bitte wählen Sie ein JPEG- oder PNG-Bild bis 5 MB.';
      return;
    }
    this.pendingPhoto = file;
    this.showPhoto(file);
  }

  private showPhoto(photo: Blob): void {
    if (this.photoUrl) URL.revokeObjectURL(this.photoUrl);
    this.photoUrl = URL.createObjectURL(photo);
  }

  matchGalleryFrame(event: Event): void {
    const image = event.target as HTMLImageElement;
    const card = image.ownerDocument.querySelector<HTMLImageElement>(
      `.artwork-card[data-artwork-id="${this.artworkId()}"] .image-button img`);
    // Scale the complete gallery card image, including its mat and border.
    const bounds = card?.getBoundingClientRect();
    const width = bounds?.width || 260 * Math.min(1, image.naturalWidth / image.naturalHeight);
    const height = bounds?.height || 260 * Math.min(1, image.naturalHeight / image.naturalWidth);
    image.style.setProperty('--card-width', width + 'px');
    image.style.setProperty('--card-height', height + 'px');
  }

  photoLoaded(event: Event): void {
    const image = event.target as HTMLImageElement;
    this.photoRatio.set(image.naturalWidth / image.naturalHeight);
  }

  save(): void {
    const dimensions = parseArtworkSize(this.wallSize());
    if (!dimensions || !this.photoUrl || this.busy || this.cameraActive || !this.changed) return;
    const form = new FormData();
    form.append('heightCm', dimensions.height.replace(',', '.'));
    form.append('widthCm', dimensions.width.replace(',', '.'));
    if (this.pendingPhoto) form.append('photo', this.pendingPhoto);
    this.busy = true;
    this.error = '';
    this.message = '';
    this.http.put<void>(endpoint, form).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.savedSize = this.wallSize();
        this.pendingPhoto = undefined;
        this.busy = false;
        this.message = 'Ihre Referenz ist im Kundenkonto gespeichert.';
      },
      error: () => this.fail('Die Wand konnte nicht gespeichert werden. Prüfen Sie Foto und Maße.')
    });
  }

  deleteWall(): void {
    if (this.busy || !this.savedSize || !confirm('Wandfoto und Maße aus Ihrem Kundenkonto löschen?')) return;
    this.busy = true;
    this.error = '';
    this.http.delete<void>(endpoint).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        URL.revokeObjectURL(this.photoUrl);
        this.photoUrl = '';
        this.pendingPhoto = undefined;
        this.savedSize = null;
        this.wallSize.set(null);
        this.busy = false;
        this.message = 'Ihre Referenz wurde gelöscht.';
      },
      error: () => this.fail('Die Wand konnte nicht gelöscht werden. Bitte versuchen Sie es erneut.')
    });
  }

  async startCamera(video: HTMLVideoElement): Promise<void> {
    this.error = '';
    this.message = '';
    if (!window.isSecureContext || !navigator.mediaDevices?.getUserMedia) {
      this.error = 'Für die Kamera öffnen Sie VAG bitte über HTTPS oder localhost.';
      return;
    }
    this.cameraActive = true;
    const request = ++this.cameraRequest;
    try {
      let stream: MediaStream;
      try {
        stream = await navigator.mediaDevices.getUserMedia({
          audio: false, video: {width: {ideal: 1280}}
        });
      } catch (error) {
        if (request !== this.cameraRequest) return;
        if (!(error instanceof DOMException) ||
            !['NotReadableError', 'AbortError', 'OverconstrainedError', 'NotFoundError'].includes(error.name)) {
          throw error;
        }
        stream = await navigator.mediaDevices.getUserMedia({audio: false, video: true});
      }
      if (request !== this.cameraRequest) {
        stream.getTracks().forEach(track => track.stop());
        return;
      }
      this.stream = stream;
      this.preview = video;
      stream.getVideoTracks()[0]?.addEventListener('ended', () => {
        if (request !== this.cameraRequest) return;
        this.stopCamera();
        this.error = 'Die Kameraverbindung wurde unterbrochen. Starten Sie die Kamera erneut.';
      }, {once: true});
      video.muted = true;
      video.srcObject = stream;
      await video.play();
      if (request === this.cameraRequest) this.cameraReady = true;
    } catch (error) {
      if (request !== this.cameraRequest) return;
      const playbackFailed = !!this.stream;
      this.stopCamera();
      this.error = playbackFailed
        ? 'Die Kamera wurde geöffnet, aber die Vorschau konnte nicht starten. Laden Sie die Seite neu.'
        : this.cameraError(error);
    }
  }

  private cameraError(error: unknown): string {
    switch (error instanceof Error ? error.name : '') {
      case 'NotAllowedError':
      case 'SecurityError':
        return 'Kamerazugriff blockiert. Prüfen Sie die Freigabe für diese Seite und im Betriebssystem.';
      case 'NotFoundError':
        return 'Keine Kamera gefunden. Prüfen Sie, ob Ihre Kamera angeschlossen und aktiviert ist.';
      case 'NotReadableError':
        return 'Die Kamera lässt sich nicht öffnen. Schließen Sie andere Kamera-Apps und prüfen Sie die Kamerasperre.';
      case 'OverconstrainedError':
        return 'Die Kamera unterstützt die benötigten Einstellungen nicht. Wählen Sie eine andere Kamera im Browser.';
      case 'AbortError':
        return 'Der Kamerastart wurde unterbrochen. Versuchen Sie es erneut.';
      default:
        return 'Die Kamera konnte nicht starten. Versuchen Sie es erneut oder laden Sie ein Bild hoch.';
    }
  }

  snapshot(video: HTMLVideoElement): void {
    if (!this.cameraReady || !video.videoWidth || !video.videoHeight) return;
    const canvas = document.createElement('canvas');
    canvas.width = video.videoWidth;
    canvas.height = video.videoHeight;
    const context = canvas.getContext('2d');
    if (!context) {
      this.stopCamera();
      this.error = 'Das Foto konnte nicht aufgenommen werden.';
      return;
    }
    context.drawImage(video, 0, 0);
    this.stopCamera();
    const request = this.cameraRequest;
    canvas.toBlob(blob => {
      if (request !== this.cameraRequest) return;
      if (blob) this.selectPhoto(new File([blob], 'wand.jpg', {type: 'image/jpeg'}));
      else this.error = 'Das Foto konnte nicht aufgenommen werden.';
    }, 'image/jpeg', .9);
  }

  stopCamera(): void {
    this.cameraRequest++;
    this.stream?.getTracks().forEach(track => track.stop());
    if (this.preview) this.preview.srcObject = null;
    this.preview = undefined;
    this.stream = undefined;
    this.cameraActive = false;
    this.cameraReady = false;
  }

  visibilityChanged(): void {
    if (document.hidden) this.stopCamera();
  }

  private fail(error: string): void {
    this.busy = false;
    this.error = error;
  }

  ngOnDestroy(): void {
    this.stopCamera();
    if (this.photoUrl) URL.revokeObjectURL(this.photoUrl);
  }
}
