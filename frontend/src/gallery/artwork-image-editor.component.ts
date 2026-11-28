import {HttpClient} from '@angular/common/http';
import {Component, DestroyRef, inject, input, OnInit, output} from '@angular/core';
import {takeUntilDestroyed} from '@angular/core/rxjs-interop';

interface StoredImage {
  imageId: number;
  originalFilename: string | null;
  thumbnailUrl: string;
  main: boolean;
}

export interface ArtworkImageChanges {
  files: File[];
  removedImageIds: number[];
  galleryThumbnail: File | null;
}

@Component({
  selector: 'vag-artwork-image-editor',
  template: `
    <section aria-labelledby="artwork-images-heading">
      <h2 id="artwork-images-heading">Werkbilder</h2>
      @if (canEditGalleryThumbnail()) {
        <label>Galeriebild (Thumbnail)
          <small>Optional · JPEG oder PNG, bis 100 kB</small>
          <input type="file" accept="image/jpeg,image/png" [disabled]="saving()"
                 (change)="selectGalleryThumbnail($event)">
        </label>
        @if (thumbnailUpload?.url || galleryThumbnailUrl(); as previewUrl) {
          <ul class="image-list">
            <li>
              <img [src]="previewUrl" alt="Vorschau des Galeriebilds">
              <div>
                @if (thumbnailUpload; as upload) {
                  <strong>{{upload.file.name}}</strong>
                  <button type="button" [disabled]="saving()" (click)="clearGalleryThumbnail()">
                    Aus Auswahl entfernen
                  </button>
                } @else {
                  <small>Gespeichertes Galeriebild</small>
                }
              </div>
            </li>
          </ul>
        }
        @if (thumbnailError) { <p role="alert">{{thumbnailError}}</p> }
      }
      @if (loading) { <p role="status">Werkbilder werden geladen …</p> }
      @if (loadFailed) {
        <p role="alert">Die Werkbilder konnten nicht geladen werden.</p>
        <button type="button" (click)="load()" [disabled]="saving()">Erneut laden</button>
      }
      @if (stored.length || uploads.length) {
        <ul class="image-list">
          @for (image of stored; track image.imageId; let index = $index) {
            <li [class.marked]="removals.has(image.imageId)">
              <img [src]="image.thumbnailUrl" [alt]="'Vorschau von Bild ' + (index + 1)">
              <div>
                <strong>{{image.originalFilename || 'Dateiname nicht gespeichert'}}</strong>
                @if (image.main) { <small>Hauptbild</small> }
                @else if (image === firstRetained) { <small>Wird Hauptbild</small> }
                @if (removals.has(image.imageId)) { <small>Zum Löschen markiert</small> }
                <button type="button" [disabled]="saving()" (click)="toggleRemoval(image.imageId)">
                  {{removals.has(image.imageId) ? 'Bild behalten' : 'Zum Löschen markieren'}}
                </button>
              </div>
            </li>
          }
          @for (upload of uploads; track upload.url; let first = $first) {
            <li>
              <img [src]="upload.url" alt="Vorschau der neuen Datei">
              <div>
                <strong>{{upload.file.name}}</strong>
                <small>{{first && !firstRetained ? 'Neu · Wird Hauptbild' : 'Neu'}}</small>
                <button type="button" [disabled]="saving()" (click)="removeUpload(upload.url)">
                  Aus Auswahl entfernen
                </button>
              </div>
            </li>
          }
        </ul>
      }
      <label>Bilder hinzufügen
        <small>JPEG oder PNG, je bis {{maxImageMiB}} MiB. {{imageCount}} von {{maxImages}} Bildern.</small>
        <input type="file" accept="image/jpeg,image/png" multiple
               [disabled]="loading || loadFailed || saving() || imageCount >= maxImages" (change)="addFiles($event)">
      </label>
      @if (error) { <p role="alert">{{error}}</p> }
    </section>
  `,
  styles: `
    :host { display: block; }
    h2 { font-size: 1.15rem; }
    .image-list { list-style: none; padding: 0; margin: 0 0 1rem; }
    li { display: grid; grid-template-columns: 5rem minmax(0, 1fr); gap: .75rem; align-items: center; padding: .5rem 0; }
    img { width: 5rem; height: 4rem; object-fit: contain; background: #f5f3f4; }
    li.marked img { opacity: .45; }
    li strong { overflow-wrap: anywhere; }
    small { display: block; margin: .2rem 0; color: #555; }
    li button { margin-block-start: .35rem; padding: .4rem .65rem; }
  `
})
export class ArtworkImageEditorComponent implements OnInit {
  readonly artworkId = input<number | null>(null);
  readonly saving = input(false);
  readonly canEditGalleryThumbnail = input(false);
  readonly galleryThumbnailUrl = input<string | null>(null);
  readonly selectionChange = output<ArtworkImageChanges>();
  readonly maxImages = 5;
  readonly maxImageMiB = 10;

  stored: StoredImage[] = [];
  uploads: {file: File; url: string}[] = [];
  thumbnailUpload: {file: File; url: string} | null = null;
  thumbnailError = '';
  removals = new Set<number>();
  error = '';
  loading = false;
  loadFailed = false;

  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);

  constructor() {
    this.destroyRef.onDestroy(() => {
      for (const upload of this.uploads) URL.revokeObjectURL(upload.url);
      if (this.thumbnailUpload) URL.revokeObjectURL(this.thumbnailUpload.url);
    });
  }

  ngOnInit(): void {
    this.load();
  }

  get imageCount(): number {
    return this.stored.length - this.removals.size + this.uploads.length;
  }

  get firstRetained(): StoredImage | undefined {
    return this.stored.find(image => !this.removals.has(image.imageId));
  }

  load(): void {
    if (this.artworkId() === null || this.loading) return;
    this.loading = true;
    this.loadFailed = false;
    this.http.get<StoredImage[]>(`/api/admin/artworks/${this.artworkId()}/images`)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: images => {
          this.stored = images;
          this.loading = false;
        },
        error: () => {
          this.loadFailed = true;
          this.loading = false;
        }
      });
  }

  addFiles(event: Event): void {
    const input = event.target as HTMLInputElement;
    const files = Array.from(input.files ?? []);
    input.value = '';
    this.error = '';
    if (!files.length) return;
    if (this.imageCount + files.length > this.maxImages) {
      this.error = 'Pro Werk sind höchstens fünf Bilder möglich.';
      return;
    }
    if (files.some(file => !file.size || file.size > this.maxImageMiB * 1024 * 1024)) {
      this.error = `Wähle Bilddateien mit höchstens ${this.maxImageMiB} MiB.`;
      return;
    }
    this.uploads.push(...files.map(file => ({file, url: URL.createObjectURL(file)})));
    this.emitChanges();
  }

  selectGalleryThumbnail(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    this.thumbnailError = '';
    if (!file) return;
    if (!file.size || file.size > 100_000) {
      this.thumbnailError = 'Das Galeriebild muss zwischen 1 Byte und 100 kB groß sein.';
      return;
    }
    if (file.type && !['image/jpeg', 'image/png'].includes(file.type)) {
      this.thumbnailError = 'Wähle für das Galeriebild eine JPEG- oder PNG-Datei.';
      return;
    }
    if (this.thumbnailUpload) URL.revokeObjectURL(this.thumbnailUpload.url);
    this.thumbnailUpload = {file, url: URL.createObjectURL(file)};
    this.emitChanges();
  }

  clearGalleryThumbnail(): void {
    if (this.thumbnailUpload) URL.revokeObjectURL(this.thumbnailUpload.url);
    this.thumbnailUpload = null;
    this.thumbnailError = '';
    this.emitChanges();
  }

  toggleRemoval(imageId: number): void {
    this.error = '';
    if (this.removals.has(imageId)) {
      if (this.imageCount >= this.maxImages) {
        this.error = 'Entferne zuerst eine neue Datei aus der Auswahl.';
        return;
      }
      this.removals.delete(imageId);
    } else {
      this.removals.add(imageId);
    }
    this.emitChanges();
  }

  removeUpload(url: string): void {
    URL.revokeObjectURL(url);
    this.uploads = this.uploads.filter(upload => upload.url !== url);
    this.error = '';
    this.emitChanges();
  }

  private emitChanges(): void {
    this.selectionChange.emit({
      files: this.uploads.map(upload => upload.file),
      removedImageIds: [...this.removals],
      galleryThumbnail: this.thumbnailUpload?.file ?? null
    });
  }
}
